#include <jni.h>
#include <errno.h>
#include <signal.h>
#include <sys/ptrace.h>
#include <sys/types.h>
#include <sys/wait.h>
#include <unistd.h>
#include <sstream>
#include <string.h>

namespace {
enum ProbeStage {
    kStageTracerSignalHandler = 1,
    kStageTraceeFork = 2,
    kStageTraceeTraceme = 3,
    kStageTraceeStop = 4,
    kStageTracerContinue = 5,
    kStageTraceeExit = 6,
    kStageTracerWait = 7
};

enum ProbeActor {
    kActorTracer = 1,
    kActorTracee = 2
};

struct ProbeResult {
    int stage;
    int error_number;
    int saw_sigsys;
    int actor;
    int passed;
};

volatile sig_atomic_t g_saw_sigsys = 0;

void onSeccompSignal(int, siginfo_t*, void*) {
    g_saw_sigsys = 1;
}

bool writeResult(int fd, int stage, int error_number, int actor, bool passed) {
    const ProbeResult result{
        stage,
        error_number,
        static_cast<int>(g_saw_sigsys),
        actor,
        passed ? 1 : 0
    };
    const char* bytes = reinterpret_cast<const char*>(&result);
    size_t remaining = sizeof(result);
    while (remaining > 0) {
        const ssize_t count = write(fd, bytes + (sizeof(result) - remaining), remaining);
        if (count < 0 && errno == EINTR) continue;
        if (count <= 0) return false;
        remaining -= static_cast<size_t>(count);
    }
    return true;
}

bool readResult(int fd, ProbeResult* result) {
    char* bytes = reinterpret_cast<char*>(result);
    size_t received = 0;
    while (received < sizeof(*result)) {
        const ssize_t count = read(fd, bytes + received, sizeof(*result) - received);
        if (count < 0 && errno == EINTR) continue;
        if (count <= 0) return false;
        received += static_cast<size_t>(count);
    }
    return true;
}

bool waitForChild(pid_t child, int* status) {
    for (;;) {
        const pid_t result = waitpid(child, status, 0);
        if (result == child) return true;
        if (result < 0 && errno == EINTR) continue;
        return false;
    }
}

bool installSigsysObserver() {
    struct sigaction action{};
    action.sa_sigaction = onSeccompSignal;
    action.sa_flags = SA_SIGINFO;
    sigemptyset(&action.sa_mask);
    return sigaction(SIGSYS, &action, nullptr) == 0;
}

void describeErrno(std::ostringstream& out, int error_number) {
    out << error_number << " (" << strerror(error_number) << ")";
}

void runTracerChild(int result_fd, int read_fd) {
    close(read_fd);

    if (!installSigsysObserver()) {
        writeResult(result_fd, kStageTracerSignalHandler, errno, kActorTracer, false);
        _exit(101);
    }

    const pid_t tracee = fork();
    if (tracee < 0) {
        writeResult(result_fd, kStageTraceeFork, errno, kActorTracer, false);
        _exit(101);
    }

    if (tracee == 0) {
        if (ptrace(PTRACE_TRACEME, 0, nullptr, nullptr) == -1) {
            writeResult(result_fd, kStageTraceeTraceme, errno, kActorTracee, false);
            _exit(102);
        }
        if (raise(SIGSTOP) != 0 || g_saw_sigsys != 0) {
            const int error = errno;
            writeResult(result_fd, kStageTraceeStop, error, kActorTracee, false);
            _exit(102);
        }
        close(result_fd);
        _exit(0);
    }

    int status = 0;
    if (!waitForChild(tracee, &status)) {
        const int error = errno;
        kill(tracee, SIGKILL);
        int ignored = 0;
        waitForChild(tracee, &ignored);
        writeResult(result_fd, kStageTracerWait, error, kActorTracer, false);
        _exit(101);
    }

    if (WIFEXITED(status) && WEXITSTATUS(status) == 102) {
        _exit(0); // The tracee already wrote the precise failure report.
    }

    if (WIFSIGNALED(status) && WTERMSIG(status) == SIGSYS) {
        g_saw_sigsys = 1;
        writeResult(result_fd, kStageTraceeTraceme, 0, kActorTracee, false);
        _exit(0);
    }

    if (!WIFSTOPPED(status) || WSTOPSIG(status) != SIGSTOP) {
        writeResult(result_fd, kStageTraceeStop, 0, kActorTracee, false);
        kill(tracee, SIGKILL);
        int ignored = 0;
        waitForChild(tracee, &ignored);
        _exit(101);
    }

    g_saw_sigsys = 0;
    if (ptrace(PTRACE_CONT, tracee, nullptr, nullptr) == -1) {
        const int error = errno;
        writeResult(result_fd, kStageTracerContinue, error, kActorTracer, false);
        kill(tracee, SIGKILL);
        int ignored = 0;
        waitForChild(tracee, &ignored);
        _exit(101);
    }

    if (!waitForChild(tracee, &status)) {
        const int error = errno;
        kill(tracee, SIGKILL);
        int ignored = 0;
        waitForChild(tracee, &ignored);
        writeResult(result_fd, kStageTracerWait, error, kActorTracer, false);
        _exit(101);
    }

    if (WIFSIGNALED(status) && WTERMSIG(status) == SIGSYS) {
        g_saw_sigsys = 1;
        writeResult(result_fd, kStageTraceeExit, 0, kActorTracee, false);
        _exit(0);
    }

    if (!WIFEXITED(status) || WEXITSTATUS(status) != 0) {
        writeResult(result_fd, kStageTraceeExit, 0, kActorTracee, false);
        _exit(101);
    }

    writeResult(result_fd, 0, 0, kActorTracer, true);
    _exit(0);
}
} // namespace

