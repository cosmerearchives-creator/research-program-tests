# Open Home

Open Home is an Android 8+ launcher with a clock and optional app shortcuts on
Home. Tap **All apps** for a searchable, alphabetical grid. Touch and hold an
app in the grid to pin it to the Home dock. Touch and hold a dock shortcut to
remove it.

Use **Hide** under an app to remove it from the drawer and its search results.
Hidden apps can be restored with **Show** in **Hidden apps**. Hiding a pinned
app also removes its shortcut from Home.

## Install updates

Tap **App updates** on Home to open the latest GitHub release. Download
`OpenHome.apk` and open it in Android's package installer. Android may ask you
to allow installs from your browser or file manager. Install over the existing
app to keep your dock and hidden apps.

For each release, increase `versionCode` and `versionName` in `app/build.gradle`.
Build with `gradle --no-daemon assembleRelease lintDebug`, then sign the
unsigned release APK with the same private key as the preceding release.
Verify the signature and upload the signed APK as `OpenHome.apk` on GitHub
Releases. CI debug builds may use a different signing key.

## Build

Use JDK 17, Android SDK 35 and Gradle 8.9.

```sh
gradle --no-daemon assembleDebug lintDebug
```

The debug APK is in `app/build/outputs/apk/debug/app-debug.apk`.

## Try it on Android

Install the APK on an Android device or emulator. Open **Open Home** and tap
**Set as Home**, then select **Open Home** in the system prompt or in
**Settings → Apps → Default apps → Home app**.

1. Press Home and verify that the clock and **All apps** button appear.
2. Open the drawer. Search for an installed app, launch it, and press Home
   again to verify that the launcher returns to the clock.
3. Pin an app and check that it opens from the dock. Hide it in the drawer
   and verify that it disappears from the grid, search results, and dock.
4. Restart the launcher and verify that the app is still hidden. Open
   **Hidden apps**, tap **Show**, and confirm that the app returns to the grid.
5. Install or uninstall an app and check that the drawer updates.
