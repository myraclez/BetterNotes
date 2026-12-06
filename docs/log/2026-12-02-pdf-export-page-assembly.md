# PDF export page assembly (M2-T17a)

- Added a PDFium export API for a list of blank and copied pages, in the caller's order. Adjacent copies from
  the same source share a PDFium import call so common fonts and images can stay shared.
- The engine writes to a temporary file beside the destination, syncs it, and publishes it with an atomic
  move. Source PDFs are opened read-only. Source and output handles are closed on success, failure and cancellation.
- Host tests exercise page order, copy batching, password forwarding, source protection, and cleanup after a
  failed or cancelled save. `assembleDebug`, `check`, `:app:verifyRoborazziDebug`, `assembleRelease`, and
  `:pdf:assembleDebugAndroidTest` passed. A smoke test with the pinned Windows PDFium build reopened the
  exported PDF and confirmed page order, sizes, rotation, selectable text, and unchanged source bytes.
- The Android fixture exercises the same export through JNI, including rendering an imported page.
  Running it on Android is still open.
- Notebook content, paper fitting and the reference tablet export performance check are part of M2-T17.

On the Android 15 (API 35) x86_64 tablet emulator, all ten PDFium fixture tests passed, including assembly
with rotation and selectable text. Full notebook export and reference-tablet timing remain part of M2-T17.
