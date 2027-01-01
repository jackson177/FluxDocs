<div align="center">
  <h1>Flux Docs</h1>
  <p>Scan, read and organize documents with Material 3 Expressive.</p>
  <img src="https://img.shields.io/badge/Android-8.0%2B-3DDC84?style=flat-square&logo=android" alt="Android 8.0 or newer">
  <img src="https://img.shields.io/badge/Version-1.0.0-385C92?style=flat-square" alt="Version 1.0.0">
</div>

## Features

- Smart document camera via Android's ML Kit scanner: automatic crop, perspective correction, multi-page capture, and cleanup on supported devices.
- Import images or use the system camera, with an integrated perspective crop editor, rotation, document filters, page reordering and PDF generation.
- Import and read PDFs and reflowable text EPUBs, page or chapter navigation, bookmarks, notes, dark reading and zoom.
- On-device Latin-script OCR and document text search; PDF embedded text extraction on Android 15 and OCR for image-based pages.
- Draw highlights and signatures on PDF pages; export a separate flattened annotated PDF, or preserve and export the original.
- Search library titles, folders and recognized text, organize with folders and favorites, share copies.
- Flux navigation: 74 dp app bar (excluding the system navigation inset), 64 × 32 dp sliding pill, 24 dp icons, exact Menu glyphs, dynamic colors, light, dark and OLED.
- Files stay in private app storage. No account required. Smart scanning uses Google's device-side scanner and may need a one-time module download.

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
