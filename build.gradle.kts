plugins {
    base
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.roborazzi) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.detekt)
}

// The allowed module graph from AGENTS.md section 3. A module may only depend on the modules listed here.
// Change this map only together with AGENTS.md.
val allowedModuleDependencies: Map<String, List<String>> = mapOf(
    ":app" to listOf(
        ":library", ":editor", ":settings", ":browser", ":chatgpt", ":backup", ":pdf", ":design",
        ":core-storage", ":core-model",
    ),
    ":editor" to listOf(":ink", ":pdf", ":core-storage", ":core-model", ":design"),
    ":library" to listOf(":pdf", ":core-storage", ":core-model", ":design"),
    ":settings" to listOf(":core-storage", ":core-model", ":design"),
    ":ink" to listOf(":core-model"),
    ":pdf" to listOf(":core-model", ":core-storage"),
    ":backup" to listOf(":core-storage", ":core-model"),
    ":browser" to listOf(":core-model", ":design"),
    ":chatgpt" to listOf(":core-model", ":design"),
    ":core-storage" to listOf(":core-model"),
    ":core-model" to emptyList(),
    ":design" to emptyList(),
)

abstract class VerifyModuleGraph : DefaultTask() {
    @get:Input
    abstract val actual: MapProperty<String, List<String>>

    @get:Input
    abstract val allowed: MapProperty<String, List<String>>

    @TaskAction
    fun verify() {
        val allowedMap = allowed.get()
        val problems = actual.get().flatMap { (module, deps) ->
            val ok = allowedMap[module]
            if (ok == null) {
                listOf("$module is not in the allowed module graph (root build.gradle.kts and AGENTS.md section 3)")
            } else {
                deps.filterNot { it in ok }.map { "$module must not depend on $it" }
            }
        }
        if (problems.isNotEmpty()) {
            throw GradleException("Module graph rules broken:\n" + problems.joinToString("\n"))
        }
    }
}

val verifyModuleGraph = tasks.register<VerifyModuleGraph>("verifyModuleGraph") {
    group = "verification"
    description = "Checks module dependencies against the rules in AGENTS.md section 3."
    allowed.set(allowedModuleDependencies)
}

gradle.projectsEvaluated {
    val graph = subprojects.associate { project ->
        project.path to project.configurations
            .filter { it.name in setOf("api", "implementation", "compileOnly", "runtimeOnly") }
            .flatMap { configuration -> configuration.dependencies.withType<ProjectDependency>().map { it.path } }
            .distinct()
    }
    verifyModuleGraph.configure { actual.set(graph) }
}

tasks.named("check") { dependsOn(verifyModuleGraph) }

val ktlintClasspath =
    configurations.create("ktlintClasspath") {
        isCanBeConsumed = false
        attributes.attribute(Bundling.BUNDLING_ATTRIBUTE, objects.named(Bundling.SHADOWED))
    }
dependencies { add(ktlintClasspath.name, libs.ktlint.cli) }

// Select source trees directly so AGP's built-in Kotlin is covered alongside the JVM module.
val ktlintPatterns = listOf("**/*.gradle.kts", "*/src/**/*.kt", "*/src/**/*.kts")
val ktlintExcludes = listOf("**/build/**", "**/.gradle/**")
val ktlintBaseline = layout.projectDirectory.file("config/quality/ktlint-baseline.xml")
val ktlintReport = layout.buildDirectory.file("reports/ktlint/ktlint.xml")
val ktlintInputs =
    fileTree(projectDir) {
        include(ktlintPatterns + "**/.editorconfig")
        exclude(ktlintExcludes)
    }
val ktlintCheck =
    tasks.register<JavaExec>("ktlintCheck") {
        group = "verification"
        description = "Checks Kotlin source and build scripts against the ktlint baseline."
        classpath = ktlintClasspath
        mainClass.set("io.github.ktlint.core.Main")
        inputs.files(ktlintInputs).withPathSensitivity(PathSensitivity.RELATIVE)
        // The CLI generates a baseline if the file is absent. Declare it as a required input to fail instead.
        inputs.file(ktlintBaseline).withPathSensitivity(PathSensitivity.RELATIVE)
        outputs.file(ktlintReport)
        args(
            "--baseline=${ktlintBaseline.asFile}",
            "--relative",
            "--reporter=plain",
            "--reporter=checkstyle,output=${ktlintReport.get().asFile}",
        )
        args(ktlintPatterns + ktlintExcludes.map { "!$it" })
    }

detekt {
    source.setFrom(subprojects.map { it.layout.projectDirectory.dir("src") })
    config.setFrom("config/quality/detekt.yml")
    baseline = file("config/quality/detekt-baseline.xml")
    buildUponDefaultConfig = true
}

tasks.named("check") { dependsOn(ktlintCheck) }
