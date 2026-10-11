# Offline dependency attribution

AboutLibraries 11.6.3 reads `libraries/` and `licenses/` when collecting the
application dependency graph. These files supplement the actual Maven metadata;
they do not change a component's license or the dependency selected by Gradle.

## Runtime versions and offline builds

The collector sees both compile and runtime classpaths. For each Android
variant, `app/build.gradle.kts` selects the version from the resolved runtime
graph before AboutLibraries reads the POM. This keeps the collector's artifact
and platform IDs without adding metadata-only Kotlin modules. The catalog also
includes bundled components such as PhotoView 2.3.0 in Readium and the
repackaged libarchive Android bridge 1.1.7. Check those definitions when
updating the corresponding bundled code.

After changing dependencies, run the matching task online once to populate
Gradle's Maven POM cache. Cached AARs and JARs alone may be insufficient.
For example, to prepare and then verify the debug variant, run

```sh
./gradlew :app:prepareLibraryDefinitionsDebug --rerun-tasks
./gradlew :app:prepareLibraryDefinitionsDebug --rerun-tasks --offline
```

For publication use `:app:prepareLibraryDefinitionsPreview` with the same
options. The task fails if a selected module is absent or has a different
version in the generated catalog. Investigate resolution and overrides if
the online run still fails. CI also checks the preview runtime report and
compares the generated catalog with the resource in every APK.

## License texts and aliases

Some POMs describe a license by name/URL instead of its SPDX identifier. The
collector then assigns a hash as its license ID. An SPDX-only definition does
not automatically supply the text for that different ID. The checked aliases below retain those exact IDs and supply full
texts from the component's already-bundled original licenses:

| Definition | Canonical text and provenance |
| --- | --- |
| `native-gpl.json` | `app/src/main/assets/licenses/GPL-3.0.txt`; applies to the GPL native build declared by the two player artifacts. Original Android bridge MIT/LGPL notices remain separate. |
| `webrtc-bsd.json` | `core/room-voice/src/main/assets/licenses/WebRTC-LICENSE.txt`; pinned WebRTC revision `30d5e63ae91da483e06577b5c35ee91cc5e5c3db`. The Android binding's MIT license, patents and third-party notices are also retained. |
| `readium-bsd.json` | `core/novel-reader/src/main/assets/novel/licenses/Readium-BSD-3-Clause.txt`; pinned Readium Kotlin Toolkit 3.4.0 for navigator, shared and streamer. |

When updating a dependency, inspect the selected version and its original
license, then collect the inventory again. Do not guess a license from a similar
name, replace unknown licenses with Apache/MIT, delete inherited notices, or
edit generated `aboutlibraries.json` as the permanent fix. An obsolete alias
should be removed only after no selected artifact references it.

The UI and packaging verifier share the two bundled registries documented in
[licensing](../../docs/licensing.md#inventario-e-testi-consultabili-offline).
Add copied code, models, fonts, shaders and scripts to the applicable registry
with their original notices, including components not represented by Maven.
The registry supplies offline attribution; source/configuration obligations are
documented separately in the native manifests and release source archives.

Gradle declares the project build files, version catalogs and this configuration
as collector inputs, so restoration of a branch or notice changes invalidate
stale collected metadata. CI checks the resulting inventory and texts in every
actual APK before publication. No token or runtime download is required to
display the bundled license texts.

## Selective feature migration

Studio uses RE2/J; its full original BSD-3-Clause (Go) text is bundled separately.
The optional viewing-attention dependencies retain their published Apache-2.0
and annotation notices.
No metadata override or runtime from the optional video/music engines is included.
