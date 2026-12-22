# TV Launcher

A clean, ad-free home screen for Google TV and Android TV, built with Jetpack Compose for TV.

- **Jump back in:** a looping carousel of what you're partway through, across the apps that publish to Android TV's shared Watch Next list. Films watched to the credits are left out.
- **Live TV:** a card that opens TVNZ 1 live, and moves to the front of the carousel at live TV times.
- **A section per app:** opens the app, or one of the videos it suggests. Apps that don't share suggestions show what you're partway through instead.

It runs as a normal app for now, and doesn't register as a home screen.

## Build and install

You need the Android SDK (platform 37) and JDK 21. Turn on Wireless debugging on the TV and pair with it, then:

```bash
./gradlew assembleRelease testDebugUnitTest
adb install -r app/build/outputs/apk/release/app-release.apk
```

Use the release build on a real device. The debug build is very slow on a Chromecast. The release build is signed with your local debug key, so it is only suitable for sideloading.

On first run, choose "Show what I've been watching" and allow access to TV listings.

## Make it yours

- Apps, their order, and live TV times: `Apps.kt`
- The live channel: `LiveTv.kt`
- Which suggestion rows each app shows: `Suggestions.kt`

Machine settings and keys belong in `local.properties`, which git ignores. Never commit them.

Not affiliated with any of the services it opens.
