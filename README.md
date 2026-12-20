# Trackit

[Bahasa Indonesia](README.id.md)

An Android app that writes down your spending for you. It reads the notifications your bank and e-wallet apps already send, and logs the amount, the shop or person, and whether the money came in or went out.

Made for Indonesian apps and rupiah. Free and open source. **No internet permission, no sign-up, no ads.** Your data stays on your phone and, if you use Android's backup, encrypted in your own Google account.

![Trackit: the month at a glance, spending by platform and by shop, light and dark](docs/screenshots.png)

## What it does

- Logs payments, transfers, refunds, fees and cash withdrawals by itself.
- Shows each month's spending per day, per platform and per shop or person.
- Leaves wallet top-ups out of your spending, because that is your own money moving.
- Links the same payment announced by two apps (GoPay and Gojek, for example) so it counts once.
- Never guesses: unclear notifications wait in **Review** for you.
- Brings your history back on a new phone, through Android's own backup.
- In English and Indonesian, light and dark.

**Supported apps:** ShopeePay, Shopee, GoPay, Gojek, DANA, OVO, LinkAja, BCA mobile, myBCA, blu, BRImo, Livin' by Mandiri, BNI Mobile Banking, wondr by BNI, BSI Mobile, BYOND by BSI, Bank Jago, Krom Bank, SeaBank, Jenius and Allo Bank.

