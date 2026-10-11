<div align="center">
  <img src=".github/assets/nyanime.svg" alt="Nyanime logo" width="96" height="96" />
  <h1>Nyanime</h1>
  <p>An Android library for anime, manga, and novels.</p>
  <p>
    <strong><a href="https://github.com/owouwuiwi/nyanime/releases/latest">Download APK</a></strong>
    · <a href="https://owouwuiwi.github.io/">Website</a>
    · <a href="CHANGELOG.md">What's new</a>
  </p>
</div>

## Get started

1. **Install Nyanime on Android 8.0 or later.** Choose the universal APK if you are unsure which variant fits your device. [Full installer](https://github.com/owouwuiwi/nyanime/releases/latest)
2. **Add your content.** Open local files or add compatible extensions. Nyanime follows a bring-your-own-content model. Use media you are allowed to access. [Getting started](docs/getting-started.md)
3. **Check for updates.** Open **More → About → Check for updates**. Updates delivered as patches can be newer than the full installer on GitHub. [Update guide](docs/update-history.md)

**Moving from an older app?** If Android installs the official app alongside your old copy, keep both installed. Choose **Bring my data** if offered, or restore a compatible backup. Check your library and playback or reading progress before removing the old copy. [Local transfer and backup limits](docs/identity-transfer.md)

## What you can do

- **Home.** Cinema follows the light or dark theme. Swipe sideways through featured titles or open the full-screen preview and swipe vertically. Save a title or resume an episode from its card. [Home guide](docs/nyanime-ui.md)
- **Extension checks.** Optional and off by default. In **Settings → Security and privacy**, add your own VirusTotal key to look up an APK fingerprint on request. Sharing a file requires separate confirmation. Even fingerprint lookups can become public. [How to check extensions](docs/extension-safety.md)
- **Recommendations.** Personalization is off by default. Turn on **Personalize Home** in **More → Interests and recommendations**. Home uses your saved choices and activity from then on. Tap a reason under **For you** to see why a title was suggested. [How recommendations work](docs/interests.md)
- **Settings search.** Find a setting by keyword or download the optional EmbeddingGemma 2 model for on-device semantic search on 64-bit devices. Recommendations work without the download. [Privacy](docs/privacy.md)
- **Library.** Organize anime, manga, and novels, resume where you left off, and follow new episodes and chapters. [Library guide](docs/library-and-details.md)
- **Interface.** Switch between light and dark themes, with glass navigation or the classic layout. [Appearance guide](docs/nyanime-ui.md)
- **Video player.** Choose audio and subtitle tracks, use picture-in-picture, or enable Anime4K in the mpv-based player. [Anime4K guide](docs/anime4k-smart.md)
- **Reader.** Switch between page and webtoon layouts, or open local EPUB and TXT novels. [Manga reader](docs/reader-renewal.md) · [Novel reader](docs/novel-reader.md)
- **Downloads and backups.** Queue episodes and chapters for offline use. Save your library, progress, and selected settings to a backup file. [Downloads](docs/download-components.md) · [Privacy and backups](docs/privacy.md)
- **Rooms and casting.** Join a watch or read room with a code. Each participant opens their own copy of the content. Cast to a compatible receiver on your local network. [Rooms](docs/watch-together.md) · [Casting](docs/casting.md)

## Contribute

Nyanime is built with Kotlin and Jetpack Compose and integrates the Animetail core directly. Start with the code walkthrough in the contributor guide, then use a debug build to try changes locally. [Contributor guide](CONTRIBUTING.md) · [Animetail integration](docs/animetail-integration.md)

```sh
python3 -m scripts.restore_reader_quality_native
./gradlew :app:assembleDebug
```

Use JDK 21 and the Android SDK. On Windows, run `.\gradlew.bat` in place of `./gradlew`. [Build setup](CONTRIBUTING.md#preparare-lambiente)

Extension developers can start with the public guide and examples for video, manga, news, and TV sources. [Extension guide](https://owouwuiwi.github.io/example/guide/)

## Credits and licensing

Nyanime builds on Animetail and the work of AniYomi, Mihon, and Tachiyomi, with fixes carried forward from AnimeNY. [Credits](docs/credits.md)

Original Nyanime contributions are licensed under Apache 2.0. Nyanime distributes the APK as a combined work under GPL-3.0-only, with third-party terms and attributions retained. Read license texts offline under **More → About → Open-source licenses**. [License](LICENSE) · [NOTICE](NOTICE) · [Licensing details](docs/licensing.md)
