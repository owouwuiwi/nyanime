# Native distribution and corresponding source

From Nyanime 0.42.0.2, the complete MPV/FFmpeg native closure is rebuilt from
[immutable source revisions](player/sources.lock.json). GPL/version3 remain
enabled; nonfree remains disabled. The original Android bridge APIs, JNI,
MediaCodec, libass subtitles, libplacebo/user shaders, FFmpegKit callbacks,
SAF protocol and generic HLS seek patches are retained.

## Release materials

The [release page](https://github.com/owouwuiwi/nyanime/releases) accompanies
signed APKs with the application source ZIP and a native manifest linking the
complete player, supplemental and WebRTC source archives by public URL and hash.
When native bytes are unchanged, later releases reuse those immutable archives
instead of uploading duplicate archives under every app version.
The [distribution manifest](distribution.json) binds
all shipped native bytes to component identities, licenses and material hashes.
No production key or personal data is required to build your own version.

- **Player:** complete dependency source trees, recursive submodules, patches,
  build scripts, compiler configuration and native checks for all four ABIs.
  Common source is delivered once. ABI-specific source overlays are preserved:
  upstream scripts change x86 TLS configuration, and those changes are not
  erased or treated as identical to the ARM sources.
- **Supplemental:** original image decoder and static codec sources (including
  MPL/LGPL components), archive libraries, the original player Java API,
  TorrServer and its full Go vendor closure, QuickJS, secp256k1 and Zstandard.
  The 0.82.0.0 archive preserves those trees and their upstream notices.
- **Camera/inference (0.49):** unmodified CameraX and MediaPipe native Maven bytes,
  original AAR/POMs, published AndroidX sources, CameraX embedded notices and the
  associated complete MediaPipe public release sources. Source-JAR availability
  and internal prebuilt-provenance limits are recorded explicitly in the archive.
- **SQLite (0.84.0.0):** unmodified AndroidX Bundled SQLite JNI libraries from
  Google Maven for all four ABIs. The SQLite archive contains the original
  AAR, POM, metadata and sources, the matching AndroidX public release tree
  with its JNI C++ code and build recipe, the SQLite 3.50.1 amalgamation,
  Apache 2.0 and public-domain notices, and a SHA-256 receipt. The published
  prebuilt libraries' Google build environment and reproducibility remain
  unverified.
- **Room voice:** the separately pinned WebRTC engine and Android binding, with
  original third-party notices, in the archive introduced with 0.47.0.2.
- **Permissive prebuilt artifacts:** published Maven identity and bundled notices
  are recorded explicitly. A release-tag wrapper snapshot does not prove the
  internal compiler/dependency revision of a prebuilt artifact. No invented
  BoringSSL/LiteRT internal revision is presented as recovered provenance.
- **Android runtime/toolchain:** NDK r28c (28.2.13676358), including its original
  runtime notices. Platform libraries and standard toolchain components are
  obtained from the official Android distribution.

The original application contributions remain Apache-2.0. Distribution of the
combined GPL player/application must satisfy the applicable GPL-3.0 conditions;
separately licensed components retain their own notices and copyright.
See [licensing](../../docs/licensing.md) and [NOTICE](../../NOTICE).

## Rebuild the player

Use Linux, Python 3.11+, Git, pkg-config, Meson, Ninja, CMake, make, autoconf,
automake, libtool and NASM, with the official **NDK r28c**. Use a dedicated Linux
filesystem directory, not a mounted Windows build tree. API 21 is the native
minimum; the application minimum remains API 26.

### Using the delivered archive, including offline builds

Verify the archive SHA-256 against the release manifest. Extract into a new
empty build directory for each ABI. The snapshot already contains the complete
modified source; do not apply the preparation patches a second time.

```sh
mkdir /tmp/player-arm64
# Use the verified player source archive from the release.
tar -xzf Nyanime-Native-0.42.0.2-player.tar.gz -C /tmp/player-arm64
python3 tools/native/player/select_archive_sources.py --root /tmp/player-arm64 --abi arm64-v8a
bash /tmp/player-arm64/rebuild-recipe/build-linux.sh /tmp/player-arm64 /opt/android-ndk-r28c arm64-v8a 2
```

Repeat with fresh extracted directories for `armeabi-v7a`, `x86`, `x86_64`.
The per-ABI overlays and saved configurations document all differences. The
64-bit outputs require 16 KiB ELF alignment. Official 32-bit NDK runtimes use
4 KiB alignment; the verifier applies the correct policy to each architecture.
A rebuild can differ in timestamps/embedded paths; matching sources and
configuration does not promise byte-for-byte reproducibility on every host.

For source checkouts created below, run `bundle_sources.py`. For extracted
archives, copy the verified player archive into each build root as
`corresponding-sources.tar.gz` and write its SHA-256 to
`corresponding-sources.sha256`. These files let `package_aars.py` verify the
source package alongside the rebuilt libraries; no Git checkout is required.

### Preparing new source checkouts

```sh
python3 tools/native/player/prepare_sources.py --root /tmp/player-build
bash tools/native/player/build-linux.sh /tmp/player-build /opt/android-ndk-r28c arm64-v8a 2
python3 tools/native/player/bundle_sources.py --root /tmp/player-build
```

The preparer pins every Git commit, recursive gitlink and Lua archive hash.
It fails on unexpected upstream patches or a reused build directory. The
verifier checks architecture, dependency closure, JNI/FFmpeg exports, GPL and
protocol flags, page alignment and RELRO layout. It records the exact configure
files; build success alone is not device playback proof.

`package_aars.py` accepts either the original pinned upstream API templates or
the AARs in `vendor/maven/it/owouwuiwi/native`. It verifies their Java/Kotlin
payload fingerprint and discards **every original native entry**. All native
entries must come from verified fresh builds. The bridge source snapshots are
also in the supplemental archive if you wish to rebuild those APIs.

### Rebuild the HLS update

Nyanime 0.83.0.2 applies the [FFmpeg ordered VOD patch](ffmpeg-hls-ordered-vod.patch)
and the [MPV playback error patch](mpv-ordered-hls-failure.patch) to the pinned
player sources. The native manifest links the base archive and the corresponding
source changes. For an offline rebuild, select the ABI from the base archive,
apply the patches in the two upstream checkout directories, then run the same
build recipe. Apply the FFmpeg patch in `mpv-android/buildscripts/deps/ffmpeg`
and the MPV patch in `mpv-android/buildscripts/deps/mpv`. The release updates
`libavformat.so` and `libmpv.so` for each ABI and retains the remaining binaries
from the base build.

For the audio clock update, apply [the MPV speed clock change](mpv-audio-speed-clock.patch)
after the MPV HLS patch. Rebuild `libmpv.so` for each ABI. The corresponding
source archive includes the changed MPV files and the hash of the ordered HLS
archive used as its baseline.

## Other native components

TorrServer includes `build-all.sh`, Go 1.26.4 build metadata, `go.mod`,
`go.sum` and `server/vendor`.
Use `-mod=vendor` when rebuilding its Android Go libraries. The original Android
JNI wrapper and upstream build scripts are included.

### Rebuild and replace the image decoder

The image decoder links libheif and libde265 statically. The release's native
manifest identifies the supplemental archive containing the complete decoder
source, its original Gradle/CMake recipe and the pinned codec trees listed in
[`image-decoder.sources.json`](image-decoder.sources.json). To rebuild it with
a modified LGPL codec, use the archive and application source ZIP from the same
release. The following uses Linux with JDK 17 for the decoder, Android SDK
Platform 33, NDK `26.2.11394342`, CMake 3.22.1, Git, Patch, Python 3, Meson,
Ninja and NASM on the host.

From the extracted supplemental archive, prepare the two inputs that the
upstream CMake recipe normally patches during its fetch. Make any desired
codec changes under `image-decoder/deps/libheif` or `image-decoder/deps/libde265`.

```sh
cd image-decoder
patch -d deps/lcms2 -p0 < decoder/library/src/main/cpp/lcms/lcms2.12.patch
: > deps/libheif/gdk-pixbuf/CMakeLists.txt
```

In `decoder/library/build.gradle`, add this inside the existing
`defaultConfig.externalNativeBuild.cmake` block. It uses the unpacked source
trees for the native build, including any local codec changes.

```groovy
def codecs = rootProject.projectDir.toPath().resolve("../deps").normalize()
arguments "-DFETCHCONTENT_SOURCE_DIR_LCMS2=${codecs.resolve('lcms2')}",
    "-DFETCHCONTENT_SOURCE_DIR_LIBJPEG-TURBO=${codecs.resolve('libjpeg-turbo')}",
    "-DFETCHCONTENT_SOURCE_DIR_LIBPNG=${codecs.resolve('libpng')}",
    "-DFETCHCONTENT_SOURCE_DIR_LIBWEBP=${codecs.resolve('libwebp')}",
    "-DFETCHCONTENT_SOURCE_DIR_LIBHEIF=${codecs.resolve('libheif')}",
    "-DFETCHCONTENT_SOURCE_DIR_LIBDE265=${codecs.resolve('libde265')}",
    "-DFETCHCONTENT_SOURCE_DIR_DAV1D=${codecs.resolve('dav1d')}",
    "-DFETCHCONTENT_SOURCE_DIR_LIBJXL=${codecs.resolve('libjxl')}"
```

The archived CMake recipe uses relative build directories. With unpacked
dependency sources, resolve the directories against each dependency's build
directory so CMake can find generated headers. Create the dav1d directory
before Meson runs. From `image-decoder`, run the following.

```sh
python3 - <<'PYTHON'
from pathlib import Path
import re

root = Path("decoder/library/src/main/cpp")
for recipe in (*root.rglob('CMakeLists.txt'), *root.rglob('*.cmake')):
    source = recipe.read_bytes()
    patched = re.sub(rb'^([ \t]*BINARY_DIR[ \t]+)([\w-]+)$',
                     rb'\1"${CMAKE_CURRENT_BINARY_DIR}/\2"', source, flags=re.M)
    if source != patched:
        recipe.write_bytes(patched)
recipe = root / 'libheif/dav1d.cmake'
source = recipe.read_bytes()
anchor = b'FetchContent_MakeAvailable(dav1d)\n'
if b'file(MAKE_DIRECTORY "${dav1d_BINARY_DIR}")' not in source:
    assert source.count(anchor) == 1
    recipe.write_bytes(source.replace(anchor, anchor + b'file(MAKE_DIRECTORY "${dav1d_BINARY_DIR}")\n'))
PYTHON
```

Run `sh gradlew :library:assembleRelease` from `decoder`. Copy the resulting
`library/build/outputs/aar/library-release.aar` to `app/libs/image-decoder-local.aar`
inside the extracted Nyanime application source. Replace
`implementation(libs.image.decoder)` in `app/build.gradle.kts` with
`implementation(files("libs/image-decoder-local.aar"))`. Keep the existing
`exclude(module = "image-decoder")` on the image-view dependency so it cannot
reintroduce the prebuilt decoder. Then follow the
[app build instructions](../../CONTRIBUTING.md#compilare) with JDK 21.
`./gradlew :app:assembleDebug` builds a separately installable APK under
`it.owouwuiwi.nyanime.dev` with your local decoder and the development key.

## Publication checks

`verify_native_distribution.py` compares every `.so` in the actual APK with
this release's declared native inventory and verifies the delivered archive
hashes. Schema 4 publication bundles require the same manifest in the public
source snapshot, every corresponding material and all five APK variants.
Missing archives, changed bytes, undeclared libraries and duplicate ownership
block publication. Historical schemas remain readable without pretending old
releases have this additional proof.

## Historical maintenance builds

The [old HLS maintenance recipe](historical-hls.md) documents `1.18-hls1`.
It is no longer a dependency. Its original MPV snapshot had unrecorded moving
branch dependencies; new source archives must not be described as the source
of those old binaries. For historical source records and the supported migration
options, see the [identity transfer guide](../../docs/identity-transfer.md).

## Private build bootstrap

The first-publication job restores the two new source archives from a private,
hash-verified mirror before producing the public bundle. The mirror is not the
recipient's source location: the exact archives are included in the public release
and linked by public URL in distribution.json. Later builds can reuse those public
materials. `scripts.restore_release_materials` checks hashes before exposing a
cached file; failed or partial downloads are not accepted.
