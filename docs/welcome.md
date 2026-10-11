# First installation

In Nyanime 0.90.0.0, setup runs before the main navigator handles launch
intents. If you close the app during setup, it reopens at the last saved step.
Updating an installation that already completed setup keeps it complete.
On Android 13 or later, a language already selected in Android's per-app
settings takes precedence when migrating the older in-app language preference.

## The five steps

1. **Welcome** prepares a writable Nyanime folder. If you already chose a folder,
   the app checks it and offers **Try again** or **Choose another folder** when
   access fails. You can also read how extensions work and find them later in
   **More → Store**.
2. **Appearance** lets you follow the system theme or choose light or dark.
   The theme changes as you select it. A separate **Liquid Glass** switch
   controls the visual style. Leave it off for Flat, the initial setting on a
   fresh install. Tap **Continue** to save the style. You can change both
   choices later in **Settings → Appearance**. The Home layout has its own
   setting there.
3. **Permissions** offers individual controls for notifications, installing
   updates and extensions, and battery restrictions. You can continue with
   all three disabled. Nyanime checks notification access again when you return
   from Android settings. Android handles confirmation for installation and
   battery access.
4. **Updates** lets you choose recommended releases or include previews.
   **Continue** saves your channel choice.
5. **Your library** lets you start fresh or restore a local backup. Tap
   **Start Nyanime** to finish. You can also restore a backup later in Settings.
   Local recommendations are off by default. To use them, open
   **More → Interests and recommendations** and turn on **Personalize Home**.
   Home uses saved manual choices and activity from that point forward.

## Storage and restore

A new installation uses the app's external files directory, falling back to
internal files when external storage is unavailable or fails a write test. Neither location requires
a shared-storage permission. Files there survive updates and are removed on
uninstall. You can choose a personal folder in **Settings → Data and storage**.
Manual backups use the separate `Download/Nyanime` location.

Choose **Restore a backup file** to inspect a `.nyabk` or compatible `.tachibk`
file. Nyanime validates the file and lets you choose what to restore before
confirmation. If you leave the restore screen, setup still shows the running
WorkManager job. Another restore and final setup confirmation stay disabled
while that job runs.

Backups exclude downloaded videos and manga pages. They also exclude the local
[interest profile](interests.md) and the optional settings search model and
index. Restoring a backup keeps the personalization setting on this device.
Only activity dated after the latest activation or reset can contribute to
local recommendations.

## Reopening setup and upgrading

Use **Settings → Advanced → Onboarding guide** to review setup. Each review
starts at the beginning and keeps its position in the screen model. Finishing
or pressing **Back** on the first step returns to Settings. Choices you confirm
during a review apply to the app.

On first installation, the current step belongs to that installation and stays
out of portable backups. Setup records completion after saving the theme,
update channel and addon introduction acknowledgements. It then clears the
saved step. If an upgrade finds no confirmed visual style, the app offers a
one-time choice between Flat and Liquid Glass without replaying the five steps.

## Validation checklist

Use the isolated benchmark application for fresh-install checks. Keep the
user's installed app and its data intact.

- Interrupt setup before and after **Continue** on **Appearance**. Check the
  saved style independently of the theme and verify the resume step.
- Check an unavailable storage folder, a denied permission and the return from
  Android settings. Verify that optional permissions can be skipped.
- Try invalid and valid backup files and leave the restore screen while a job
  is running. Verify that setup cannot start a second restore.
- Finish setup, reopen the app and check the upgrade path. Open the guide from
  Settings twice and verify that **Back** on the first step returns to Settings.
- Check narrow screens, large text, light and dark themes, and reduced motion.
