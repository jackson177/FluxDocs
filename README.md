<div align="center">
  <img src="docs/icon.svg" width="112" alt="Flux Docs launcher icon">
  <h1>Flux Docs</h1>
  <p>Scan, read and organize documents with Material 3 Expressive.</p>
  <img src="https://img.shields.io/badge/Android-8.0%2B-3DDC84?style=flat-square&logo=android" alt="Android 8.0 or newer">
  <img src="https://img.shields.io/badge/Version-1.1.0-385C92?style=flat-square" alt="Version 1.1.0">
  <p><a href="https://github.com/jackson177/FluxDocs/releases/download/v1.1.0/FluxDocs-1.1.0.apk"><img src="https://img.shields.io/badge/Download-Flux%20Docs%201.1.0-385C92?style=for-the-badge&logo=android&logoColor=white" alt="Download Flux Docs signed APK"></a></p>
  <p><a href="https://github.com/jackson177/FluxDocs/releases/tag/v1.1.0">Release notes and checksum</a> · <a href="https://github.com/jackson177/FluxDocs/actions/runs/53127249544">Build and tests</a></p>
</div>

## What's new in 1.1.0

- **Gesture reader** — swipe horizontally between PDF pages / EPUB chapters, or choose continuous vertical scrolling from the reader menu. Pinch, double-tap to zoom or reset, and pan zoomed pages.
- **PDF toolkit** — merge, split, compress eligible scanned images, reorder, rotate and extract into new copies. Export marked-up PDFs with the original geometry and selectable text preserved.
- **Smarter library** — PDF previews, folder browsing, name/date/size sorting and title/folder/text search.
- **Pro scanner** — searchable PDF output with offline Arabic and English OCR, A4 or original proportions, stable per-page filters and thumbnail navigation.
- **Signed upgrade** — install directly over 1.0.1 to keep your existing documents, bookmarks and notes. The 1.1.0 APK uses the same signing certificate.

## Features

- Smart document camera via Android's ML Kit scanner: automatic crop, perspective correction, multi-page capture, and cleanup on supported devices.
- Import images or use the system camera, with an integrated perspective crop editor, rotation, document filters, page reordering and PDF generation.
- Import and read PDFs and reflowable text EPUBs, page or chapter navigation, bookmarks, notes, dark reading and zoom.
- On-device Arabic and English OCR, searchable scan PDFs and document text search; embedded text extraction and OCR for image-based pages.
- Draw highlights and signatures on PDF pages; export a separate annotated PDF with selectable text and original page geometry, or preserve and export the original.
- Search library titles, folders and recognized text, browse folders, preview PDF thumbnails, sort documents, organize favorites, and share copies.
- Flux navigation: 74 dp app bar (excluding the system navigation inset), 64 × 32 dp sliding pill, 24 dp icons, exact Menu glyphs, dynamic colors, light, dark and OLED.
- Imported documents stay in private app storage; discoverable device documents remain in their original location. No account required. Smart scanning uses Google's device-side scanner and may need a one-time module download.

## Screenshots

Real Android 15 emulator screenshots from the 1.1.0 build using synthetic test documents. The automated tests exercise offline Arabic and English recognition, PDF tools and multi-touch gestures. The smart camera needs a physical-device check.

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

<div align="center">
  <img src="docs/screenshots/pdf-toolkit.webp" width="30%" alt="PDF toolkit">
  <img src="docs/screenshots/folder-browse.webp" width="30%" alt="Browse device folders">
  <img src="docs/screenshots/reader-continuous.webp" width="30%" alt="Continuous PDF reader">
</div>

<div align="center">
  <img src="docs/screenshots/reader-pinch.webp" width="30%" alt="Pinch-zoom PDF">
  <img src="docs/screenshots/reader-horizontal.webp" width="30%" alt="Horizontal PDF pages">
  <img src="docs/screenshots/scan-export.webp" width="30%" alt="Searchable A4 scan options">
</div>

## Build

Requires JDK 17, Android SDK 35 and Gradle 8.10.2.

```sh
gradle testDebugUnitTest assembleDebug
```

The debug package is `com.flux.docs.preview`; signed releases use `com.flux.docs`. The repository's Actions workflow produces the signed artifact using the configured signing secrets.

## Notes

- EPUB reading supports unencrypted, reflowable text; complex layouts, embedded images and DRM books are not supported.
- OCR supports Arabic and English (recognition quality depends on the source image). The searchable PDF option adds an invisible text layer; image-only PDF is also available. Model files are bundled and OCR is on-device.
- Toolkit outputs and annotated PDFs are separate files; originals remain untouched. Compress targets eligible image content, and already-optimized PDFs may not shrink. Interactive forms and bookmarks in a source PDF may not transfer to split or extracted copies. Drawn signatures are visual marks, not cryptographic digital signatures.
