// Android 37.0 build of the original libarchive-android 1.1.7 Java sources.
// The upstream Android library is only an immutable input for the four JNI objects.
import com.android.build.api.dsl.LibraryExtension
import com.android.build.api.variant.LibraryAndroidComponentsExtension
import java.security.MessageDigest
import javax.inject.Inject

plugins {
    id("com.android.library")
}

extensions.configure<LibraryExtension>("android") {
    namespace = "me.zhanghai.android.libarchive"
    compileSdk = 37
    defaultConfig {
        minSdk = 21
        consumerProguardFiles("proguard-rules.pro")
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
}

val nativeArchive = configurations.create("libarchiveNativeInput") {
    isCanBeConsumed = false
    isCanBeResolved = true
    isTransitive = false
}

dependencies {
    implementation("androidx.annotation:annotation:1.10.0")
    // This Java-only module has no Kotlin plugin to align Annotation's transitive stdlib.
    val kotlinVersion = kotlinx.gradle.get().versionConstraint.requiredVersion
    constraints {
        implementation("org.jetbrains.kotlin:kotlin-stdlib:$kotlinVersion")
    }

    // Keep classes.jar, AAR metadata, and the published manifest off the Android classpath.
    val upstream = libs.libarchive.get()
    val module = upstream.module
    add(nativeArchive.name, "${module.group}:${module.name}:${upstream.versionConstraint.requiredVersion}@aar")
}

@CacheableTask
abstract class PrepareLibarchiveJni : DefaultTask() {
    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val archive: RegularFileProperty

    @get:InputFiles
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val upstreamFiles: ConfigurableFileCollection

    @get:OutputDirectory
    abstract val outputDirectory: DirectoryProperty

    @get:Inject
    abstract val archives: ArchiveOperations

    @get:Inject
    abstract val operations: FileSystemOperations

    @TaskAction
    fun extract() {
        val aar = archive.get().asFile
        val digest = "060587bbec1b6b79f8b1fd02eebfbe638174d7889a6c3cfd6ce3f34b5da4d46b"
        check(aar.sha256() == digest) { "Expected the original libarchive-android 1.1.7 AAR" }
        val expected = mapOf(
            "Archive.java" to "17a366726df9143fd77aa9c26b2b63ce4dc5f67381e42e9421b654dd767977bc",
            "ArchiveEntry.java" to "e4257d3b442c16ba78f89e44e5c071bef4b396e9896f58e1ff1f5a0e10c65974",
            "ArchiveException.java" to "ea6cf3e0a2104d55a9e28049bac61b16f9f62cc045ed569a51f66ac3ab41d4c3",
            "AndroidManifest.xml" to "b7fff84611118cd26619158b99f2dc35fc62fb2367825d707763658b380a96bc",
            "proguard-rules.pro" to "6d05775842e33c44117424720509461e27920101ab18ff2c03b0c0dce51381fc",
            "LICENSE" to "cfc7749b96f63bd31c3c42b5c471bf756814053e847c10f3eb003417bc523d30",
        )
        val files = upstreamFiles.files
        check(files.size == expected.size && files.associate { it.name to it.sha256() } == expected) {
            "libarchive-android source, manifest, consumer rules or license differ from the reviewed tag"
        }

        val objects = listOf("arm64-v8a", "armeabi-v7a", "x86", "x86_64").map { "$it/libarchive-jni.so" }
        operations.sync {
            from(archives.zipTree(aar)) {
                include(objects.map { "jni/$it" })
                eachFile { path = path.removePrefix("jni/") }
            }
            includeEmptyDirs = false
            into(outputDirectory)
        }
        check(objects.all { outputDirectory.file(it).get().asFile.isFile }) { "Missing libarchive JNI object" }
    }

    private fun File.sha256() = MessageDigest.getInstance("SHA-256")
        .digest(readBytes())
        .joinToString("") { "%02x".format(it) }
}

extensions.configure<LibraryAndroidComponentsExtension>("androidComponents") {
    onVariants { variant ->
        val task = tasks.register<PrepareLibarchiveJni>(
            "prepare${variant.name.replaceFirstChar(Char::uppercase)}LibarchiveJni",
        ) {
            archive.set(layout.file(nativeArchive.elements.map { it.single().asFile }))
            upstreamFiles.from(fileTree("src/main"), file("proguard-rules.pro"), file("LICENSE"))
            outputDirectory.set(layout.buildDirectory.dir("generated/libarchiveJni/${variant.name}"))
        }
        checkNotNull(variant.sources.jniLibs).addGeneratedSourceDirectory(task) { it.outputDirectory }
    }
}
