# Export page selection (M2-T18b)

All, Current, Range and Selected now resolve to zero-based indexes in notebook order. The resolver returns no
selection when there are no eligible pages. Selected skips stale indexes. Range reuses the PDF import parser,
including its existing behavior for reversed ranges and pages beyond the end of the notebook.

Moved the shared parser and its five existing tests to `core-model`. The `:core-model:test` suite and a standalone
Kotlin/JVM run of all nine parser and page-selection tests passed. The full Gradle check requires an Android SDK,
which was unavailable in this workspace. The dialog layout, preview and export actions remain under M2-T18.
