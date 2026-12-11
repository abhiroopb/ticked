# Ticked

A small checklist app for Android, for the lists you run again and again: a trip, a weekend away, a go-bag. Start one when you need it, tick things off, and finish. The list resets for next time and the run goes into a short history. An iPhone and iPad version is in `ios/` for anyone who wants to build it.

<p>
  <img src="docs/screenshots/home.png" width="30%" alt="Home: the emergency button, the sample lists and recent runs">
  <img src="docs/screenshots/run.png" width="30%" alt="A weekend-away run part way through">
  <img src="docs/screenshots/emergency.png" width="30%" alt="The emergency list: big numbered steps on black">
</p>

## Download

- **APK:** [ticked.apk](https://github.com/abhiroopb/ticked/releases/latest/download/ticked.apk) from the [latest release](https://github.com/abhiroopb/ticked/releases/latest). Android 10 or later.
- **Updates with [Obtainium](https://github.com/ImranR98/Obtainium):** tap Add App, paste `https://github.com/abhiroopb/ticked`, and tap Add. Obtainium shows an update when a new release is out.
- **Signing certificate (SHA-256):** `CA:65:C2:61:8D:B0:BF:E3:13:C9:D1:21:9F:DB:D3:96:A2:0C:E8:21:EC:66:CB:C4:8F:2E:89:1B:FB:D9:C8:F3`. Obtainium and `apksigner verify --print-certs` show the same value.

## What it does

- **Runs.** Start a list with an optional name and date. Ticked items sink to the bottom of their group, and you get a small celebration when everything is done. Finishing files the run under "Done lately" and resets the list.
- **Emergency list.** Mark one list as the emergency list. It gets a big button on the home screen and a launcher shortcut (long-press the icon). Its run screen uses big numbered steps on black, and the steps never move.
- **Editing.** Add groups and items, attach a note or link to an item, drag to reorder, and pick an icon and colour for each list. Deletes can be undone.
- **Offline.** No account and no ads. Everything stays on the phone in one file, and the app works with no connection.
- **Backup.** Back up to a JSON file and restore it from the menu on the home screen. In the release APK you can also turn on **Dropbox backup**, which saves a copy to your own Dropbox a couple of minutes after each change. Phone-to-phone transfer by cable is allowed, and Android cloud backup is off.

The app starts empty. Tap **Try the sample lists** to load three made-up lists (a go-bag, a weekend away and a beach day), restore a backup, or write your own.

## Privacy

Nothing you write leaves the phone unless you save a backup file yourself or turn on Dropbox backup. The app uses the network only for Dropbox backup, and only after you connect it. Dropbox backup goes to your own Dropbox, in `Apps/Ticked Backup`, and the app can see only that folder. The sign-in stays encrypted on the phone and is never part of a backup. Turning it off forgets the sign-in. Builds made from this source have no Dropbox option unless you supply your own Dropbox app key as `TICKED_DROPBOX_APP_KEY`. Android cloud backup is turned off for the app.

## Build

Needs JDK 17 and the Android SDK (platform 36).

```
./gradlew testDebugUnitTest assembleDebug
```

Release builds are signed when `TICKED_KEYSTORE`, `TICKED_KEYSTORE_PASSWORD` and `TICKED_KEY_ALIAS` are set, and fall back to the debug key otherwise. Add `-PidSuffix=.sample` to a debug build to install a second copy beside the real one.

Built with Kotlin, Jetpack Compose and Material 3 Expressive.

## iPhone and iPad

The `ios/` folder holds a SwiftUI version of Ticked for iPhone and iPad. It is source only: there is no App Store or TestFlight build, so build it yourself with Xcode. It does everything the Android app does, Dropbox backup included, and it uses the same backup file, so a backup moves between the two. Dropbox backup on iOS signs in with a code you copy from Dropbox, keeps the sign-in in the Keychain on that device only, and uploads a couple of minutes after a change or as soon as Ticked leaves the screen. iOS gives apps little time in the background, so a change made just before you close Ticked may wait until it next opens. The emergency list's shortcut is a Home Screen quick action (long-press the icon).

<p>
  <img src="docs/screenshots/ios/iphone-home.png" width="23%" alt="iPhone: home with the sample lists">
  <img src="docs/screenshots/ios/iphone-run.png" width="23%" alt="iPhone: a weekend-away run part way through">
  <img src="docs/screenshots/ios/iphone-emergency.png" width="23%" alt="iPhone: the emergency list on black">
  <img src="docs/screenshots/ios/iphone-edit.png" width="23%" alt="iPhone: editing a list">
</p>
<p>
  <img src="docs/screenshots/ios/iphone-dropbox.png" width="23%" alt="iPhone: connecting Dropbox backup">
</p>
<p>
  <img src="docs/screenshots/ios/ipad-run.png" width="60%" alt="iPad: the lists on the left and a run on the right">
</p>

The screenshots come from made-up sample lists.

### Build it yourself

1. On a Mac, install Xcode 26 (from the Mac App Store). The app runs on iOS 17 or later.
2. Open `ios/Ticked.xcodeproj`, pick an iPhone or iPad simulator, and press Run. The simulator needs no Apple account.
3. To try the screens with sample lists, add `-sampleData` under Product > Scheme > Edit Scheme > Run > Arguments. Sample data is never saved.
4. For Dropbox backup, make your own app in the [Dropbox App Console](https://www.dropbox.com/developers/apps) with App folder access and the `files.metadata.read` and `files.content.write` permissions, then set `TICKED_DROPBOX_APP_KEY` to its app key in the Ticked target's Build Settings (or in `ios/project.yml`, then run `xcodegen generate`). Builds without a key have no Dropbox option.

To run it on your own iPhone or iPad, sign in with any Apple ID under Xcode > Settings > Accounts, then pick your team under the Ticked target's Signing & Capabilities and change the bundle identifier to one of your own. With a free Apple ID the app stops opening after 7 days until you build it again.

The project is generated from `ios/project.yml` by [XcodeGen](https://github.com/yonaskolb/XcodeGen). Edit that file and run `xcodegen generate` in `ios/`, rather than changing the project in Xcode. The lists, runs, backup format and every change to them live in the `ios/TickedKit` Swift package, which also builds and tests on Linux (`swift test` in `ios/TickedKit`). GitHub Actions builds the app and runs its tests on an iPhone and an iPad simulator on every change to `ios/`.

## Licence

MIT. The Bricolage Grotesque font is under the SIL Open Font License (see `FONT-LICENSE.txt`).
