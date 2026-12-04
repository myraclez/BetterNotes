# M2-T15a · Host library search timing

Replaced the single-line search fixture with 1,000 notebooks and 11,996 pages of synthetic English and
German study notes. It fills a file-backed Room index with typed text and 200 pages of PDF text, then
times the first `NotebookRepository.search` call with the default result limit. The test checks the first
hit's notebook, page, and highlighted snippet, plus a separate PDF text hit.

On JDK 21, the focused test returned its first batch in 12.5 ms on the host and the final full storage suite
reported 40.9 ms. Timing starts at the repository call after seeding the index. Run
`./gradlew :core-storage:testDebugUnitTest --tests '*LibrarySearchTimingTest' --rerun` for another reading.
M2-T15 tracks the Android benchmark and the 150 ms reference-tablet gate.

`assembleDebug check`, `:app:verifyRoborazziDebug`, and `assembleRelease` passed in separate Gradle invocations.
