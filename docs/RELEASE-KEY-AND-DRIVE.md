# Release key and Google Drive backup: setup

DayBook's Google Drive backup uses Google sign-in. Google only lets an app
sign in if it knows the app's **package name** (`app.daybook`) and the
**fingerprint (SHA-1) of the key that signs it**. So:

1. Make your own release key (once, ever).
2. Register the app and that key's SHA-1 in Google Cloud (once).
3. Build the APK yourself with that key.

Nothing secret goes in the repo. `keystore.properties`, `*.jks` and
`*.keystore` are in `kotlin/.gitignore`.

---

## 1. Make the release key

You need `keytool`. It comes with Android Studio:

- Windows: `"C:\Program Files\Android\Android Studio\jbr\bin\keytool.exe"`
- macOS: `"/Applications/Android Studio.app/Contents/jbr/Contents/Home/bin/keytool"`
- Linux: `android-studio/jbr/bin/keytool`, or any JDK's `keytool`

Open a terminal in the repo's `kotlin/` folder and run (one line):

```
keytool -genkeypair -v -keystore daybook-release.jks -alias daybook -keyalg RSA -keysize 4096 -validity 10000
```

It asks for a password (twice), then your name and so on. Any answers are
fine; they are not shown to users. If it asks for a separate key password,
press Enter to use the same one.

Then create `kotlin/keystore.properties` (next to `settings.gradle.kts`):

```
storeFile=daybook-release.jks
storePassword=YOUR_PASSWORD
keyAlias=daybook
keyPassword=YOUR_PASSWORD
```

**Keep the key safe.** Copy `daybook-release.jks` and the password to two
safe places, for example a password manager and a USB stick or your own
Google Drive. If you lose it, you can never update the app on your phone
again: you would have to back up, uninstall and reinstall. Never commit it,
email it or paste it anywhere public.

## 2. Get the key's SHA-1

```
keytool -list -v -keystore daybook-release.jks -alias daybook
```

Copy the line that starts with `SHA1:`, which looks like
`AB:CD:12:…:EF` (20 pairs).

Or run `./gradlew signingReport` in `kotlin/` (`gradlew.bat signingReport`
on Windows) and copy the SHA1 under `Variant: release`.

## 3. Register the app in Google Cloud (free)

1. Go to https://console.cloud.google.com and sign in with your Google
   account. Create a project, for example **DayBook**.
2. **APIs & Services → Library**: search for **Google Drive API** and click
   **Enable**.
3. **Google Auth Platform** (also called "OAuth consent screen"):
   - **Branding**: app name **DayBook** and your email as the support email.
   - **Audience**: choose **External**. Leave it in **Testing**, and under
     **Test users** add the Gmail address(es) that will use the app.
   - **Data access**: add the scope
     `https://www.googleapis.com/auth/drive.appdata` ("See, create and delete
     its own configuration data in your Google Drive"). Email is included by
     default.
4. **Clients → Create client → Android**:
   - Package name: `app.daybook`
   - SHA-1: the one from step 2
   - Save. You don't need to copy a client id: the app doesn't use one,
     because Google matches it by package name and key.

It can take a few minutes before sign-in works.

*Optional:* to try sign-in from Android Studio's Run button (debug builds),
create a second Android client with the same package and the **debug**
SHA-1 that `signingReport` shows under `Variant: debug`.

## 4. Build and install

In `kotlin/`:

```
./gradlew assembleRelease
```

(`gradlew.bat assembleRelease` on Windows.) The APK is
`kotlin/app/build/outputs/apk/release/app-release.apk`. With
`keystore.properties` present, it is signed with your key. Without it, the
build falls back to the debug key, and Google sign-in shows "isn't set up
for this copy of DayBook".

**The first time you switch keys**, Android won't install over the APK I
built, because it was signed with a different key. In the installed app, go
to Back up & restore and tap **Back up now**. Then uninstall it, install
your APK and restore. After that, every APK you build installs over the
last one.

## 5. Use it

Menu → Back up & restore → **Google Drive**:

- **Sign in with Google**: pick your account and allow access. Google says
  the app isn't verified (it's in Testing); tap **Continue**.
- **Back up to Google Drive**: uploads one backup file. DayBook keeps the
  newest 10 and deletes older ones.
- **Restore from Google Drive**: lists the backups by date, with a preview
  and Undo, like restoring from a file.
- **Sign out**: takes back DayBook's access.

Files go to Drive's hidden app folder. You won't see them in the Drive app,
but they show under Drive → Settings → Manage apps → DayBook (where you can
also delete them). They count against your Drive storage, at a few hundred
KB each.

## If more people will use it

In Testing mode, only the test users you add (up to 100) can sign in. To
let anyone sign in, click **Publish app** on the Audience page. Google may
ask you to verify the app (a privacy policy page and a short review) before
the "unverified" warning goes away.
