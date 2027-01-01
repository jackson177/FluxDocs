<div align="center">
  <img src="docs/icon.svg" width="112" alt="Flux Docs launcher icon">
  <h1>Flux Docs</h1>
  <p>Scan, read and organize documents with Material 3 Expressive.</p>
  <img src="https://img.shields.io/badge/Android-8.0%2B-3DDC84?style=flat-square&logo=android" alt="Android 8.0 or newer">
  <img src="https://img.shields.io/badge/Version-1.1.1-385C92?style=flat-square" alt="Version 1.1.1">
  <p><a href="https://github.com/jackson177/FluxDocs/releases/download/v1.1.1/FluxDocs-1.1.1.apk"><img src="https://img.shields.io/badge/Download-Flux%20Docs%201.1.1-385C92?style=for-the-badge&logo=android&logoColor=white" alt="Download Flux Docs signed APK"></a></p>
  <p><a href="https://github.com/jackson177/FluxDocs/releases/tag/v1.1.1">Release notes and checksum</a> · <a href="https://github.com/jackson177/FluxDocs/actions/runs/53131785815">Build and tests</a></p>
</div>

> **Development note:** main is prototyping a separately installed offline Office editor add-on for 1.2.0. The signed 1.1.1 release above remains the stable download; the Office prototype is not yet a published release. See [the add-on prototype notes](office-addon/README.md).

## What's new in 1.1.1

- **Flux home carousel** — recent PDFs appear in the same animated multi-browse carousel as Flux Files; swipe and tap a selected document to open it.
- **Themed header icon** — tap the top-left Flux Docs icon to switch between original and wallpaper-themed artwork, or change it in Preferences.
- **Expressive overlays** — redesigned reader and sorting menus, connected document-action sheets, rounded dialogs and filled primary actions.
- **Responsive reader** — all six reader action pills stay visible instead of clipping; larger system fonts reflow the grid and footer. Scanner tools also fit the available width.
- **Square FAB** — the extended Scan document button smoothly contracts to a rounded 56 dp square, matching Flux Weather.
- Everything from 1.1.0 remains: PDF tools, gesture reader, folder browsing and offline bilingual searchable A4 scans. Install over signed 1.1.0.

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

Real Android 15 emulator screenshots from 1.1.1 using synthetic documents. The regression suite verified the carousel, themed header, square FAB, responsive reader tools, six PDF operations, multi-touch gestures and bilingual OCR. Physical smart-camera capture still needs a handset check.

<div align="center">
  <img src="docs/screenshots/home-carousel.webp" width="30%" alt="Recent PDF carousel">
  <img src="docs/screenshots/library.webp" width="30%" alt="PDF thumbnails and library">
  <img src="docs/screenshots/pdf-toolkit.webp" width="30%" alt="PDF toolkit">
</div>

<div align="center">
  <img src="docs/screenshots/reader-compact.webp" width="30%" alt="All reader tools on a 360 dp screen">
  <img src="docs/screenshots/reader-continuous.webp" width="30%" alt="Continuous reading">
  <img src="docs/screenshots/scan-export.webp" width="30%" alt="Searchable A4 scan export">
</div>

<div align="center">
  <img src="docs/screenshots/themed-header.webp" width="30%" alt="Themed top-left icon">
  <img src="docs/screenshots/fab-square.webp" width="30%" alt="Rounded square FAB">
  <img src="docs/screenshots/reader-expressive-menu.webp" width="30%" alt="Expressive reader menu">
</div>

<div align="center">
  <img src="docs/screenshots/document-options.webp" width="30%" alt="Expressive document actions">
  <img src="docs/screenshots/sort-menu.webp" width="30%" alt="Rounded sorting menu">
  <img src="docs/screenshots/reader-large-font.webp" width="30%" alt="Larger font toolbar layout">
</div>

<div align="center">
  <img src="docs/screenshots/folder-browse.webp" width="30%" alt="Device folder browsing">
  <img src="docs/screenshots/highlight.webp" width="30%" alt="PDF marks">
  <img src="docs/screenshots/epub-reader.webp" width="30%" alt="EPUB reader">
</div>

<div align="center">
  <img src="docs/screenshots/scan-filter.webp" width="30%" alt="Visible scanner tool pills">
  <img src="docs/screenshots/light.webp" width="30%" alt="Light theme">
  <img src="docs/screenshots/oled.webp" width="30%" alt="OLED theme">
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
