# Android localization

The launcher’s **App language** setting switches the Android UI between English,
Deutsch and Español. It initially follows the device language when supported,
otherwise it uses English. The explicit selection is saved, and switching it
recreates only the launcher. Android’s own screens (e.g. system permissions) may
still follow the system language.

**Game language** is separate and lists languages found in the user's original
`nfsu1/LANGUAGES` directory. No EA language binaries are bundled or translated
by Android resources. In-game text and audio depend on the original data.

## Add or update a label

1. Add the same stable semantic key to `android/app/src/main/res/values/strings.xml`
   (English fallback), `values-de/strings.xml`, and `values-es/strings.xml`.
2. Reference it as `R.string.key` or resolve it with the current UI context’s
   `getString(R.string.key, ...)`. Use positional placeholders (e.g. `%1$s`,
   `%2$d`) instead of concatenation so translators can reorder arguments.
3. Keep file paths, saved keys, JNI identifiers and telemetry formats unchanged.
   Do not cache translated text in static fields.
4. From the repository root, run `python3 tests/test_android_strings.py`.
   For the locale fallback test, use a JDK and Android SDK Platform 35:

   ```sh
   java_dir=android/app/src/main/java/com/nfsu1/androidevolved
   platform="$ANDROID_HOME/platforms/android-35/android.jar"
   javac -cp "$platform" -d build/i18n-test "$java_dir/AppLanguage.java" tests/AppLanguageTest.java
   java -cp "build/i18n-test:$platform" com.nfsu1.androidevolved.AppLanguageTest
   ```

5. On Android, switch German → English → Spanish → German, check the launcher,
   nested settings dialogs and restart persistence, and confirm the game-language
   selection remains unchanged. Test game launch separately using original data.

For upstream updates, rebase or cherry-pick the localization commit. New UI
strings should be added to all three catalogs. Building the full native APK
from source still requires the project’s local generated game and sound-bank
sources; localization does not change that requirement.
