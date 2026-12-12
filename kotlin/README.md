# DayBook (Kotlin)

The native Android version of DayBook. Plan and decisions:
[`../docs/PLAN-kotlin.md`](../docs/PLAN-kotlin.md).

## Build and run

Needs JDK 17+ and the Android SDK (Android Studio has both).

- **Android Studio:** File → Open → pick this `kotlin` folder → wait for Gradle
  sync → Run ▶ with the phone connected.
- **Command line** (from this folder):

  ```bash
  ./gradlew installDebug        # build and install on the connected phone
  ./gradlew assembleRelease     # app/build/outputs/apk/release/app-release.apk
  ./gradlew testDebugUnitTest   # all tests
  ```

The app installs as **DayBook K** (`app.daybook.kt`), next to the React Native
DayBook; it doesn't touch that app's data.

Crash log from the phone:

```bash
adb logcat -v brief | grep -iE "AndroidRuntime|daybook"
```