extern "C" JNIEXPORT jstring JNICALL
Java_com_mobilaunch_pocketwindows_AndroidProcessProbe_ptraceTracemeChild(
        JNIEnv* env, jobject) {
    std::ostringstream out;
    out << "Android child-process ptrace probe\n";
    out << "Method: app -> tracer child -> tracee child; tracee PTRACE_TRACEME; tracer PTRACE_CONT\n";
    out << "Scope: PocketWindows traces only a grandchild it created.\n";
    out << "All ptrace calls run outside the app's UI process and observe SIGSYS.\n";

    int result_pipe[2];
    if (pipe(result_pipe) != 0) {
        const int error = errno;
        out << "Result: FAIL\nStage: pipe\nErrno: ";
        describeErrno(out, error);
        out << "\n";
        return env->NewStringUTF(out.str().c_str());
    }

    const pid_t tracer = fork();
    if (tracer < 0) {
        const int error = errno;
        close(result_pipe[0]);
        close(result_pipe[1]);
        out << "Result: FAIL\nStage: create isolated tracer child\nErrno: ";
        describeErrno(out, error);
        out << "\n";
        return env->NewStringUTF(out.str().c_str());
    }

    if (tracer == 0) {
        runTracerChild(result_pipe[1], result_pipe[0]);
        _exit(103);
    }

    close(result_pipe[1]);
    int status = 0;
    if (!waitForChild(tracer, &status)) {
        const int error = errno;
        kill(tracer, SIGKILL);
        int ignored = 0;
        waitForChild(tracer, &ignored);
        close(result_pipe[0]);
        out << "Result: FAIL\nStage: wait for isolated tracer child\nErrno: ";
        describeErrno(out, error);
        out << "\n";
        return env->NewStringUTF(out.str().c_str());
    }

    if (WIFSIGNALED(status)) {
        close(result_pipe[0]);
        if (WTERMSIG(status) == SIGSYS) {
            out << "Result: BLOCKED\nStage: isolated tracer child\n";
            out << "Evidence: tracer child terminated by SIGSYS; a seccomp policy may have used a non-catchable action.\n";
        } else {
            out << "Result: FAIL\nStage: isolated tracer child terminated by signal ";
            out << WTERMSIG(status) << "\n";
        }
        return env->NewStringUTF(out.str().c_str());
    }

    ProbeResult result{};
    const bool has_result = readResult(result_pipe[0], &result);
    close(result_pipe[0]);

    if (!has_result) {
        out << "Result: FAIL\nStage: isolated tracer returned no report\n";
        if (WIFEXITED(status)) out << "Tracer exit code: " << WEXITSTATUS(status) << "\n";
        else out << "Wait status: " << status << "\n";
        return env->NewStringUTF(out.str().c_str());
    }

    if (result.passed != 0 && WIFEXITED(status) && WEXITSTATUS(status) == 0) {
        out << "Result: PASS\n";
        out << "The isolated tracer child completed PTRACE_TRACEME, wait, and PTRACE_CONT.\n";
        out << "This is a prerequisite probe only; it does not prove full PRoot compatibility.\n";
        return env->NewStringUTF(out.str().c_str());
    }

    const bool policy_blocked = result.saw_sigsys != 0 ||
        result.error_number == EPERM || result.error_number == EACCES ||
        result.error_number == ENOSYS;
    out << (policy_blocked ? "Result: BLOCKED\n" : "Result: FAIL\n");
    switch (result.stage) {
        case kStageTracerSignalHandler: out << "Stage: install SIGSYS observer in tracer child\n"; break;
        case kStageTraceeFork: out << "Stage: create tracee child\n"; break;
        case kStageTraceeTraceme: out << "Stage: tracee PTRACE_TRACEME\n"; break;
        case kStageTraceeStop: out << "Stage: tracee did not stop as expected\n"; break;
        case kStageTracerContinue: out << "Stage: tracer PTRACE_CONT\n"; break;
        case kStageTraceeExit: out << "Stage: tracee exit after continue\n"; break;
        case kStageTracerWait: out << "Stage: tracer waitpid\n"; break;
        default: out << "Stage: unknown tracer/tracee operation\n"; break;
    }
    out << "Actor: " << (result.actor == kActorTracee ? "tracee" : "tracer") << "\n";
    if (result.saw_sigsys != 0) {
        out << "Evidence: SIGSYS was observed during this operation; this is consistent with a seccomp trap.\n";
    }
    if (result.error_number != 0) {
        out << "Errno: ";
        describeErrno(out, result.error_number);
        out << "\n";
    }
    return env->NewStringUTF(out.str().c_str());
}
