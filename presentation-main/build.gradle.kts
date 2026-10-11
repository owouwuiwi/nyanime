plugins {
    id("mihon.library")
    id("mihon.library.compose")
    kotlin("android")
}

extensions.configure<com.android.build.api.dsl.LibraryExtension>("android") {
    namespace = "it.lorelore.nyanime.presentation.main"
}

kotlin.compilerOptions.freeCompilerArgs.add("-opt-in=androidx.compose.material3.ExperimentalMaterial3Api")

dependencies {
    implementation(project(":presentation-design"))
    api(compose.foundation)
    api(compose.material3.core)
    implementation(compose.material.icons)
    implementation(kotlinx.coroutines.android)
}

val verifyPresentationBoundary = tasks.register("verifyPresentationBoundary") {
    group = "verification"
    description = "Keep Home, Search and Library renderers independent of the application engine."
    val sources = fileTree("src/main") { include("**/*.kt") }
    inputs.files(sources)
    notCompatibleWithConfigurationCache("Inspects presentation dependencies")
    doLast {
        val forbidden = Regex(
            """(?m)^import\s+(eu\.kanade\.(tachiyomi|domain)|tachiyomi\.(data|domain|source)|nyanime\.(extension|tv)|uy\.kohesive\.injekt|app\.cash\.sqldelight|okhttp3|retrofit2)\b""",
        )
        sources.forEach { source ->
            check(!forbidden.containsMatchIn(source.readText())) {
                "Engine dependency in ${source.relativeTo(projectDir)}"
            }
        }
        listOf("debugCompileClasspath", "releaseRuntimeClasspath").forEach { name ->
            configurations.getByName(name).incoming.resolutionResult.allComponents.forEach { component ->
                val projectId = component.id as? org.gradle.api.artifacts.component.ProjectComponentIdentifier
                check(projectId == null || projectId.projectPath in setOf(project.path, ":presentation-design")) {
                    "Engine project on the presentation classpath: $projectId"
                }
            }
        }
    }
}

tasks.named("preBuild") { dependsOn(verifyPresentationBoundary) }
