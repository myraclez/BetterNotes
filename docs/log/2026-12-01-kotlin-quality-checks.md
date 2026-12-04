# M0-T3b · Kotlin quality checks

`check` runs ktlint for Kotlin source and Gradle scripts and Detekt for the module source trees.
Both tools use Kotlin 2.4-compatible releases pinned in the version catalog. The initial baselines in
`config/quality/` record 3,515 ktlint findings and 564 Detekt findings. See decision 0018 for why the
checks keep a baseline and how to interpret it.

On JDK 21, `:check --continue` failed both tools when temporary naming violations were present in
`app` and `core-model`. After removing the probes, `assembleDebug`, `check`,
`:app:verifyRoborazziDebug`, and `assembleRelease` all passed on JDK 21.
