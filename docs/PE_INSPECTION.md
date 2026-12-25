# Windows PE inspection

PocketWindows now validates EXE files as PE images rather than accepting an MZ DOS header alone.

The importer reads the DOS header's e_lfanew, verifies the PE\0\0 signature, validates the COFF and optional-header bounds, then records:

- COFF machine type (for example x86, x86-64, ARM, or ARM64)
- PE32 versus PE32+ bitness
- Windows subsystem (GUI, console, native, EFI, and related values)

The parser reads only the first 1 MiB of an executable, never loads the complete EXE into memory, and rejects malformed/truncated headers. MSI files continue to be checked against the OLE Compound File signature.

These fields are **format metadata**, not a compatibility verdict. An x86-64 GUI executable is the first runtime target, but its imports, required Windows APIs, runtime dependencies, and graphics requirements still determine whether it will run.

JVM unit tests cover x86-64 GUI, x86 console, missing PE signature, and truncated optional headers. CI runs these tests before assembling the APK.