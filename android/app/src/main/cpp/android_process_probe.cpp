#include <jni.h>
#include <errno.h>
#include <signal.h>
#include <sys/ptrace.h>
#include <sys/types.h>
#include <sys/wait.h>
#include <unistd.h>
#include <sstream>
#include <string.h>
#include <string>

namespace {
struct ChildProbeError {
    int stage;
    int error_number;
    int saw_sigsys;
};

volatile sig_atomic_t g_saw_sigsys = 0;

void onSeccompSignal(int, siginfo_t*, void*) {
    g_saw_sigsys = 1;
}

bool writeChildError(int fd, int stage, int error_number) {
    ChildProbeError report{stage, error_number, static_cast<int>(g_saw_sigsys)};
    const char* bytes = reinterpret_cast<const char*>(&report);
    size_t remaining = sizeof(report);
    while (remaining > 0) {
        const ssize_t count = write(fd, bytes + (sizeof(report) - remaining), remaining);
        if (count < 0 && errno == EINTR) continue;
        if (count <= 0) return false;
        remaining -= static_cast<size_t>(count);
    }
    return true;
}

bool readChildError(int fd, ChildProbeError* report) {
    char* bytes = reinterpret_cast<char*>(report);
    size_t received = 0;
    while (received < sizeof(*report)) {
        const ssize_t count = read(fd, bytes + received, sizeof(*report) - received);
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

void describeErrno(std::ostringstream& out, int error_number) {
    out << error_number << " (" << strerror(error_number) << ")";
}
} // namespace

extern "C" JNIEXPORT jstring JNICALL
Java_com_mobilaunch_pocketwindows_AndroidProcessProbe_ptraceTracemeChild(
        JNIEnv* env, jobject) {
    std::ostringstream out;
    out << "Android child-process ptrace probe\n";
    out << "Method: fork child -> PTRACE_TRACEME -> SIGSTOP -> parent PTRACE_CONT\n";
    out << "Scope: PocketWindows traces only the child process it created.\n";
    out << "The child installs a SIGSYS observer to identify seccomp traps.\n";

    int error_pipe[2];
    if (pipe(error_pipe) != 0) {
        const int error = errno;
        out << "Result: FAIL\nStage: pipe\nErrno: ";
        describeErrno(out, error);
        out << "\n";
        return env->NewStringUTF(out.str().c_str());
    }

    const pid_t child = fork();
    if (child < 0) {
        const int error = errno;
        close(error_pipe[0]);
        close(error_pipe[1]);
        out << "Result: FAIL\nStage: fork\nErrno: ";
        describeErrno(out, error);
        out << "\n";
        return env->NewStringUTF(out.str().c_str());
    }

    if (child == 0) {
        close(error_pipe[0]);

        struct sigaction action{};
        action.sa_sigaction = onSeccompSignal;
        action.sa_flags = SA_SIGINFO;
        sigemptyset(&action.sa_mask);
        if (sigaction(SIGSYS, &action, nullptr) != 0) {
            const int error = errno;
            writeChildError(error_pipe[1], 1, error);
            _exit(101);
        }

        if (ptrace(PTRACE_TRACEME, 0, nullptr, nullptr) == -1) {
            const int error = errno;
            writeChildError(error_pipe[1], 2, error);
            _exit(101);
        }

        close(error_pipe[1]);
        kill(getpid(), SIGSTOP);
        _exit(0);
    }

    close(error_pipe[1]);
    int status = 0;
    if (!waitForChild(child, &status)) {
        const int error = errno;
        kill(child, SIGKILL);
        int ignored = 0;
        waitForChild(child, &ignored);
        close(error_pipe[0]);
        out << "Result: FAIL\nStage: waitpid after PTRACE_TRACEME\nErrno: ";
        describeErrno(out, error);
        out << "\n";
        return env->NewStringUTF(out.str().c_str());
    }

    if (WIFEXITED(status) && WEXITSTATUS(status) == 101) {
        ChildProbeError child_error{};
        const bool has_error = readChildError(error_pipe[0], &child_error);
        close(error_pipe[0]);
        if (!has_error) {
            out << "Result: FAIL\nStage: child reported an error but its details were unavailable.\n";
        } else if (child_error.saw_sigsys != 0) {
            out << "Result: BLOCKED\nStage: child PTRACE_TRACEME\n";
            out << "Evidence: SIGSYS was delivered while attempting ptrace; this is consistent with a seccomp trap.\n";
            out << "Returned errno: ";
            describeErrno(out, child_error.error_number);
            out << "\n";
        } else {
            out << "Result: BLOCKED\nStage: child PTRACE_TRACEME\nErrno: ";
            describeErrno(out, child_error.error_number);
            out << "\n";
        }
        return env->NewStringUTF(out.str().c_str());
    }

    if (WIFSIGNALED(status) && WTERMSIG(status) == SIGSYS) {
        close(error_pipe[0]);
        out << "Result: BLOCKED\nStage: child PTRACE_TRACEME\n";
        out << "Evidence: child terminated by SIGSYS; a seccomp policy may have used a non-catchable action.\n";
        return env->NewStringUTF(out.str().c_str());
    }

    if (WIFEXITED(status)) {
        close(error_pipe[0]);
        out << "Result: FAIL\nStage: child exited before expected trace stop\n";
        out << "Child exit code: " << WEXITSTATUS(status) << "\n";
        return env->NewStringUTF(out.str().c_str());
    }

    if (!WIFSTOPPED(status) || WSTOPSIG(status) != SIGSTOP) {
        close(error_pipe[0]);
        out << "Result: FAIL\nStage: expected SIGSTOP from traced child\n";
        out << "Wait status: " << status << "\n";
        kill(child, SIGKILL);
        int ignored = 0;
        waitForChild(child, &ignored);
        return env->NewStringUTF(out.str().c_str());
    }
    close(error_pipe[0]);

    if (ptrace(PTRACE_CONT, child, nullptr, nullptr) == -1) {
        const int error = errno;
        kill(child, SIGKILL);
        int ignored = 0;
        waitForChild(child, &ignored);
        out << "Result: FAIL\nStage: parent PTRACE_CONT\nErrno: ";
        describeErrno(out, error);
        out << "\n";
        return env->NewStringUTF(out.str().c_str());
    }

    if (!waitForChild(child, &status)) {
        const int error = errno;
        kill(child, SIGKILL);
        int ignored = 0;
        waitForChild(child, &ignored);
        out << "Result: FAIL\nStage: waitpid after PTRACE_CONT\nErrno: ";
        describeErrno(out, error);
        out << "\n";
        return env->NewStringUTF(out.str().c_str());
    }

    if (!WIFEXITED(status) || WEXITSTATUS(status) != 0) {
        out << "Result: FAIL\nStage: child exit after continue\nWait status: ";
        out << status << "\n";
        return env->NewStringUTF(out.str().c_str());
    }

    out << "Result: PASS\n";
    out << "PTRACE_TRACEME, parent wait, and PTRACE_CONT succeeded.\n";
    out << "This is a prerequisite probe only; it does not prove full PRoot compatibility.\n";
    return env->NewStringUTF(out.str().c_str());
}
