# PDF import page-range whitespace

M2-T6 now accepts tabs and line breaks between page numbers and ranges. This supports lists pasted into the PDF
import dialog, including lists with Windows line endings. Existing separators and dash variants still work.

The new JUnit regression failed on the original parser and passed after the fix. All six `PageRangesTest` cases
passed when run directly with Kotlin 2.4.0, JUnit 4.13.2 and JDK 21. The fresh-checkout `./gradlew check` stopped at
configuration because this machine has no Android SDK. The import dialog still needs its device checks.
