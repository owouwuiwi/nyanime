// Modified for Nyanime.
plugins {
    id("mihon.library")
    kotlin("android")
}

extensions.configure<com.android.build.api.dsl.LibraryExtension>("android") {
    namespace = "mihon.core.metro"
}

dependencies {
    api(libs.metro.runtime)
}
