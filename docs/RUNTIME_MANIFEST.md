# Runtime manifest contract

`RuntimeManifest` defines the reviewed, versioned inventory that a future runtime installer must consume.

Every component must declare:
- a stable component ID and version;
- an HTTPS upstream source URL and immutable 40–64 character Git revision;
- a license identifier and HTTPS license reference;
- an HTTPS artifact URL, exact byte count, and SHA-256 digest;
- a safe relative install path;
- explicit component dependencies.

Validation rejects duplicate IDs, missing dependencies, dependency cycles, mutable source references, unsafe install paths, and invalid artifact metadata. It returns a dependency-first installation order.

This schema does not ship any runtime binaries and does not imply that PRoot, Box64, Wine, or a Linux rootfs is installed or runnable. A production manifest must be populated only after upstream revision, license obligations, build provenance, and device compatibility have been reviewed.