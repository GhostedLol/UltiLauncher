# UltiLauncher

## Updating the app on the phone

The user runs the **preview** build (`io.github.ghostedlol.ultilauncher.preview`). When asked to
update the app on the phone, install that variant over the existing install (no uninstall, so data
is kept) and never the debug build:

```
./gradlew.bat :app:installPreview
```

The phone is a Pixel 8 Pro on Android 17 (targetSdk 37), reachable over `adb`.

The installed app has versionCode 10001, while a plain local build is 1 and is rejected as a
downgrade. Set the run number first (PowerShell), rather than uninstalling:

```
$env:GITHUB_RUN_NUMBER=10001; ./gradlew.bat :app:installPreview
```
