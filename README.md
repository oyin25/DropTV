# DropTV

Send files and install APKs or APKM bundles on your Android TV from your Android phone. DropTV speaks Android Debug Bridge (ADB) directly over your local network. You don’t need a computer, root access, a command line, or a companion app on the TV.

**[Download DropTV v1.2.0 for Android](https://github.com/tanishdt/DropTV/releases/download/v1.2.0/DropTV-v1.2.0.apk)** · [Release notes and assets](https://github.com/tanishdt/DropTV/releases/tag/v1.2.0) · [SHA-256 checksum](https://github.com/tanishdt/DropTV/releases/download/v1.2.0/DropTV-v1.2.0.apk.sha256) · [Latest release](https://github.com/tanishdt/DropTV/releases/latest)

**New in v1.2.0** · Themed dialogs, automatic reconnection after browsing files, and verified in-app updates. Select several apps or files and tap **Send** once to transfer them one by one.

[Created by @tanish7v](https://tanish.digital/)

Install DropTV **on your phone** running Android 8.0 or later. Your TV must support classic ADB over TCP. Check [TV compatibility](#tv-compatibility) before you start.

<p align="center">
  <img src="docs/tv-workflow.png" width="900" alt="Three dark-mode DropTV screens showing connection to a TV, installation in progress, and a successful installation">
</p>

*Connect, install, and confirm success in dark mode. These screenshots were adapted from an earlier build. The headers now show DropTV, and the phone status bars, connection details, TV model, and package filename have been removed, masked, or replaced.*

[Get started](#get-started) · [Send files](#send-files) · [Install apps](#install-apps) · [Logs](#logs) · [Troubleshooting](#troubleshooting) · [Privacy](#privacy-and-permissions) · [Build and test](#build-and-test)

## What you can do

| Action | What happens |
| --- | --- |
| **Connect** using an IPv4 address and port | Approve the debugging prompt on first use. DropTV remembers your last successful connection settings. |
| **Send files** from Android’s system picker | Find one or more files in Downloads. Duplicate names get a numbered suffix. |
| **Install apps** from your phone or trusted APK and APKM files | Review your choices and tap **Send**. Android Package Manager installs or updates each compatible app separately. |
| **Watch progress** on Home or in a notification | The operation continues when you switch tabs or apps. You can request cancellation from Home. |
| **Review Logs** and copy or export the text | See ADB operations, TV responses, and any installation errors without opening a terminal. |

### Home and Logs

These light-mode renders use the app’s Android layouts with **demo data**.

<p align="center">
  <img src="docs/home.png" width="240" alt="Home in light mode with demo data, connection fields, Send files, and Install apps">
  <img src="docs/logs.png" width="240" alt="Logs in light mode with demo ADB activity and controls to copy, export, or clear entries">
</p>

### Install apps in light and dark mode

<p align="center">
  <img src="docs/install.png" height="210" alt="Light dialog with choices for phone apps and APK or APKM files">
  <img src="docs/install-night.png" height="210" alt="Compact dark dialog with the same choices">
</p>

## Get started

### TV compatibility

- **Phone** — Android 8.0 (API 26) or later. You don’t need to enable developer options on the phone.
- **TV** — Android TV or a compatible Google TV device with **classic TCP ADB** enabled. The usual port is `5555`. Some manufacturers disable this feature or expose only Android’s newer pairing-code and TLS wireless debugging service. DropTV v1.2.0 cannot pair with those devices.
- **Network** — Both devices must be able to reach each other on the same trusted local network. A TV connected by Ethernet can work with a phone on Wi-Fi if the router allows communication between them.

> [!IMPORTANT]
> Classic TCP ADB is unencrypted and grants powerful access to the TV. Use only devices you own or administer. Never expose the ADB port to the internet. Approve only connection requests you initiated and turn off network debugging when finished.

### Verify the download

The signed **v1.2.0** release uses application ID `dev.droptv` and version code `3`. The APK checksum identifies the exact downloaded file. The certificate fingerprint identifies the signing certificate and can be compared across builds signed with the same key.

| Value | SHA-256 |
| --- | --- |
| [DropTV-v1.2.0.apk](https://github.com/tanishdt/DropTV/releases/download/v1.2.0/DropTV-v1.2.0.apk) | `fbd022824ae2df5fe126411cb1745c871d0a874b9b7250438466e8a08c6544a4` |
| Signer certificate | `ae53d86ea68a44573fb4fc120ed6a55f87f0608d028799e4c58787ea47d8c1ef` |

<details>
<summary><strong>Check the file and signing certificate on a computer</strong></summary>

Download the APK and [its checksum file](https://github.com/tanishdt/DropTV/releases/download/v1.2.0/DropTV-v1.2.0.apk.sha256) into the same folder. Open a terminal there and use the command for your platform.

**Linux**

```sh
sha256sum -c DropTV-v1.2.0.apk.sha256
```

**macOS**

```sh
shasum -a 256 -c DropTV-v1.2.0.apk.sha256
```

**Windows PowerShell**

```powershell
Get-FileHash -Algorithm SHA256 -Path .\DropTV-v1.2.0.apk
```

The Linux and macOS commands should report `OK`. On Windows, compare the displayed hash with the APK row above, ignoring letter case.

To check the signature, run [apksigner](https://developer.android.com/tools/apksigner) from Android SDK Build Tools. The following command assumes it is on your PATH.

```sh
apksigner verify --verbose --print-certs DropTV-v1.2.0.apk
```

Verification should succeed for APK signature schemes v2 and v3. Compare **Signer #1 certificate SHA-256 digest** with the certificate row above. The public key digest is a separate field. If verification fails or a value differs, stop and obtain a fresh copy from the release page.

</details>

### Install on your phone

1. Download the [signed APK](https://github.com/tanishdt/DropTV/releases/download/v1.2.0/DropTV-v1.2.0.apk) and open it from your browser or file manager.
2. If Android asks, open **Settings → Install unknown apps** for the app that opened the download. Allow installation from that source only if you trust it.
3. Return to the Android installer, select **Install**, then **Open**. You can revoke the source’s installation permission afterward. Sending apps to the TV doesn’t require phone installation permission.
4. On Android 13 and later, DropTV may request notification permission when you first send or install a file. This is optional. You can always check progress in **Home**.

### Updating DropTV

Keep DropTV installed. On v1.0.0 or v1.1.0, open the [signed v1.2.0 APK](https://github.com/tanishdt/DropTV/releases/download/v1.2.0/DropTV-v1.2.0.apk) on the same phone and choose **Update**. On v1.1.0 you can also reach the release page through **? → Check for updates → View update**. The original signing certificate and package ID let Android preserve your settings and ADB identity.

From v1.2.0, DropTV checks GitHub for stable updates when the app is active, normally at most once per hour. With notifications enabled it also requests a background check every six hours. Android may delay those checks. You can disable automatic checks or check manually in **About**.

1. When DropTV is idle, choose **Update** in the prompt. **Later** postpones this version for a day.
2. Android downloads the APK in the background. Return to DropTV if you switch away. DropTV checks the file size, SHA-256, package ID, version and signing certificate before opening the installer.
3. If prompted, allow installs from DropTV and return to the app. Confirm **Update** in Android’s installer.

### Set up your TV

1. Open **Settings → System → About** on the TV. Some models use **Settings → Device Preferences → About**.
2. Select **Android TV OS build** or **Build number** seven times to enable **Developer options**. Follow the TV’s prompts.
3. Open **Developer options** and enable the manufacturer’s network ADB option. It may be called **Network debugging** or **ADB debugging**. On some models the **USB debugging** switch also controls network ADB. Check the model’s documentation if the switch is ambiguous.
4. Open the TV’s network settings and find the IPv4 address for its active Wi-Fi or Ethernet connection. Keep the TV awake and its remote handy.

### Connect from Home

1. Enter `<TV_IPV4>` in **TV IP address** and `<ADB_PORT>` in **Port**. Replace the placeholders with the values from your TV. The address field accepts dotted decimal IPv4 only. Enter the port separately, between `1` and `65535`.
2. Tap **Connect**. If the TV shows a debugging authorization prompt, confirm that you started the connection and approve it. DropTV waits up to 90 seconds for this approval. Only choose **Always allow** on a phone you trust.
3. Check that Home displays the expected TV model and **Connected**. Tap the help icon if you need the setup instructions again.
4. Choose **Send files** or **Install apps**. To switch TVs, finish the current operation, tap **Disconnect**, and enter the new address and port.

DropTV remembers the last successful address and port. If your router assigns the TV a different address, update the saved value on your next connection. When you finish, tap **Disconnect** and disable network debugging on the TV. Disconnecting closes the session and leaves any saved TV authorization in place.

## Send files

1. Connect to the TV and tap **Send files**.
2. Select one or more documents in Android’s file picker. Many pickers let you long-press the first file and tap others to add them.
3. Review the list, uncheck any files you want to skip, then tap **Send**. Files transfer in the order shown.
4. Watch the current item number and progress on **Home**. A file provider that omits the size will produce an indeterminate progress bar.
5. Open **Downloads** on the TV using a file manager. Check **Logs** for the final saved names.

DropTV streams each document to a temporary file in `/sdcard/Download`. It checks the resulting length when the source reports a size and then moves the file into place. It sanitizes unsupported filename characters and shortens overly long names. If `<name>.<ext>` already exists, the next copy becomes `<name> (1).<ext>`, with numbering up to 999.

Sending an APK through **Send files** saves a copy in Downloads. Use **Install apps** to run the installer.

## Install apps

> [!WARNING]
> Choose apps you trust and have permission to copy. A phone app can install successfully yet lack a TV launcher icon, remote support, or a compatible license.

1. Connect to the TV and tap **Install apps**.
2. Choose **Apps on this phone** to check one or more launcher apps. Or choose **APK or APKM files** and use Android’s picker to select one or more complete packages.
3. Review the checked items and tap **Send**. DropTV finishes each installation before starting the next. The percentage applies to the current stage of the current item.
4. Check the summary on **Home** and individual results in **Logs**. Find installed apps under **Settings → Apps** on the TV.

**Apps on this phone** sends the installed base APK and its installed split APKs together. App data, accounts, settings and downloads stay on the phone. If the phone’s APKs are unreadable or built for a different CPU or Android version, choose a TV-compatible APK or APKM instead.

**Storage requirements.** DropTV makes one temporary copy of the selected package in the phone’s private cache so it can read the archive even when the file provider supplies a stream. The app reserves 16 MiB of available space in its size check. The TV needs space for a temporary APK, the installation session, and the installed app. DropTV attempts to remove the cache copy and staged files when finished.

### Which package should I choose?

| Format | Support in v1.2.0 |
| --- | --- |
| Standalone `.apk` | Supported. It must contain an Android manifest and be installable on its own. A single split from a bundle usually cannot be installed separately. |
| ZIP-format `.apkm` | Supported when unencrypted and containing `base.apk` with the required compatible splits. |
| Encrypted or proprietary APKM, `.aab`, `.apks`, `.xapk` | Unsupported. Obtain a compatible standalone APK or unencrypted APKM from the publisher. Changing the extension does not convert a package. |

### How APKM selection works

DropTV groups conventional `config.<variant>.apk` and `split_config.<variant>.apk` entries by module, including feature-prefixed configurations. Selection uses the **TV’s** capabilities.

| Part | Selection rule |
| --- | --- |
| Base | Include `base.apk` first. |
| CPU architecture (ABI) | Read the TV’s preferred ABI list, falling back to its primary ABI. Choose the first supported architecture available in every module that has CPU-specific splits. Stop before installation if no common match exists. |
| Display density | Read the effective density from `wm density`, preferring an override, then try `ro.sf.lcd_density`. Choose the nearest density per module, preferring the higher density on a tie. If the TV reports no usable density, retain all density variants. |
| Features and languages | Keep feature APKs, language splits, and unrecognized configurations. Non-APK archive entries are ignored. |

Bundles are limited to **512 APKs** and **8 GiB of uncompressed APK data**, counted before filtering. DropTV rejects duplicate APK names, duplicate recognized configurations, unsafe APK paths, and empty parts. It verifies the size and CRC of each selected part while streaming. Unusual naming conventions can prevent automatic selection. Android Package Manager makes the final decision on signatures, required splits, Android version, and update compatibility.

### Progress and cancellation

Take your time in the picker. Before sending, DropTV checks the connection and tries to reconnect once to the original address if needed. It checks the reported model and stops if it changed. If the check fails, tap **Retry selection** while the selection is still available. A transfer or installation that already started is never automatically replayed.

DropTV runs one operation at a time in a foreground service. You can switch tabs or use another app while it works. Both queues continue after an individual failure such as an unreadable file or an incompatible app. Connection loss stops the queue. Tap **Cancel** on Home to stop the remaining items and request cleanup. Completed items stay on the TV. Retry only the failed or skipped items.

A lost connection or force-stop can leave a temporary file or unfinished installation session on the TV. Transfers do not automatically resume. If the connection drops during the final installation step, check **Settings → Apps** on the TV before retrying. Cancelling cannot reverse a completed installation.

## Logs

The **Logs** tab shows timestamped ADB activity, TV responses, and errors. Commands are displayed in familiar ADB notation. The app implements the protocol itself and provides no interactive terminal.

```text
<time>  $ adb connect <TV_IPV4>:<ADB_PORT>
<time>  Waiting for approval on the TV
<time>  $ adb shell getprop ro.product.model
<time>  <TV_MODEL>
<time>  Connected to <TV_MODEL> at <TV_IPV4>:<ADB_PORT>
```

- **Copy logs** copies the current text to the system clipboard.
- **Export** opens the system file picker to save a UTF-8 text file. The default name follows `DropTV-<date>.txt`.
- **Clear logs** asks for confirmation and clears the in-memory history. Clipboard copies and exported files remain separate.

The log retains up to 400 entries or 65,536 characters, whichever limit is reached first. Individual messages are truncated after 4,096 characters. Older entries roll off automatically, and the history disappears when the app process exits. Export the log before closing the app if you need it for troubleshooting.

## Troubleshooting

| Symptom or log message | What to check |
| --- | --- |
| **Can’t reach the TV**, refusal, or timeout | Wake the TV, verify its current IPv4 address and classic ADB port, and check that network debugging is enabled. Guest Wi-Fi and client isolation can block communication between devices. |
| **This port requires wireless pairing** | The chosen endpoint uses TLS. Check whether the TV offers classic network ADB. A pairing code and its temporary port cannot be used in the Home fields. |
| Approval times out | Keep the TV screen visible and retry. Accept the prompt on the TV with its remote. A phone the TV already trusts may connect without another prompt. |
| Connected earlier, now disconnected | The TV may have slept or changed networks. Reconnect from Home. The last saved address can become stale. |
| The picker cannot open the file or the size differs | Download a complete local copy to the phone and select it again. Cloud-backed document providers may need a separate internet connection. |
| A sent file is missing | Check the saved path in Logs, refresh the TV’s file manager, and look for a numbered filename in Downloads. A media library may take time to index a file. |
| **Free up space on this phone** or `INSTALL_FAILED_INSUFFICIENT_STORAGE` | The first message concerns the phone’s cache. The Package Manager error concerns the TV. Make room on the device reporting the problem. |
| Missing `base.apk`, corrupt part, or invalid archive | Obtain the complete, unencrypted APKM again. A standalone APK must be selected with its original `.apk` extension. |
| `INSTALL_FAILED_NO_MATCHING_ABIS` or CPU mismatch | Choose a build supporting the CPU modes reported by the TV’s Android system. A TV with a 64-bit processor can still run a 32-bit Android system. |
| `INSTALL_FAILED_MISSING_SPLIT` | Select the complete compatible bundle or a standalone APK. A base APK alone may depend on additional modules. |
| `INSTALL_FAILED_OLDER_SDK` | The package requires a newer Android version. Check the app’s minimum Android version against the TV’s system version. |
| `INSTALL_FAILED_UPDATE_INCOMPATIBLE` or `INSTALL_FAILED_VERSION_DOWNGRADE` | Obtain an update signed by the same publisher with an appropriate version code. Uninstalling the existing app can erase its data. |
| Success appears but there is no launcher icon | Inspect **Settings → Apps** on the TV. Some apps install successfully but do not provide an Android TV launcher activity. |

## Privacy and permissions

DropTV connects to the address you enter. It has no account system, analytics SDK, advertising SDK, automatic network scan, or file relay server. A cloud storage provider selected in the Android picker may independently download or upload your documents.

| Android permission | Purpose |
| --- | --- |
| `INTERNET` | Connect to the TV, check GitHub for updates and download an update you choose. |
| `ACCESS_NETWORK_STATE` | Schedule checks when a network is available. |
| `REQUEST_INSTALL_PACKAGES` | Ask Android to install a verified DropTV update on your phone. You control this permission in Android settings. |
| `FOREGROUND_SERVICE` and `FOREGROUND_SERVICE_DATA_SYNC` | Keep user-initiated work active when the app leaves the foreground. |
| `WAKE_LOCK` | Keep the CPU awake during an operation. The partial wake lock has a one-hour timeout and is released when the operation finishes. |
| `POST_NOTIFICATIONS` | Show transfer progress and available updates on Android 13 and later. Granting this permission is optional. |

The [manifest](app/src/main/AndroidManifest.xml) requests no broad storage access. The Android document picker grants access to the items you select. DropTV stores the last successful address and port in private preferences and keeps its ADB authorization key in Android Keystore. This per-installation key is separate from the release signing certificate. App backup is disabled.

The app picker queries launcher activities locally. Only the packages you select are sent to your TV. Update checks send no app list, files, logs or TV address to GitHub.

Logs may include network addresses, device details, filenames, paths, and package information. Progress notifications can display the current file. Check your lock-screen settings and redact identifying information before sharing logs or screenshots.

## Architecture

The app uses native Android views, Java, and Android platform APIs. AndroidX Core’s FileProvider grants the installer temporary read access to the verified APK. The main sources live under [app/src/main/java/dev/droptv](app/src/main/java/dev/droptv).

| Component | Responsibility |
| --- | --- |
| [MainActivity](app/src/main/java/dev/droptv/MainActivity.java) and [Endpoint](app/src/main/java/dev/droptv/Endpoint.java) | Validate a numeric IPv4 address and port, control Home and Logs, launch system pickers, and render service state. |
| [TransferService](app/src/main/java/dev/droptv/TransferService.java) | Bind the UI to the current operation, serialize network work on one worker, update progress on the main thread, and handle cancellation and foreground notifications. |
| [Identity](app/src/main/java/dev/droptv/Identity.java) and [adb](app/src/main/java/dev/droptv/adb) | Maintain a 2048-bit RSA key in Android Keystore, handle classic ADB authorization, and implement shell and SYNC file transfers over TCP. |
| [Documents](app/src/main/java/dev/droptv/Documents.java) and [FileSender](app/src/main/java/dev/droptv/files/FileSender.java) | Read selected content URIs, prepare a seekable package copy when necessary, and stream ordinary files into Downloads. |
| [Apkm](app/src/main/java/dev/droptv/install/Apkm.java) and [Installer](app/src/main/java/dev/droptv/install/Installer.java) | Select compatible parts and stage them in one Package Manager session. |
| [EventLog](app/src/main/java/dev/droptv/EventLog.java) and [LogPanel](app/src/main/java/dev/droptv/LogPanel.java) | Maintain bounded in-memory history, render timestamped entries, and support copying and export. |

Both APK and APKM installations use `pm install-create -r`. For each selected APK, DropTV pushes a uniquely named temporary file to `/data/local/tmp`, runs `pm install-write`, and requests removal of the staged file. It runs `pm install-commit` only after all writes succeed. On failure it attempts `pm install-abandon` for the unfinished session. These steps explain the separate entries in Logs.

## Build and test

### Toolchain

| Component | Version |
| --- | --- |
| JDK | 17, with Java 8 source and target compatibility |
| Android SDK | Platform 35, Build Tools 35.0.0, and Platform Tools |
| Android API levels | Minimum 26, compile and target 35 |
| Build system | Gradle wrapper 8.11.1 and Android Gradle Plugin 8.9.2 |
| Tests | JUnit 4.13.2 and Robolectric 4.14.1 |

Open the project root in Android Studio or use the wrapper in a terminal. Point `ANDROID_HOME` to your SDK, or set `sdk.dir` in a local `local.properties` file. The first build needs network access to download Gradle and the build and test dependencies.

```sh
./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug
```

On Windows, use `.\gradlew.bat` in PowerShell. The wrapper handles the Gradle version for you.

| Output | Location |
| --- | --- |
| Installable debug APK | `app/build/outputs/apk/debug/app-debug.apk` |
| Unit test report | `app/build/reports/tests/testDebugUnitTest/index.html` |
| Android lint report | `app/build/reports/lint-results-debug.html` |

To produce a signed build of your own, choose **Build → Generate Signed Bundle / APK → APK** in Android Studio, select the app module and a keystore you control, and build the release variant. Keep signing credentials private. A debug or locally signed build uses a different certificate from the published release. Switching between incompatible signing keys requires uninstalling the previous build, which removes its local preferences and ADB identity. You may need to authorize the phone again.

### Test coverage

The [test suite](app/src/test/java/dev/droptv) runs without a physical TV or personal documents.

- **BatchTest** checks sequential processing, partial failures, cancellation and disconnection.
- **DropTVTest** checks address and port validation and bounded log storage.
- **AdbClientTest** uses a local loopback simulator for authorization, shell output, multi-packet file transfer, connection loss, cancellation, and invalid responses.
- **FileSenderTest** checks filename handling and runs the generated shell commands in a temporary directory on Linux. The shell-specific cases are skipped on other hosts.
- **InstallerTest** checks split selection, damaged bundles, session validation, failed writes and commits, and cleanup using simulated devices.
- **TransferTargetTest** covers idle connections, reconnect failures and changes to the TV address or model.
- **MainActivityTest** uses Robolectric on API 35 for the UI, picker recovery, update prompts and validation, foreground worker errors, clipboard and export behavior, and a compact dark-mode layout.

To run just the installer tests during development, use the following command.

```sh
./gradlew :app:testDebugUnitTest --tests 'dev.droptv.install.InstallerTest'
```

### Hardware checks and contributions

For a hardware check, use a TV you administer. Authorize the phone, send the same non-sensitive document twice, and confirm that both copies remain in Downloads. Install a trusted standalone APK and a compatible APKM. Switch tabs during a transfer, confirm the final result, then copy and export the log. Disconnect and turn off debugging afterward.

When reporting a problem, include the DropTV version, phone and TV Android versions, operation, package format if applicable, and the smallest redacted log excerpt that shows the failure. For a code change, include a focused regression test and describe any hardware checks separately from simulator results.
