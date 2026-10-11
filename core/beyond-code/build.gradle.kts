plugins {
    id("mihon.library")
    kotlin("android")
}

extensions.configure<com.android.build.api.dsl.LibraryExtension>("android") {
    namespace = "it.noire342.beyondcode"
    defaultConfig { consumerProguardFiles("consumer-rules.pro") }
}

dependencies {
    implementation(libs.brotli.decoder)
    testImplementation(libs.bundles.test)
    testRuntimeOnly(libs.junit.launcher)
}
