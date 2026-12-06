# 0018 · Kotlin quality checks

- **Date** 2026-12-01
- **Status** Accepted
- **Task** M0-T3b

Run ktlint and Detekt as build-time checks. The version catalog pins both tools and neither is packaged
in the app. CI already runs `check`, so the workflow can keep its existing JDK and permissions.

- ktlint 2.0.0-ALPHA-4 parses with Kotlin 2.4.10 and targets Java 17. Run the CLI from Gradle with
  explicit Kotlin source and script paths so coverage includes Android modules with AGP's built-in
  Kotlin. [ktlint release](https://github.com/ktlint/ktlint/releases/tag/2.0.0-ALPHA-4)
- Detekt 2.0.0-alpha.7 supports the Kotlin 2.4 toolchain and AGP 9.5.3. Apply the Gradle plugin at
  the root and analyze the modules' source trees with the default rule set and the project's Compose
  naming convention. [Detekt changelog](https://detekt.dev/changelog-2.0.0/)

Move to stable ktlint and Detekt releases once they support Kotlin 2.4.

The checked-in baselines capture existing findings so the checks can start enforcing new code without a
repository-wide reformat. Remove specific baseline entries when fixing their findings. A tool update can
change rule IDs and findings. Review the baseline diff alongside any version change. ktlint keys its
entries by file, line, column, and rule, so moving a line with an existing finding can surface it again.
