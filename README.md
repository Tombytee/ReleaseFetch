 <div align="center">

# ReleaseFetch

### Smart GitHub Release Analyzer for Android

**Find the right APK. Download it. Manage it. All in one place.**

[![Android](https://img.shields.io/badge/Android-7.0%2B-3DDC84?style=for-the-badge&logo=android&logoColor=white)](https://www.android.com/)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.2.10-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white)](https://kotlinlang.org/)
[![Jetpack Compose](https://img.shields.io/badge/Jetpack-Compose-4285F4?style=for-the-badge&logo=jetpackcompose&logoColor=white)](https://developer.android.com/compose)

[**Download Latest Version**](https://github.com/Tombytee/ReleaseFetch/releases/latest) · [**Report a Bug**](https://github.com/Tombytee/ReleaseFetch/issues) · [**Source Code**](https://github.com/Tombytee/ReleaseFetch)

</div>

---

## 📱 About ReleaseFetch

ReleaseFetch makes discovering and downloading GitHub releases effortless.

Simply paste a public GitHub repository URL to explore its releases, inspect available assets, and automatically identify APKs compatible with your device.

No manually searching through assets. No guessing which APK to download.

Everything is managed through a clean Android interface with an integrated Download Manager and APK Library.

## ✨ Features

### 🔍 GitHub Release Analyzer

- **Flexible Repository Input** — Supports full GitHub URLs, `owner/repo` shorthand, and SSH-style paths.
- **Release Browser** — Explore release versions, switch between tags, and read release notes.
- **Smart Pagination** — Load older releases on demand.
- **Platform Categories** — Automatically organizes assets into Android, Windows, macOS, Linux, iOS, and Other.
- **Repository History** — Pin favourite repositories and revisit recent analyses.
- **Offline-Friendly Cache** — Access previously cached release information.

### 🎯 Smart APK Compatibility Detection

ReleaseFetch analyzes your device's CPU architecture, Android version, and SDK level to find suitable APK builds.

| Architecture | Supported Device Type |
|:---|:---|
| `arm64-v8a` | 64-bit ARM |
| `armeabi-v7a` | 32-bit ARM |
| `x86_64` | 64-bit x86 / Emulators |
| `universal` | Universal / ABI-independent |

Compatible builds are automatically scored and highlighted with a recommendation, helping you choose the right APK.

### 📥 Advanced Download Manager & APK Library

A complete download management experience, integrated directly into ReleaseFetch.

- **Live Download Tracking** — Monitor download progress, transfer speed, and downloaded file size.
- **Visual Progress Indicators** — Material 3 progress rings and fluid progress indicators.
- **Download Cancellation** — Cancel active downloads whenever needed.
- **Organized Download Status** — Separate active, queued, paused, failed, and completed downloads.
- **Automatic APK Detection** — Automatically detects completed downloads and manually copied APKs.
- **APK Search** — Quickly find files by filename.
- **Smart Sorting** — Sort by Newest, Oldest, Name, or File Size.
- **Bulk Selection** — Select and delete multiple APKs with confirmation.
- **Storage Overview** — View total APK count and combined storage usage.
- **Quick Actions** — Install, Share, Delete, Rescan, and open the Downloads folder.

### 🎨 Appearance & Settings

- **Auto Mode** — Automatically follows your Android system theme.
- **Light Mode** — A clean light appearance.
- **Dark Mode** — A comfortable dark appearance.
- **Material You** — Dynamic color support on Android 12+.
- **Persistent Preferences** — Your selected appearance is remembered.

### 🔄 In-App Update System

- Automatic update checks on launch.
- Manual update checks from Settings.
- Optional and mandatory update support.
- Download progress and installation guidance.
- Clear update notifications and dialogs.

---

## ⬇️ Download & Installation

<div align="center">

### Get the Latest Release

[![Download APK](https://img.shields.io/badge/Download-Latest%20APK-2EA44F?style=for-the-badge&logo=android&logoColor=white)](https://github.com/Tombytee/ReleaseFetch/releases/latest/download/app-release.apk)

[View All Releases](https://github.com/Tombytee/ReleaseFetch/releases)

</div>

**Installation steps**

1. Download the APK from the official GitHub release.
2. Open the downloaded APK.
3. If prompted, allow installation from the browser or file manager you are using.
4. Follow Android's package installer instructions.
5. Open ReleaseFetch and start analyzing GitHub repositories.

### ⚠️ Installation & Play Protect Troubleshooting

Android and Google Play Protect may sometimes display security warnings when installing APKs outside the Play Store.

If you encounter a warning:

**1. Check for Install Anyway**

- Expand **More details** if the option is available.
- Check whether Android offers **Install anyway** or a similar override.
- Only proceed if you have verified that the APK came from the official ReleaseFetch GitHub repository.

**2. If installation is still blocked**

For a trusted APK that you have independently verified, you may temporarily disable Play Protect scanning:

1. Open Google Play Store.
2. Tap your profile picture → **Play Protect**.
3. Open the Settings gear icon.
4. Temporarily disable **Scan apps with Play Protect**.
5. Retry installation.
6. Turn Play Protect back ON immediately afterwards.

<details>
<summary><strong>Important security information</strong></summary>

Disabling Play Protect reduces your device's protection against potentially harmful applications. This should only be a last resort for an APK whose source and integrity you have verified.

Some Android security blocks cannot be bypassed using Install Anyway. Do not ignore warnings identifying an application as harmful.

Play Protect scanning and the Android **Allow from this source** permission are two separate settings.

Official documentation: [Google Play Protect Help](https://support.google.com/android/answer/2812853)

</details>

---

## 📂 Download Location & Storage

All downloaded files are stored in:

```text
Downloads/
└── ReleaseFetch/
    ├── app-example.apk
    ├── another-app.apk
    └── ...
```

**Storage behavior**

- The APK Library scans the actual download folder instead of relying exclusively on saved download history.
- Completed APKs are detected automatically.
- Manually copied APKs can also appear in the library when the required folder access is granted.
- Deleted files are removed from the library during refresh or rescan.
- APK files remain available after app restarts or app data clearing, provided the files themselves remain accessible.

**Android storage compatibility**

| Android Version | Storage Handling |
|:---|:---|
| Android 10+ | MediaStore and optional SAF folder access |
| Android 7.0–9 | Runtime storage permissions |

---

## 🛠️ Tech Stack

| Component | Technology |
|:---|:---|
| Language | Kotlin 2.2.10 |
| UI Framework | Jetpack Compose |
| Design System | Material Design 3 |
| Architecture | MVVM |
| State Management | StateFlow |
| Asynchronous Tasks | Kotlin Coroutines |
| Networking | Retrofit 2.12.0, OkHttp 4.10.0 |
| JSON Parsing | Moshi 1.15.2 |
| Local Database | Room 2.7.0 |
| Preferences | DataStore 1.1.7 |
| Image Loading | Coil 2.7.0 |
| Download System | Foreground Service, MediaStore |
| APK Installation | FileProvider |
| Release Optimization | R8 Full Mode, Resource Shrinking |

## 📋 Project Information

| Detail | Value |
|:---|:---|
| Application | ReleaseFetch |
| Current Version | `1.7` |
| Version Code | `7` |
| Package ID | `com.tombytee.releasefetch` |
| Minimum Android | 7.0 (API 24) |
| Target SDK | 36 |
| Compile SDK | 36 |
| License | See repository |

## 💻 Build from Source

Clone the repository:

```bash
git clone https://github.com/Tombytee/ReleaseFetch.git
cd ReleaseFetch
```

Build the debug APK:

```bash
./gradlew :app:assembleDebug
```

Run unit tests:

```bash
./gradlew :app:testDebugUnitTest
```

Build the release APK:

```bash
./gradlew :app:assembleRelease
```

> **Note:** Release builds require a configured signing keystore and the appropriate signing environment variables.

---

## 🤝 Contributing

Contributions, bug reports, and feature suggestions are welcome!

1. Fork the repository.
2. Create a feature branch.
3. Make your changes.
4. Submit a Pull Request.

```bash
git checkout -b feature/your-feature
```

Found a bug or have an idea?

[**Open an Issue →**](https://github.com/Tombytee/ReleaseFetch/issues)

---

<div align="center">

## 👨‍💻 Credits

**Designed & Developed by**

### [Subham Kumar Prusty (@Tombytee)](https://github.com/Tombytee)

*Built with curiosity and AI-assisted development. 🇮🇳*

**ReleaseFetch — Find. Download. Manage.**

</div>
