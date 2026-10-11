# Android archive reader

This module builds the [libarchive-android 1.1.7 Java bindings](https://github.com/zhanghai/libarchive-android/tree/v1.1.7/library)
for Android SDK 37.0. The published AAR requires SDK 37.2. Its JNI libraries
contain libarchive 3.8.8 and support 16 KiB pages on arm64-v8a and x86_64.
Building the bindings here keeps the application's existing Android build
toolchain and the upstream JNI implementation together.

## Reviewed inputs

The [source snapshot](https://codeload.github.com/zhanghai/libarchive-android/zip/7e26bae26b038eb074f64778feed40269cdc6c48)
is commit `7e26bae26b038eb074f64778feed40269cdc6c48` at tag `v1.1.7`.
The reviewed ZIP has SHA-256 `5e4a231b326d6aa223eaaa8992833c0bd4c8c8638e8fb72a52c2745eee3b824a`.

The following files are verbatim copies from that snapshot.

| Upstream | Local |
| --- | --- |
| `LICENSE` | [LICENSE](LICENSE) |
| `library/src/main/AndroidManifest.xml` | [AndroidManifest.xml](src/main/AndroidManifest.xml) |
| `library/src/main/java/me/zhanghai/android/libarchive/` | [Archive, ArchiveEntry and ArchiveException](src/main/java/me/zhanghai/android/libarchive/) |
| `library/proguard-rules.pro` | [R8 consumer rules](proguard-rules.pro) |

The [official Maven AAR](https://repo.maven.apache.org/maven2/me/zhanghai/android/libarchive/library/1.1.7/library-1.1.7.aar)
has SHA-256 `060587bbec1b6b79f8b1fd02eebfbe638174d7889a6c3cfd6ce3f34b5da4d46b`.
The private, non-transitive `libarchiveNativeInput` configuration resolves the
AAR as a build input. A cacheable task checks the archive and all six source
file hashes, then extracts just `jni/<abi>/libarchive-jni.so` for the four
supported ABIs. The original AAR remains intact. Its compiled classes, manifest
and SDK metadata stay outside the application's dependency graph. AGP builds
this module's Android manifest, classes and metadata using SDK 37.0, minimum
API 21, Java 11 and AndroidX Annotation 1.10.0.

## Verify the build

Use the project's JDK 21 and Android SDK 37.0. A build with a populated Gradle
cache or a local Maven mirror can run offline from the project root.

~~~sh
./gradlew --offline :core:libarchive:assembleRelease :app:checkPreviewAarMetadata
~~~

Compare the release AAR's four JNI objects with the upstream ZIP entries
and the per-ABI hashes in [distribution.json](../../tools/native/distribution.json).
Inspect the merged R8 rules for the upstream keep rule and confirm that the
final APK contains one copy of each required library. On a minified build,
exercise archive listing, reading, seeking, and error handling with local
ZIP, 7z and truncated test files. Repeat on a 16 KiB Android device.

The independent Java check used JDK 21, `-source 11 -target 11 -g`, the SDK
37.0 platform's `core-for-system-modules.jar` as `java.base`, `android.jar`
and AndroidX Annotation. All 14 class files matched the original `classes.jar`
byte for byte. All 247 native methods from `javac -h` matched exported JNI
symbols in each of the four upstream objects. Repeat these comparisons when
changing the release, inputs or compiler.

## Source and notices

The [native source instructions](../../tools/native/README.md) describe how
to restore the upstream native build and submodules from the release archives.
This module supplies the Android build logic for the host application.
Upstream built the native code using NDK 30.0.16248370. Its CMake project
links the NDK's static zlib 1.3.2.1. The [r30 distribution](https://github.com/android/ndk/releases/tag/r30)
contains its copyright and license in `NOTICE`.

| Component | Source revision |
| --- | --- |
| libarchive | `7219b0134d771dc4b51bf86b4d01761b87398b1b` |
| bzip2 | `6a8690fc8d26c815e798c588f796eabe9d684cf0` |
| LZ4 | `ebb370ca83af193212df4dcbadcc5d87bc0de2f0` |
| XZ Utils | `d3e650e63c110e830fd5391e7f8b45df0b91d3da` |
| Zstandard | `f8745da6ff1ad1e7bab384bd1f9d742439278e99` |
| Mbed TLS | `068ff080b369adfac81509f9b57b2afabaf82dc5` |
| Mbed TLS framework | `dde0c4a0e448a0552f18817dcea633bb851fd288` |

Retain the Apache-2.0 [license](LICENSE), original source headers and
[supplementary notices](NOTICE). The application also bundles the
[archive and codec licenses](../../app/src/main/assets/licenses/native/libarchive-android.txt).
Renew the source and artifact hashes, notices, AboutLibraries entry and
native inventory together when upgrading the bindings.
