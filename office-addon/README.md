# Flux Docs Office — experimental add-on

This module is an internal prototype, not a production Office release. It is
opt-in at build time: the normal Flux Docs base APK does not bundle the native
engine. The separate add-on has no launcher icon, no Internet permission, and
no all-files permission. It accepts a single writable private-document URI
from a matching-signature Flux Docs app. The base app uses the Android browser
and installer for a user-initiated optional add-on download when released.

## Engine provenance

The prototype uses the native Collabora Office / LibreOffice engine and
mobile editor frontend from the official Collabora snapshot 26.04.8.0-1064,
revision 83914ad49fd69f354adfcf0e218f4043d199a7bd.
The pinned source is in the official
[Collabora mirror](https://github.com/CollaboraOnline/online.mirror/tree/83914ad49fd69f354adfcf0e218f4043d199a7bd)
and corresponding verified open-source APK assets/native libraries are
downloaded from Collabora's official F-Droid repository. The prepare script
checks SHA-256 against that repository's published signed index; license and
notice files are retained in the prepared APK. The original source is MPL 2.0;
additional bundled components have their own licenses. One source-only patch
skips requesting broad legacy storage permission when an explicit content URI
grant exists. A production distribution must review the corresponding-source
and third-party license obligations, use an unbranded build configured from
upstream source, and test ARM64 on a handset. No snapshot binaries are committed.

## Build the debug prototype

From the repository root:

    python3 office-addon/tools/prepare_engine.py --abi x86_64
    gradle -PwithOfficeAddon=true :app:assembleDebug :office-addon:assembleDebug

The same debug keystore signs both APKs. Install the two matching debug APKs
on an x86_64 emulator. The main app discovers Office types with consent and
can open an editable copy using the native editor. Production signing and
release publication are separate from this proof of concept.

For ARM64 prototype preparation use the arm64-v8a argument. Do not treat the
experimental snapshot or untested editor workflows as Microsoft feature
parity. This is an Office engine integration experiment, not an official
Microsoft or Collabora product.

## Source-built production candidate

The dedicated source-build workflow runs the pinned upstream engine build with
the official Android NDK and the ARM64 distro, then builds the mobile library
with upstream branding disabled. The translation revision and exact input
options are recorded along with SHA-256 checksums and upstream source/third-party
notices. It produces an **unsigned** candidate, not an automatically published APK.
The separate Flux release signing job must verify source provenance, Android
16 KiB native library alignment, same signature as Flux Docs, the package and
permission boundary, and successful on-device edit/export/reopen tests.

    bash office-addon/tools/build_source_engine.sh arm64-v8a /path/to/build
    python3 office-addon/tools/prepare_engine.py --abi arm64-v8a \
      --application-id com.flux.docs.office \
      --built-aar /path/to/build/engine-arm64-v8a.aar \
      --source /path/to/build/source
    gradle -PwithOfficeAddon=true :office-addon:assembleRelease

The production Gradle task rejects a snapshot-prepared directory.
