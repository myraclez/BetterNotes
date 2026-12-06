# PDF export page assembly (M2-T17a)

- Added a PDFium export API for a list of blank and copied pages, in the caller's order. Adjacent copies from
  the same source share a PDFium import call so common fonts and images can stay shared.
- The engine writes to a temporary file beside the destination, syncs it, and publishes it with an atomic
  move. Source PDFs are opened read-only. Source and output handles are closed on success, failure and cancellation.
- Host tests exercise page order, copy batching, password forwarding, source protection, and cleanup after a
  failed or cancelled save. `assembleDebug`, `check`, `:app:verifyRoborazziDebug`, `assembleRelease`, and
  `:pdf:assembleDebugAndroidTest` passed. A smoke test with the pinned Windows PDFium build reopened the
  exported PDF and confirmed page order, sizes, rotation, selectable text, and unchanged source bytes.
- All ten PDFium fixture tests passed on the Android 15 (API 35) x86_64 tablet emulator, including the
  native assembly test for mixed page sizes, rotation, rendering and selectable text.
- Notebook content, paper fitting and the reference tablet export performance check are part of M2-T17.
