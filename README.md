# ReleaseFetch

**Smart GitHub release discovery, device-compatible APK matching, and an integrated Download Manager & APK Library for Android.**

ReleaseFetch takes the guesswork out of downloading Android apps and release binaries from GitHub. Paste any public repository link, inspect its releases and assets without navigating web pages, identify the APK built for your device's CPU architecture, and manage every download directly inside the app.

- **Latest Release:** [ReleaseFetch Releases](https://github.com/Tombytee/ReleaseFetch/releases/latest)
- **Direct APK Download:** [`app-release.apk`](https://github.com/Tombytee/ReleaseFetch/releases/latest/download/app-release.apk)
- **Source & Issues:** [GitHub Repository](https://github.com/Tombytee/ReleaseFetch) · [Report an Issue](https://github.com/Tombytee/ReleaseFetch/issues)

---

## Key Features

### 1. GitHub Release Analyzer
- **Flexible Repository Input:** Paste a full GitHub repository URL (`https://github.com/owner/repo`), `owner/repo` shorthand, or SSH-style path.
- **Release Browser & Pagination:** Switch between release tags, read or copy formatted release notes, open the release tag directly on GitHub, and load older release pages on demand.
- **Categorized Assets & Live Filtering:** Automatically separates source archives from build artifacts, groups downloads by platform (`Android`, `Windows`, `macOS`, `Linux`, `iOS`, and `Other`), and lets you filter release files by filename or CPU ABI.
- **Offline-Friendly History & Cache:** Pin favorite repositories, revisit recent analyses, and browse previously cached release pages backed by Room.

### 2. Smart Device Architecture Matching
ReleaseFetch inspects your device profile (`Build.SUPPORTED_ABIS`, Android version, and SDK level) and scores Android APK assets accordingly:

| Architecture | Description |
|:---|:---|
| `arm64-v8a` | 64-bit ARM devices |
| `armeabi-v7a` | 32-bit ARM devices |
| `x86_64` | 64-bit x86 / emulator devices |
| `universal` | Multi-architecture / ABI-independent APKs |

Compatible builds are highlighted and recommended at the top of the release view so you install the right APK the first time.

### 3. Advanced Download Manager & APK Library
Accessible directly from the top bar, the built-in Download Manager turns `Downloads/ReleaseFetch/` into a live, organized APK library:
- **Live Active Downloads:** Real-time percentage, transfer speed (`B/s`, `KB/s`, `MB/s`), downloaded vs. total file size, Material 3 circular progress rings, fluid indeterminate/determinate progress bars, and working download cancellation.
- **Separate Status Sections & Retry Controls:** Keeps active transfers (`Queued`, `Running`, `Paused`), failed downloads (with one-tap **Retry** and **Clear All**), and non-APK completed downloads cleanly organized.
- **Automatic APK Library Sync:** Completed APK downloads appear automatically in the library without manual refreshing, alongside APKs copied manually into `Downloads/ReleaseFetch/`. Externally deleted files are pruned automatically on refresh/resume.
- **Search, Sort & Bulk Management:** Filter APKs by filename, sort by **Newest**, **Oldest**, **Name**, or **File size**, and delete individual APKs or multi-select for bulk deletion with confirmation.
- **Storage Overview:** Displays the total number of available APKs and combined storage occupied in `Downloads/ReleaseFetch/`.
- **Quick Actions:** One-tap **Install**, **Share**, **Delete**, manual **Rescan**, and **Open Downloads** folder shortcut.

### 4. Appearance, Settings & In-App Updates
- **Theme Mode Selector:** Choose **Auto** (follows system Light/Dark mode), **Light**, or **Dark** inside **Settings → Appearance**, with curated Apple-style layered glass surfaces, crisp hairline borders, and clear dialog/sheet elevation.
- **In-App Update Checker:** Automatically checks for newer versions on launch and supports manual checks in **Settings → System & Updates**, handling both optional and mandatory updates with download progress and unknown-sources permission guidance.

---

## Workflow Overview

```mermaid
flowchart TD
    A(["Paste GitHub Repo URL or owner/repo"]) --> B["Fetch Releases via GitHub API"]
    B --> C["Detect Device CPU ABI & Android SDK"]
    C --> D["Score & Highlight Compatible APKs"]
    D --> E["Start Foreground Service Download"]
    E --> F["Save to Downloads/ReleaseFetch/"]
    F --> G(["Manage, Share, or Install from APK Library"])
```

---

## Download & Installation

1. Open the [Latest Release](https://github.com/Tombytee/ReleaseFetch/releases/latest) page on GitHub (or download [`app-release.apk`](https://github.com/Tombytee/ReleaseFetch/releases/latest/download/app-release.apk) directly).
2. Tap the downloaded APK on your Android device to launch the system package installer.
3. If prompted by Android, enable **Allow from this source** for your browser or file manager (and for ReleaseFetch when installing downloaded APKs from inside the app).
4. Open ReleaseFetch, paste a public repository such as `owner/repo`, and tap **Analyze**.

---

## Download Folder & Storage Behavior

- **Location:** All downloads are saved inside `Downloads/ReleaseFetch/`.
- **Source of Truth:** The APK Library scans `Downloads/ReleaseFetch/` directly rather than relying on a stale database cache.
- **Android 10+ (Scoped Storage):** ReleaseFetch queries `MediaStore.Downloads` for its own downloads and offers an optional **Link Downloads/ReleaseFetch** Storage Access Framework (SAF) folder grant to list, share, and delete APKs placed into the folder externally.
- **Android 7.0 – 9 (API 24–28):** Uses standard runtime storage permission to read and manage files inside `Downloads/ReleaseFetch/`.

---

## Technical Overview

| Component | Details |
|:---|:---|
| Current Version | `1.9` (`versionCode` `9`) |
| Package ID | `com.tombytee.releasefetch` |
| Minimum SDK | Android 7.0 (API 24) |
| Target / Compile SDK | Android 16 (API 36) |
| Language & UI | Kotlin 2.2.10, Jetpack Compose, Material Design 3 |
| Concurrency & State | MVVM, StateFlow, Kotlin Coroutines |
| Networking & JSON | Retrofit 2.12.0, OkHttp 4.10.0, Moshi 1.15.2 (KSP codegen) |
| Local Persistence | Room 2.7.0 (repo history & release cache), DataStore Preferences 1.1.7 |
| Image Loading | Coil 2.7.0 |
| Downloads & Install | Foreground Service (`dataSync`), MediaStore, FileProvider |
| Release Build | R8 Full Mode (`isMinifyEnabled = true`, `isShrinkResources = true`, DEX startup optimization) |

### Building Locally

```bash
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
```

> Release builds (`./gradlew :app:assembleRelease`) require signing keystore environment variables (`KEYSTORE_PATH` or `my-upload-key.jks`, `STORE_PASSWORD`, and `KEY_PASSWORD`) configured in your environment.

---

## Contributing & Feedback

Contributions, bug reports, and feature ideas are welcome:

1. Fork [Tombytee/ReleaseFetch](https://github.com/Tombytee/ReleaseFetch).
2. Create a feature branch (`git checkout -b feature/your-feature`).
3. Commit your changes and open a Pull Request.

Found a bug or have a suggestion? Open an issue on [GitHub Issues](https://github.com/Tombytee/ReleaseFetch/issues).

---

## Credits

Designed and developed by **Subham Kumar Prusty** ([@Tombytee](https://github.com/Tombytee)).
