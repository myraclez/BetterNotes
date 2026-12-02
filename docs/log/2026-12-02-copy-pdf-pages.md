# M2-T17a · Copy original PDF pages for export

- Added `PdfiumEngine.exportPages` to copy ordered page selections from one or more PDFs and insert blank pages
  of a specified size. Callers can supply a session password for a protected source. The export itself is unencrypted.
- PDFium copies original page objects under decision 0012, keeping rotation and embedded text. The output is first
  written beside the destination, then atomically moved there. A failed write leaves the previous export in place.
  The implementation uses [PDFium page import](https://pdfium.googlesource.com/pdfium/+/refs/heads/main/public/fpdf_ppo.h)
  and [PDFium save](https://pdfium.googlesource.com/pdfium/+/refs/heads/main/public/fpdf_save.h).
- Host tests exercise page order and offsets, source protection, and cleanup after a failed save. The native test
  reopens an export with rotated text pages, a blank page, a repeated page and a page from a protected source.
- `assembleDebug`, `check`, `:app:verifyRoborazziDebug`, `assembleRelease`, and `:pdf:assembleDebugAndroidTest`
  passed. The unsigned release APK is about 11.7 MB. No Android device was connected for
  `:pdf:connectedDebugAndroidTest` or tablet latency measurements.
- M2-T17 will add notebook overlays and measure the editor while export runs. M2-T18 will connect export to the UI.
