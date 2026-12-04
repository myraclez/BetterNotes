# M0-T3b · Rebase quality checks onto main

Rebased the quality checks onto main at `812e95e`. Fixed new ktlint and Detekt findings in the
open-source licenses UI, PDF indexing restart test, and PDF export filename code. Extracted the
settings sidebar and heading to bring screen length and complexity within Detekt's limits.

Kept the original Detekt baseline. In the ktlint baseline, moved existing exceptions to the new
locations of unchanged source lines and dropped 74 entries for removed or reformatted lines.
No new findings were added to either baseline.

Verified on JDK 25 with `./gradlew assembleDebug test check :app:verifyRoborazziDebug`.
