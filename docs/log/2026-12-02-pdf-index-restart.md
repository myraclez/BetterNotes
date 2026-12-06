# M2-T10a · Verify PDF indexing resumes after restart

- Added a host regression test that indexes one imported page and cancels while extracting the next. It then
  closes and reopens Room and reloads the same notebook package in a fresh repository.
- The test checks that the first hit survives the restart, that only the unfinished source page is read, and
  that both search terms resolve to their correct notebook page IDs. Source PDF extraction uses a fake so
  cancellation happens at a deterministic point.
- The targeted `PdfTextIndexerTest` suite, `assembleDebug`, `check`, `:app:verifyRoborazziDebug`, and
  `assembleRelease` passed.
- The remaining native PDFium, WorkManager restart, and editor latency checks are tracked in M2-T10.
