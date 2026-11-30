// Modified for Nyanime.
plugins {
    id("mihon.library")
    id("mihon.library.compose")
    kotlin("android")
}

extensions.configure<com.android.build.api.dsl.LibraryExtension>("android") {
    namespace = "mihon.core.navigation"
}

dependencies {
    api(libs.bundles.androidx.navigation3)
    implementation(compose.animation)
    implementation(compose.foundation)
}
