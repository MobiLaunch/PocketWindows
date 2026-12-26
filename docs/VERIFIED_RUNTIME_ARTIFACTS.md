# Verified runtime artifact downloads

PocketWindows now has reusable app-private download infrastructure for runtime components.

## Implemented guarantees

- HTTPS-only manifest URLs and rejection of redirects that finish on non-HTTPS.
- A simple destination filename, declared byte size, and 64-character SHA-256 digest are mandatory.
- A single artifact is capped at 8 GiB and the declared byte count is enforced while streaming.
- A `.part` file allows transport failures to resume with an HTTP Range request.
- The server Content-Range is checked before resumed bytes are appended.
- The complete file is hashed before it is published under its final name.
- The final rename is atomic where the filesystem supports it.
- Partial data survives transport errors but is discarded after a digest mismatch.

## Deliberate boundary

This is download infrastructure, not a runtime installer. No root filesystem or PRoot binary is currently declared as installable. We still need immutable upstream source revisions, reviewed licenses and notices, reproducible ARM64 build outputs, and measured device compatibility. The app must not show a runtime as installed until extraction, required-file checks, and execution probes have passed.

The caller must supply the expected URL, exact size, and SHA-256 from a reviewed manifest. Never trust a digest obtained from the same unverified artifact response, and never execute an artifact before verification.
