# Status

The current state of the project. A new agent must be able to continue from this file and `docs/TASKS.md` alone.
What changed and when is in `docs/log/`: one file per change, so pull requests do not collide
(see "Handoff protocol" in `AGENTS.md`). Keep this file short: it describes now, not history.

## Current state

- **Phase:** M2 · PDF, search and export. M2-T1 to M2-T4, M2-T8, M2-T9 and M2-T11 are done. PDF text indexing
  (M2-T10) and notebook search (M2-T12) are implemented and wait for device checks. The handwriting decision
  (M2-T13) is recorded; M2-T13a and M2-T13c compared four recognizers in German and English. The next handwriting
  task is M2-T13d (search recall on real BetterNotes pages). M1 is done in code. M0 and M1 device gates are still
  pending. The PDF export page assembly code (M2-T17a) is ready for its Android fixture.
- **Task in progress:** none open in code. Device checks still open: M1-T11 (text), M1-T12 (pictures), M1-T13
  (shapes), M1-T14 (folders), M1-T15 (library index), and M2-T5 to M2-T7, M2-T10 and M2-T12 (see "Next step").
- **Main branch builds:** yes. `./gradlew check`, `./gradlew :app:verifyRoborazziDebug` and
  `./gradlew assembleRelease` pass. The unsigned arm64 release APK is about 11.7 MB (R8 on, PDFium included).
  Device timing and the native PDFium test run for the search work are still open.
- **What works (verified by tests):** notebook storage and page logs, crash-tail recovery, undo/redo model,
  eraser and lasso hit testing, selection kept on the page, thumbnail cache files, settings, PDF import with links
  and outline, search index with typed text and embedded PDF text, library search, notebook search, and the look
  of library, new notebook dialog, settings, offline open-source licenses, editor toolbar, and start animation
  (screenshots in `app/src/test/screenshots`).
- **PDF export:** Page selection and layout are implemented (M2-T17c). Writing the PDF and the export dialog
  are open (M2-T17 and M2-T18).
- **On a device (phone, Samsung Galaxy A56, 1080 × 2340, font scale 1.3):** M1-T8 phone pass done on 2026-11-27.
  Cold start 530–800 ms (debug build). Pass: write, stroke eraser, undo/redo, lasso select, move, recolor,
  duplicate, page buttons, pages panel with ink thumbnails (live while writing), force-stop and reopen (all edits
  kept, reopens on the last page). No crash in logcat. Tile cache (M1-T10): janky frames while flipping and
  writing down from about 50 % to about 20 %, 90th percentile 48 ms to 22 ms (debug build, decision 0006).
  Not tested yet: stylus, pinch zoom and two-finger flip (adb cannot send multi-touch), any tablet.

## Next step

Anyone can pick up an open task in `docs/TASKS.md` (see `CONTRIBUTING.md` for how to claim one). Tasks that need a
device are marked `needs device`. What is waiting for a device:

1. On a tablet: rest of **M1-T8** (stylus, zoom, two-finger flip), M0-T5/M0-T8 device checks, M0-T6 latency
   measurement ([decision 0019](decisions/0019-pen-to-pixel-measurement.md)) and M0-T9 benchmarks.
2. **Phone checks** (any Android 10+ phone): M1-T11 (place a text box, type, move it with the round handle,
   Done, Delete, undo, force-stop and reopen) and M1-T12 (More → Insert picture, move, resize from the corner,
   Delete, undo, reopen, duplicate the notebook). M1-T13: with the pen draw a line, rectangle, triangle and circle
   and hold the pen still for half a second at the end (it should snap, with a tick); with the Shapes tool (More →
   Shapes on phones) draw the same and lift; check that handwriting is never changed and undo restores the stroke.
   M1-T14: New → Folder, open it, create a notebook inside, Move to folder from the notebook menu, back button and
   system back, rename and delete a folder (its notebooks go to the trash), restore one (it comes back at the top).
   M1-T15: open the app with existing notebooks after the update (all still there), create, rename and delete one,
   force-stop and reopen; look at the cold start time in logcat (`Displayed ... MainActivity`).
   M2-T5 to M2-T7, what is left after the phone pass of 2026-11-28: the password prompt (wrong password message,
   Cancel leaves no notebook, asks again after force-stop), a damaged or renamed non-PDF file (short message), in
   the import dialog leaving pages out by tapping and by typing a range and changing the cover, editor long-press
   Add page → Insert PDF pages (lands after the current page and jumps there), and Share → BetterNotes from another
   app (closed and open). Watch the first-page time in logcat for a 100-page PDF.
   Also check the app icon on the home screen.
3. **M2-T10:** run `./gradlew :pdf:connectedDebugAndroidTest` for the new JNI fixtures. On the reference tablet,
   check that writing and page flips stay within budget while an imported PDF is being indexed. Import a PDF with
   text, restart the app during indexing, and search for a word unique to an imported page. Confirm the hit opens
   the right page. M2-T10a covers restart recovery and search hit page IDs in the host suite.
4. **M2-T12:** run `./gradlew :pdf:connectedDebugAndroidTest`, then open a notebook with typed text and an
   imported PDF. Check next and previous, selection by page, and alignment of highlights during pan and zoom.
   Measure the editor on the reference tablet with search closed and open.
5. **M2-T13d:** record short purpose-written BetterNotes pages on the reference tablet in German, English and
   both languages. Include everyday terms, umlauts and ß. Keep the test notes local and use the
   [page-query evaluator](../tools/handwriting/README.md#search-queries-on-notebook-pages) to compare expected hits
   and misses across the candidates from decision 0015 before choosing an engine for M2-T13b.
6. **M2-T15:** run the 1,000-notebook workload from M2-T15a on the reference tablet and record the time to first
   results against the 150 ms target. The host test now measures the repository query over 11,996 pages.
7. **M2-T17a:** run `./gradlew :pdf:connectedDebugAndroidTest`. The export fixture reopens a mixed PDF to check
   page order, sizes, rotation, selectable text and rendered content.

Without a device: M0-T3b (ktlint, detekt) is independent.

## Known problems / open questions

- Open questions 1 and 3–8 in `docs/PLAN.md` still use their defaults. Question 7 is answered (free and open
  source, decision 0017); question 2 uses the default (0.8 s animation, cold starts only). See `docs/decisions/0002`.
- Inter is not bundled yet; the system sans-serif is used (M0-T4b needs the maintainer's OK to add the font file).
- Android Lint caches its analysis in the Gradle build cache and does not see edits to `local.properties`.
  If lint reports a stale `PropertyEscape` error, run `./gradlew :app:lintAnalyzeDebug --rerun --no-build-cache`.
- `local.properties` must escape the drive colon on Windows: `sdk.dir=C\:/Users/<you>/AppData/Local/Android/Sdk`.
  Keep `local.properties` out of Git.
- **Handwriting and OCR:** the maintainer approved optional German and English handwriting model downloads
  requested in Settings. The no-telemetry rule still applies. Decision 0015 rules out ML Kit Digital Ink and
  identifies the next candidate evaluation. Scanned PDF OCR still needs its own engine decision.
