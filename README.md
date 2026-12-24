# TV Launcher

A clean, ad-free home screen for Google TV and Android TV, built with Jetpack Compose for TV.

It asks for your country and streaming services the first time it opens. It's made in New Zealand and tested on one Chromecast with Google TV, so expect rough edges elsewhere, and please report them.

- **Jump back in:** a looping carousel of what you're partway through, across the apps that publish to Android TV's shared Watch Next list. Films watched to the credits are left out.
- **Search:** press up from the top carousel, then OK, to find a movie or TV show across all your services at once, and see which ones have it.
- **Settings:** press up again from search for shortcuts to the screensaver and the TV's own settings. Edit buttons chooses which ones show.
- **Quick buttons:** hold the middle button (OK) on any movie or show, in search too, to pin it beside its app or at the top. A pinned show opens at the episode you're up to, if its app shares that. Hold it on a button to move or remove it.
- **App shortcuts:** hold the middle button on an app to add its live channels or other places in it. Some come in several languages or countries. So far there are only shortcuts for TVNZ+, and [adding some for another app](CONTRIBUTING.md) takes one small file and no code.
- **Live TV:** TVNZ 1 is there to start with if TVNZ+ is installed, and leads the top carousel around the 6pm news and on Sunday evenings.
- **Edit home:** in the settings row, choose which apps and suggestions the home screen has, add any other TV app, and put them all in your order.
- **Services:** in the settings row, change your country and which streaming services to suggest from and search. Around 30 are supported, mostly in New Zealand, Australia, the UK and the US.
- **A section per app:** the app first, then its videos. In among the videos, up and down goes through its rows (what you're partway through, then suggestions) before moving on to the next app. Apps that don't share suggestions get a row of popular TV shows and a row of popular movies on that service.
- **Suggested movies and TV shows:** a daily mix of well-rated titles included with your services, with a genre picker. Never rentals or purchases.

Back returns to the top from anywhere, and it always starts there after the TV has been off.

## Use it as the home screen

It runs as a normal app until you choose otherwise. To make the Home button open it, go to the TV's Settings > System > Accessibility and turn on "Home button opens TV Launcher". It also opens when the TV restarts. Holding Home still opens the TV's own panel, and "Google home" in the settings row opens the usual home screen.

To go back, turn it off in the same place, or uninstall the app. The TV's own launcher is never changed.

This uses an accessibility service because Google TV always prefers its own launcher as the home app. The service asks only for button presses, acts only on Home, and can't read the screen.

## Build and install

You need JDK 21 and the Android SDK (platform 37). The easiest way to get both is [Android Studio](https://developer.android.com/studio), and opening the project in it once sets up the rest. From the command line, point `ANDROID_HOME` at your SDK.

For suggestions and search, add a TMDB token before you build: see [below](#search-and-suggestions).

On the TV, turn on developer options (Settings > System > About, then press OK on the build number seven times). Then in Settings > System > Developer options, turn on Wireless debugging and choose "Pair device with pairing code". The pairing screen and the main Wireless debugging screen show different ports.

```bash
adb pair TV_ADDRESS:PAIRING_PORT
adb connect TV_ADDRESS:PORT
./gradlew assembleRelease testDebugUnitTest
adb install -r app/build/outputs/apk/release/app-release.apk
```

Use the release build on a real device. The debug build is very slow on a Chromecast. The release build is signed with your local debug key, so it is only suitable for sideloading.

On first run, choose "Show what I've been watching" and allow access to TV listings.

### Search and suggestions

These need a free [TMDB](https://www.themoviedb.org/settings/api) API Read Access Token. Add it to `local.properties`:

```properties
tmdb.token=YOUR_TOKEN
```

Without one, everything else still works. The token is built into the APK, so don't share an APK you built with yours.

## Make it yours

- The apps a new install starts with: `Apps.kt`
- App shortcuts, and when live TV goes first: the files in `app/src/main/assets/shortcuts`. See [CONTRIBUTING.md](CONTRIBUTING.md)
- Which suggestion rows each app shows: `Suggestions.kt`
- Streaming services: `SERVICES` in `Services.kt`. Each needs its TMDB provider id and its Android TV app id
- Rating cut-offs: `Popular.kt`

Machine settings and keys belong in `local.properties`, which git ignores. Never commit them.

Suggestions come from TMDB, with availability from JustWatch. This product uses the TMDB API but is not endorsed or certified by TMDB. Links to titles come from TMDB's where-to-watch pages. They've only been used on a TV with Netflix, Disney+, HBO Max and TVNZ+, so other services may just open their app.

Not affiliated with any of the services it opens.

## Licence

[MIT](LICENSE)
