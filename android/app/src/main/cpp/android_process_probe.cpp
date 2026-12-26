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

static bool waitForChild(pid_t child, int* status) {
    for (;;) {
        const pid_t result = waitpid(child, status, 0);
        if (result == child) return true;
        if (result < 0 && errno == EINTR) continue;
        return false;
    }
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_mobilaunch_pocketwindows_AndroidProcessProbe_ptraceTracemeChild(
        JNIEnv* env, jobject) {
    std::ostringstream out;
    out << "Android child-process ptrace probe\n";
    out << "Method: fork child -> PTRACE_TRACEME -> SIGSTOP -> parent PTRACE_CONT\n";
    out << "Scope: PocketWindows traces only the child process it created.\n";

    const pid_t child = fork();
    if (child < 0) {
        const int error = errno;
        out << "Result: FAIL\nStage: fork\nErrno: " << error
            << " (" << strerror(error) << ")\n";
        return env->NewStringUTF(out.str().c_str());
    }

    if (child == 0) {
        if (ptrace(PTRACE_TRACEME, 0, nullptr, nullptr) == -1) {
            const int error = errno;
            _exit(100 + (error % 100));
        }
        raise(SIGSTOP);
        _exit(0);
    }

    int status = 0;
    if (!waitForChild(child, &status)) {
        const int error = errno;
        kill(child, SIGKILL);
        int ignored = 0;
        waitForChild(child, &ignored);
        out << "Result: FAIL\nStage: waitpid after PTRACE_TRACEME\nErrno: "
            << error << " (" << strerror(error) << ")\n";
        return env->NewStringUTF(out.str().c_str());
    }

    if (WIFEXITED(status)) {
        const int code = WEXITSTATUS(status);
        if (code >= 100) {
            const int error = code - 100;
            out << "Result: BLOCKED\nStage: child PTRACE_TRACEME\nErrno: "
                << error << " (errno encoded by child; " << strerror(error) << ")\n";
        } else {
            out << "Result: FAIL\nStage: child exited before expected trace stop\n"
                << "Child exit code: " << code << "\n";
        }
        return env->NewStringUTF(out.str().c_str());
    }

    if (!WIFSTOPPED(status) || WSTOPSIG(status) != SIGSTOP) {
        out << "Result: FAIL\nStage: expected SIGSTOP from traced child\n"
            << "Wait status: " << status << "\n";
        kill(child, SIGKILL);
        int ignored = 0;
        waitForChild(child, &ignored);
        return env->NewStringUTF(out.str().c_str());
    }

    if (ptrace(PTRACE_CONT, child, nullptr, nullptr) == -1) {
        const int error = errno;
        kill(child, SIGKILL);
        int ignored = 0;
        waitForChild(child, &ignored);
        out << "Result: FAIL\nStage: parent PTRACE_CONT\nErrno: "
            << error << " (" << strerror(error) << ")\n";
        return env->NewStringUTF(out.str().c_str());
    }

    if (!waitForChild(child, &status)) {
        const int error = errno;
        kill(child, SIGKILL);
        int ignored = 0;
        waitForChild(child, &ignored);
        out << "Result: FAIL\nStage: waitpid after PTRACE_CONT\nErrno: "
            << error << " (" << strerror(error) << ")\n";
        return env->NewStringUTF(out.str().c_str());
    }

    if (!WIFEXITED(status) || WEXITSTATUS(status) != 0) {
        out << "Result: FAIL\nStage: child exit after continue\nWait status: "
            << status << "\n";
        return env->NewStringUTF(out.str().c_str());
    }

    out << "Result: PASS\n";
    out << "PTRACE_TRACEME, parent wait, and PTRACE_CONT succeeded.\n";
    out << "This is a prerequisite probe only; it does not prove full PRoot compatibility.\n";
    return env->NewStringUTF(out.str().c_str());
}