> Trackit is young. Banks change their notification texts without warning, and several formats have not been checked against real ones yet. Compare the first few days with your bank app, and [report what it gets wrong](#help-improve-it).

## Install

You need Android 8 or newer. Download the APK from [Releases](../../releases/latest) only, then open it on your phone.

### If Play Protect blocks it

In some countries, including Indonesia, Google Play Protect stops *every* app that can read notifications when it is installed from a browser, chat app or file manager. The message is "App blocked to protect your device". Scammers use that permission to steal one-time codes, so the rule makes sense, and it applies to Trackit because reading notifications is how it works.

You can install it from a computer instead:

1. On the phone, open **Settings > About phone**, tap **Build number** 7 times, then turn on **USB debugging** in **Developer options**.
2. On the computer, download Google's [platform-tools](https://developer.android.com/tools/releases/platform-tools) and unzip them.
3. Connect the phone with a USB cable and allow the connection on the phone.
4. Open a terminal in the platform-tools folder and run the command below, with the real path of the APK.

   ```
   adb install -r Trackit-0.4.2.apk
   ```

5. Turn USB debugging off again. Some bank apps refuse to open while it is on.

Please leave Play Protect on. And be careful with anyone who sends you an APK and asks you to turn it off, this one included.

### Set it up

1. Open Trackit and tap **Open notification access**, then turn it on for Trackit.
2. If Android says "Restricted setting": open **App info** for Trackit, tap the three-dot menu, choose **Allow restricted settings**, and try again.
3. Turn off battery optimisation for Trackit, or some phones will stop it in the background.
4. **Turn on notifications for every bank and e-wallet app you pay with.** Check both **Settings > Apps > (the app) > Notifications** on your phone and the notification settings inside the app itself. Trackit only sees what those apps send: if an app shows no notification for a payment, Trackit cannot record it.

**Android 15 or newer** hides messages that look like security codes, and sometimes that includes real transactions. They appear in Review without their text. To let Trackit read them, run this once from a computer, then turn notification access off and on again:

```
adb shell cmd appops set id.trackit RECEIVE_SENSITIVE_NOTIFICATIONS allow
```

### Update

Download the new APK and install it **over** the version you have, the same way you installed it the first time. Your transactions and settings stay. Do not uninstall the old version first, because that deletes them. **Settings > Version** in the app opens the download page.

### Backup and new phones

Android backs Trackit up to your own Google account about once a day, while the phone is idle, charging and on Wi-Fi. You need:

- Android 9 or newer, with a screen lock. Without one the backup cannot be encrypted, so Trackit leaves itself out.
- Android's backup switched on: **Settings > Google > Backup**, or search your settings for "backup".

**On a new phone,** sign in with the same Google account during setup and choose the backup of your old phone. Then install Trackit and your history is there. After reinstalling on the same phone it comes back by itself.

Only the latest backup is kept, so it misses whatever happened after it. You have to turn notification access on again. To stop these backups, turn off Android's backup; that stops it for your other apps too.

## Privacy

Android's notification access covers every app on the phone, so you should know exactly what Trackit does with it:

- It looks only at the apps listed above, and you can switch each one off. Everything else is ignored and never stored.
- Security codes, promotions, bills and failed payments are not stored.
- Account and phone numbers keep only their last 4 digits before anything is saved.
- The app has no internet permission, so it has no way to send anything. [The manifest](app/src/main/AndroidManifest.xml) is short enough to check yourself.
- Android's backup copies your transactions, the notification texts stored with them and your settings to your own Google account, or straight to a new phone. The online backup happens only when Android can encrypt it with your screen lock, and nobody else, including the maker of Trackit, can read it. [These rules](app/src/main/res/xml/data_extraction_rules.xml) say what is copied.
- Uninstalling the app deletes the data on the phone.

## Check your download

Every official release is signed with the same key. Its SHA-256 certificate fingerprint is:

```
fff30cf8e5927bb8072ef0ff2ed0358dd3f884b0284fc708e27441c238de594b
```

Check it with `apksigner verify --print-certs Trackit-0.4.2.apk` from the Android build tools.

## Help improve it

Real notification texts are the most useful thing you can give. [Open an issue](../../issues/new) with the app's name and the text. **Change the names, account numbers, phone numbers and reference numbers first**, because issues are public.

To add a format yourself:

1. Add the text, with made-up details, to `core/src/test/kotlin/id/trackit/core/PriorityAppsTest.kt` with the expected result.
2. Run `./gradlew :core:test` and adjust the rules in `core/src/main/kotlin/id/trackit/core/parse/`.
3. For a new app, add its package name to `SourceApps.kt`.

## Build

You need JDK 21 and the Android SDK (platform 37.2).

```
./gradlew :app:assembleRelease                  # app/build/outputs/apk/release/app-release.apk
./gradlew :core:test :app:testDebugUnitTest
```

Your own build is signed with your debug key, so it cannot be installed over an official release. To sign with another key, point `TRACKIT_SIGNING` to a properties file with `storeFile`, `storePassword` and `keyAlias`.

Three scripts work with an emulator and the debug build, and all of them replace the app's data. They need Node 24.

```
node tools/e2e.mjs [adb]     # posts fake notifications and checks what was saved
node tools/seed.mjs [adb]    # fills a month with sample data
node tools/backup.mjs [adb]  # backs that up, reinstalls the app and checks that it all came back
```

### Publish an update

1. In `app/build.gradle.kts`, raise `versionCode` by 1 and set the new `versionName`.
2. Add a `## <versionName>` section to `CHANGELOG.md`: it becomes the release notes.
3. Commit, then run `node tools/release.mjs`. It checks, tests and builds, and leaves the APK in `build/release`.
4. Try that APK on a phone, over the previous version.
5. Run `node tools/release.mjs --publish` to push and create the GitHub release.

People keep their history only if these four things hold. The script stops when one of them does not:

- **The signing key never changes.** Android refuses an update signed with another key. If the key or its password is lost, nobody can update any more, so keep a copy of both somewhere outside this computer and never in this repository.
- **`applicationId` stays `id.trackit`.** Another ID is another app, with no data.
- **`versionCode` always goes up.**
- **Database changes come with a migration.** After changing an `@Entity`, raise `DATABASE_VERSION`, add a `Migration` to `Migrations.kt`, and commit the new file in `app/schemas`. `MigrationTest` fills a database of every released version, updates it and checks that nothing is lost. After a release, add its schema to the list in that test.

Backups follow the same rules: Android restores a backup only into an app with the same signing key and the same or a higher `versionCode`. A new file with user data has to be added to the three backup rule files in `app/src/main/res`.

### How it works

`TransactionListenerService` receives the notifications. `IndonesianNotificationParser` in `:core` (plain Kotlin, no Android) reads the amount, direction, shop or person, and type. Clear results go to a Room database, unclear ones to Review. The interface is Jetpack Compose: ink on paper, where each transaction takes the colour of the largest rupiah note that fits its amount.

## License

[MIT](LICENSE). The bundled font, Plus Jakarta Sans, is under the [SIL Open Font License](app/src/main/assets/plus_jakarta_sans_license.txt). Trackit is not affiliated with any of the banks or e-wallets named here.
