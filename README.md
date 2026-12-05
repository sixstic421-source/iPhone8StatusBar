<div align="center">

# iOS 8 Status Bar

**Classic iOS 8 status bar layout for modern AOSP / LineageOS devices.**

![Android](https://shields.io)
![Xposed](https://shields.io)
![ROM](https://shields.io)
![Build](https://shields.io)

</div>

---

## ✨ Features

* **Home & Apps Status Bar:**
  * Centers the system clock cleanly at the top of the screen.
  * Moves mobile signal and Wi-Fi indicators to the left edge.
  * Hides cluttered notification icons from the status bar for a clean iOS look.
* **Lockscreen:**
  * Places a minimal white padlock icon right in the center of the status bar.
  * Moves network & Wi-Fi icons to the left and hides redundant carrier labels.
* **Quick Settings / Notification Shade:**
  * Keeps the clock strictly centered at a unified font size without scaling jumps during swipe gestures.
  * Aligns the date cleanly on the left edge in both compact and expanded states.
* **Zero-Bloat & Lightweight:**
  * Pure Java Xposed hooks with dynamic `dp` scaling — works out of the box across different screen densities (720p to 1440p).

---

## 📸 Screenshots

> *Tip: Upload your screenshots to a `screenshots/` folder in this repo and replace the paths below.*

| Home Screen | Lockscreen | Quick Settings |
| :---: | :---: | :---: |
| <img src="screenshots/home.png" width="240"/> | <img src="screenshots/lockscreen.png" width="240"/> | <img src="screenshots/qs.png" width="240"/> |

---

## 📲 Installation

1. Make sure you have **Magisk** (with Zygisk enabled) and **LSPosed** (or **Vector**) installed.
2. Download the latest `app-debug.apk` from the **Actions** tab (or **Releases**).
3. Install the APK on your device.
4. Open **LSPosed / Vector** → **Modules** → Enable **iOS 8 Status Bar**.
5. Ensure **`System UI` (`com.android.systemui`)** is checked in the module scope.
6. Reboot your device (or soft-reboot SystemUI).

---

## 🛠️ Building from Source

This repository uses **GitHub Actions** to compile the APK automatically on every push without requiring local Android Studio setup.

1. Fork this repository.
2. Go to **Actions** → **Build Xposed Module** → **Run workflow**.
3. Download the compiled APK from the **Artifacts** section once the build finishes.

---

<div align="center">
<sub>Built for AOSP / LineageOS customization enthusiasts.</sub>
</div>
