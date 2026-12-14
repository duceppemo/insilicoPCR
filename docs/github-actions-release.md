# GitHub Actions CI/CD for portable releases

> Parts of this page previously described an older flow where CI downloaded BBMap/BLAST at build time. That is no longer the case: the runtime tools are committed under `runtime/` (via Git LFS) and CI only validates their presence. See [release-process.md](release-process.md) and the Wiki [Release Pipeline](https://github.com/duceppemo/insilicoPCR/wiki/Release-Pipeline) page.

The workflow is defined in `.github/workflows/ci-portable-release.yml` and runs on:

- pushes to `master`: runs the unit tests with coverage (uploaded to Codecov), builds the Linux and Windows portable ZIPs, and stores them as workflow artifacts for 3 days
- pull requests: the same on Linux only; the Windows tests, ZIP and harness run once the change is on `master`
- manual `workflow_dispatch` with a custom version string
- a monthly schedule (the first of the month): the same build, tests and smoke tests on `master`, plus job `newest-tools`, which tests the ZIP without a runtime on the newest conda tools and opens an issue for newer versions to bundle (also run by a manual run)
- version tags matching `v*`: additionally publishes a GitHub Release with the ZIPs and `.sha256` checksum files (archived on Zenodo with a DOI)

## Creating a release

```bash
git tag v0.8.0
git push origin v0.8.0
```

The workflow publishes:

```text
insilicoPCR-0.8.0-linux-x64.zip
insilicoPCR-0.8.0-linux-x64.zip.sha256
insilicoPCR-0.8.0-windows-x64.zip
insilicoPCR-0.8.0-windows-x64.zip.sha256
```

Only portable ZIPs are published — no `.exe`, `.msi`, `.dmg`, `.deb`, or `.rpm` installers.
