// Modified for Nyanime.
plugins {
    id("mihon.library")
    kotlin("android")
    kotlin("plugin.serialization")
}

extensions.configure<com.android.build.api.dsl.LibraryExtension>("android") {
    namespace = "mihon.core.archive"
}

dependencies {
    implementation(libs.jsoup)
    implementation(projects.core.libarchive)
    implementation(libs.unifile)

    testImplementation(libs.junit)
    testRuntimeOnly(libs.junit.launcher)
}
