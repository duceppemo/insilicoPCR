# Runtime Layout

insilicoPCR uses a deterministic portable runtime layout.

```text
runtime/
└── common/
    └── bbmap/
```

Up to 2.x it also held NCBI BLAST+ (`runtime/linux/blast`, `runtime/windows/blast`). Since 3.0 the program finds primer sites itself, and BBTools, which runs on Java, is the only program it bundles besides Java.

The bundled JDK is not committed. Release packaging copies `JAVA_HOME` into the staged portable release as:

```text
runtime/linux/jdk/
runtime/windows/jdk/
```

## Why BBMap is staged

BBMap (BBTools) is an application runtime asset.

Keeping known-good runtime assets in the repository makes release packaging reproducible and avoids relying on external mirrors during CI.

## Validation

Run:

```bash
# From the repository root; without REQUIRE_BINARIES=true it only checks that the runtime/ folders exist.
REQUIRE_BINARIES=true scripts/dev/verify-runtime-layout.sh
```

The release scripts fail if required runtime assets are missing.
