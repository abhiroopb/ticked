# Ticked

**A checklist app for the lists you use more than once.**

<p>
  <img src="docs/screenshots/home.png" width="30%" alt="Home: the emergency button, the sample lists and recent runs">
  <img src="docs/screenshots/run.png" width="30%" alt="A weekend-away run part way through">
  <img src="docs/screenshots/emergency.png" width="30%" alt="The emergency list: big numbered steps on black">
</p>

Some lists come back. The packing list for a trip. The weekend-away list. The "power's out, now what" list. Every to-do app I tried throws them away once everything's ticked, so next time you either rebuild the list or untick every line by hand.

So I built Ticked. It keeps the list and runs it. Start a run, tick things off, hit finish. The list resets for next time and the run goes into a short history.

## What you get

- **Reusable runs.** Start a list with an optional name and date. Finished items sink to the bottom of their group, so the next one is always under your thumb. Or turn on **Hide completed** in a list's menu to take them off the screen, with a count and a Show button to bring them back. Ticked remembers that choice for each list. The bar with the menu stays at the top while you scroll, with the list's name, count and progress, so the menu is always one tap away. Finish, and it's clean for next time.
- **One red button.** Mark one list as your emergency plan. It gets a big button on the home screen and a shortcut on the app icon, and it opens as large numbered steps on black that never move around.
- **Lists you can shape.** Groups, notes and links on items, drag to reorder, an icon and color per list, and undo when you delete something by mistake.
- **Works offline.** Everything lives on your phone in one file, with no account to make.
- **Backups you control.** Save a backup file and restore it from the menu. The release APK can also keep a copy in your own Dropbox, saved a couple of minutes after each change.

## Who it's for

Anyone who packs the same bag twice a year and forgets the charger both times. If you want shared lists, reminders or a team to-do app, this isn't it. Ticked does one job.

## Try it

Get [ticked.apk](https://github.com/abhiroopb/ticked/releases/latest/download/ticked.apk) from the [latest release](https://github.com/abhiroopb/ticked/releases/latest) and open it on your phone (Android 10 or later). The app starts empty: tap **Try the sample lists** to load a go-bag, a weekend away and a beach day, all made up.

To get updates on their own, add `https://github.com/abhiroopb/ticked` to [Obtainium](https://github.com/ImranR98/Obtainium).

## Privacy

Nothing you write leaves the phone unless you save a backup file yourself or turn on Dropbox backup. The app uses the network only for that backup, and only after you connect it.

- **Dropbox backup** goes to `Apps/Ticked Backup` in your own Dropbox, and the app can see only that folder. The sign-in stays encrypted on the phone, is never part of a backup, and is forgotten when you turn backup off.
- **Android cloud backup** is off. Phone-to-phone transfer by cable is allowed.

## Under the hood

Kotlin, Jetpack Compose and Material 3 Expressive.

### Signing certificate

The release APK's SHA-256 fingerprint. Obtainium and `apksigner verify --print-certs` show the same value:

```
CA:65:C2:61:8D:B0:BF:E3:13:C9:D1:21:9F:DB:D3:96:A2:0C:E8:21:EC:66:CB:C4:8F:2E:89:1B:FB:D9:C8:F3
```

### Build it

You need JDK 17 and the Android SDK (platform 36).

```
./gradlew testDebugUnitTest assembleDebug
```

Release builds are signed when `TICKED_KEYSTORE`, `TICKED_KEYSTORE_PASSWORD` and `TICKED_KEY_ALIAS` are set, and fall back to the debug key otherwise. Add `-PidSuffix=.sample` to a debug build to install a second copy beside the real one. Builds from this source have no Dropbox option unless you supply your own Dropbox app key as `TICKED_DROPBOX_APP_KEY`.

### iPhone and iPad

The `ios/` folder holds a SwiftUI version that does everything the Android app does except Hide completed (for now), Dropbox backup included, with the same backup file, so a backup moves between the two. It's source only: there's no App Store or TestFlight build, so build it with Xcode.

<p>
  <img src="docs/screenshots/ios/iphone-home.png" width="23%" alt="iPhone: home with the sample lists">
  <img src="docs/screenshots/ios/iphone-run.png" width="23%" alt="iPhone: a weekend-away run part way through">
  <img src="docs/screenshots/ios/iphone-emergency.png" width="23%" alt="iPhone: the emergency list on black">
  <img src="docs/screenshots/ios/iphone-edit.png" width="23%" alt="iPhone: editing a list">
</p>
<p>
  <img src="docs/screenshots/ios/ipad-run.png" width="60%" alt="iPad: the lists on the left and a run on the right">
  <img src="docs/screenshots/ios/iphone-dropbox.png" width="23%" alt="iPhone: connecting Dropbox backup">
</p>

A few differences from Android:

- **Dropbox sign-in** uses a code you copy from Dropbox, and the sign-in stays in this device's Keychain.
- **Uploads** happen a couple of minutes after a change or when Ticked leaves the screen. iOS gives apps little background time, so a change made right before you close Ticked may wait until it next opens.
- **The emergency shortcut** is a Home Screen quick action (long-press the icon).

To build it:

1. On a Mac, install Xcode 26. The app runs on iOS 17 or later.
2. Open `ios/Ticked.xcodeproj`, pick an iPhone or iPad simulator, and press Run. The simulator needs no Apple account.
3. To see the screens with sample lists, add `-sampleData` under Product > Scheme > Edit Scheme > Run > Arguments. Sample data is never saved.
4. For Dropbox backup, make your own app in the [Dropbox App Console](https://www.dropbox.com/developers/apps) with App folder access and the `files.metadata.read` and `files.content.write` permissions, then set `TICKED_DROPBOX_APP_KEY` in the Ticked target's Build Settings (or in `ios/project.yml`, then run `xcodegen generate`).

To run it on your own iPhone or iPad, sign in with any Apple ID under Xcode > Settings > Accounts, pick your team under the Ticked target's Signing & Capabilities, and change the bundle identifier to your own. With a free Apple ID the app stops opening after 7 days until you build it again.

The project is generated from `ios/project.yml` by [XcodeGen](https://github.com/yonaskolb/XcodeGen), so edit that file and run `xcodegen generate` in `ios/` rather than changing the project in Xcode. The lists, runs and backup format live in the `ios/TickedKit` Swift package, which also builds and tests on Linux (`swift test`). GitHub Actions builds the app and runs its tests on an iPhone and an iPad simulator on every change to `ios/`.

All screenshots come from made-up sample lists.

## License

MIT. The Bricolage Grotesque font is under the SIL Open Font License (see `FONT-LICENSE.txt`).
