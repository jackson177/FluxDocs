<div align="center">
  <h1>Flux Docs</h1>
  <p>Scan, read and organize documents with Material 3 Expressive.</p>
  <img src="https://img.shields.io/badge/Android-8.0%2B-3DDC84?style=flat-square&logo=android" alt="Android 8.0 or newer">
  <img src="https://img.shields.io/badge/Version-1.0.1-385C92?style=flat-square" alt="Version 1.0.1">
  <p><a href="https://github.com/jackson177/FluxDocs/releases/download/v1.0.1/FluxDocs-1.0.1.apk"><img src="https://img.shields.io/badge/Download-Flux%20Docs%201.0.1-385C92?style=for-the-badge&logo=android&logoColor=white" alt="Download Flux Docs signed APK"></a></p>
  <p><a href="https://github.com/jackson177/FluxDocs/releases/tag/v1.0.1">Release notes and checksum</a> · <a href="https://github.com/jackson177/FluxDocs/actions/runs/53066175289">Build and tests</a></p>
</div>

## What's new in 1.0.1

- Automatically find accessible PDFs and EPUBs on your device, without creating another copy.
- On first launch, select **Allow access**, then grant Android's all-files access. Flux Docs indexes document names and metadata locally. It opens originals, never deletes them from the device library, and never accesses protected app-private folders.
- The library refreshes when reopening and supports manual refresh. Hide individual device files safely; restore hidden documents under Preferences.
- Install over signed 1.0.0: existing library, notes and bookmarks are retained.

## Features

- Smart document camera via Android's ML Kit scanner: automatic crop, perspective correction, multi-page capture, and cleanup on supported devices.
- Import images or use the system camera, with an integrated perspective crop editor, rotation, document filters, page reordering and PDF generation.
- Import and read PDFs and reflowable text EPUBs, page or chapter navigation, bookmarks, notes, dark reading and zoom.
- On-device Latin-script OCR and document text search; PDF embedded text extraction on Android 15 and OCR for image-based pages.
- Draw highlights and signatures on PDF pages; export a separate flattened annotated PDF, or preserve and export the original.
- Search library titles, folders and recognized text, organize with folders and favorites, share copies.
- Flux navigation: 74 dp app bar (excluding the system navigation inset), 64 × 32 dp sliding pill, 24 dp icons, exact Menu glyphs, dynamic colors, light, dark and OLED.
- Imported documents stay in private app storage; discoverable device documents remain in their original location. No account required. Smart scanning uses Google's device-side scanner and may need a one-time module download.

## Screenshots

Real Android 15 emulator screenshots using synthetic test documents, including the verified 74 dp navigation dock.

<div align="center">
  <img src="docs/screenshots/home-empty.webp" width="30%" alt="home empty">
  <img src="docs/screenshots/library.webp" width="30%" alt="library">
  <img src="docs/screenshots/scan.webp" width="30%" alt="scan">
</div>

<div align="center">
  <img src="docs/screenshots/menu.webp" width="30%" alt="menu">
  <img src="docs/screenshots/highlight.webp" width="30%" alt="highlight">
  <img src="docs/screenshots/epub-reader.webp" width="30%" alt="epub reader">
</div>

<div align="center">
  <img src="docs/screenshots/scan-filter.webp" width="30%" alt="scan filter">
  <img src="docs/screenshots/light.webp" width="30%" alt="light">
  <img src="docs/screenshots/oled.webp" width="30%" alt="oled">
</div>

<div align="center">
  <img src="docs/screenshots/device-library.webp" width="30%" alt="Automatic device library">
  <img src="docs/screenshots/device-reader.webp" width="30%" alt="Open device PDF">
  <img src="docs/screenshots/device-refresh.webp" width="30%" alt="Device document refresh">
</div>

## Build

Requires JDK 17, Android SDK 35 and Gradle 8.10.2.

```sh
gradle testDebugUnitTest assembleDebug
```

The debug package is `com.flux.docs.preview`; signed releases use `com.flux.docs`. The repository's Actions workflow produces the signed artifact using the configured signing secrets.

## Notes

- EPUB reading supports unencrypted, reflowable text; complex layouts, embedded images and DRM books are not supported.
- OCR extracts Latin-script text. A scan saved as PDF contains page images. Recognized text is available in the reader and library search.
- Exporting annotated PDFs rasterizes the pages in a new file; the original remains untouched. Drawn signatures are visual marks, not cryptographic digital signatures.
