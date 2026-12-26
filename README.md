# DropTV

Send files and install APKs or APKM bundles on your Android TV directly from your Android phone. DropTV runs ADB over your local network. You don’t need a computer, root access, or a companion app on the TV.

**[Download DropTV from GitHub Releases](https://github.com/tanishdt/DropTV/releases/latest)** · Install the signed `DropTV-v1.0.0.apk` on a phone running Android 8.0 or later.

<p>
  <img src="docs/home.png" width="240" alt="DropTV Home with TV connection settings, Send files and Install apps">
  <img src="docs/logs.png" width="240" alt="DropTV Logs with controls to copy and export ADB activity">
</p>

## Connect your TV

DropTV requires **classic ADB over TCP**, usually on port **5555**. TVs that only offer wireless debugging with a pairing code and TLS are unsupported. Classic ADB traffic is unencrypted, so use a trusted local network.

1. Connect your phone and TV to the same network.
2. On the TV, open **Settings → About** and select the build number seven times to enable **Developer options**. Menu names vary by model.
3. In **Developer options**, turn on **Network debugging**. Some TVs call this **ADB debugging** or use the **USB debugging** switch.
4. Find the TV’s IPv4 address in its network settings. Enter it on DropTV’s **Home** tab, check the port, and tap **Connect**.
5. Approve the debugging prompt on your TV. DropTV stores its ADB key in Android Keystore and remembers the last successful address and port.

If the connection fails, check that the TV is awake, the port is correct, and your Wi-Fi network allows devices to communicate. When you’re finished, tap **Disconnect** and turn off debugging on the TV.

## Send files and install apps

**Send files** lets you select one or more documents. DropTV streams them to the TV’s Downloads folder (`/sdcard/Download`), checks each size when available, and adds a number to duplicate filenames. If a transfer fails, the batch stops and completed files stay on the TV.

**Install apps** starts installation as soon as you choose a file. Only select packages you trust. The phone needs room for one temporary copy, and the TV needs space to stage and install the app.

- Choose a standalone APK or an unencrypted ZIP-format APKM containing `base.apk`.
- For APKM bundles, DropTV selects compatible CPU and screen density splits with conventional `config.*.apk` or `split_config.*.apk` names. It keeps feature and language splits and installs the set in one Android Package Manager session.
- Bundles can contain up to 512 APKs totaling 8 GiB uncompressed. The TV checks signatures, package consistency, minimum Android version, and update compatibility.

Transfers and installations continue in the background while you switch tabs or apps. Notification permission is optional. **Cancel** requests cleanup, but it can’t undo a committed installation. An abrupt disconnection can leave temporary files or an unfinished installation session on the TV.

## View and export logs

Open **Logs** to see ADB commands and TV responses. **Copy logs** copies the current text to the clipboard. **Export** saves a UTF-8 text file in a location you choose.

DropTV keeps up to 400 entries or 65,536 characters in memory until you clear the log or the app process exits. Review device details and filenames before sharing logs.

## Build and test

Use Android Studio with JDK 17, Android SDK Platform 35, Build Tools 35.0.0, and SDK Platform Tools. Set `ANDROID_HOME` or specify `sdk.dir` in `local.properties`. The wrapper downloads Gradle 8.11.1.

```sh
./gradlew assembleDebug testDebugUnitTest lintDebug
```

The debug APK is at `app/build/outputs/apk/debug/app-debug.apk`. To sign your own release in Android Studio, choose **Build → Generate Signed Bundle / APK → APK** and select your signing key. Switching between builds signed with different keys requires uninstalling the previous app, which resets its TV authorization.

Tests use a loopback ADB simulator, simulated devices for transfers and installations, and Robolectric for the interface. Shell integration tests run on Linux. To verify on hardware, connect to a TV, send a document twice, check both copies in Downloads, install a trusted APK and a compatible APKM, and export the log.
