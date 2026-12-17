# Baryals Invention

An all-in-one Android app with a liquid-glass, iOS-style look.

## Features

**🛡️ Shield: virus scanner**
- Scans every installed app and every file on your storage (Downloads, APKs, documents, everything)
- Daily automatic scan in the background, with a notification when it's done
- Built to avoid false alarms:
  - **THREAT** only shows when an app or file *exactly* matches the virus signature list (SHA-256 hash or package name). It never guesses.
  - **REVIEW** only shows for apps installed from outside an app store that have **two or more** strong malware patterns at once (screen reading plus fake overlays, SMS reading plus screen access, hidden plus device admin, and so on). Play Store and other store apps are never flagged by guesses.
- Uninstall, delete or trust results right from the app
- Signatures update straight from this repo's `signatures/` folder

**⚡ Performance**
- Real whole-screen FPS (works in games) via Shizuku
- Floating, draggable glass FPS meter over any app: FPS, battery temperature, CPU speed
- Live RAM, battery, CPU core speeds, refresh rate, FPS graph
- Boost (clear background apps), lock max refresh rate, animation speed

**💻 Code editor**
- Syntax highlighting for Kotlin, Java, Python, JavaScript, HTML
- Line numbers, auto-indent, coding key bar (tab, brackets, quotes…)
- Open and save files on your phone, autosave
- **Run JavaScript** with a console, and **preview HTML**, right in the app

**🔤 Text changer**
- 16 fancy font styles (bold, script, gothic, bubble, upside down…) that paste anywhere
- System-wide text size (with Shizuku)
- In-app font picker

**⌨️ iPhone keyboard**
- A full keyboard that looks and feels like iOS: rounded keys, gray deck, key balloons, light/dark
- Double-tap shift for caps lock, hold delete, slide to correct, double-space period, auto-caps
- Top bar with Paste, quick emojis and cursor arrows
- One-tap setup with Shizuku

**🎨 Liquid-glass UI**: animated liquid background, glass cards, floating tab bar, springy animations, dark/light mode.

## Get the APK

Every push to `main` builds the app on GitHub automatically:

1. Open the **Actions** tab and wait for the green check (about 5 minutes).
2. Open **Releases** on the repo page and download `BaryalsInvention.apk`.
3. Install it (allow "Install unknown apps" for your browser or file manager if Android asks).

## Shizuku (for pro features)

Shizuku gives the app ADB powers without root, started with Wireless debugging:

1. Install **Shizuku** from the Play Store.
2. Settings → About phone → tap **Build number** 7 times to unlock Developer options.
3. Connect to Wi-Fi, then turn on **Developer options → Wireless debugging**.
4. Open Shizuku → **Start via Wireless debugging** → pair with the code → **Start**.
5. In Baryals Invention go to **Tools → Shizuku** and tap **Allow access**.

After a reboot, start Shizuku again.

## Add virus signatures

Add one SHA-256 hash per line to `signatures/sha256.txt`, or a confirmed malware package name to `signatures/packages.txt`, then push. Phones pick them up on their next daily scan, or when you tap **Update** in Shield.

The EICAR test hash is included so you can prove detection works: search "EICAR test file", save it to your phone, and run a Full scan.

## Keep updates installable (optional)

Without a signing key, each GitHub build is signed with a fresh debug key, so you have to uninstall before installing a newer build. To install updates over the old version, add a permanent key once:

```bash
keytool -genkeypair -v -keystore release.jks -alias baryal -keyalg RSA -keysize 2048 -validity 10000
base64 -w 0 release.jks > release.b64
```

Then in the repo: **Settings → Secrets and variables → Actions**, add:
- `KEYSTORE_BASE64`: the contents of `release.b64`
- `KEYSTORE_PASSWORD`: your keystore password
- `KEY_ALIAS`: `baryal`
- `KEY_PASSWORD`: your key password

Keep `release.jks` safe and never commit it.

## What Android doesn't allow

- **Whole-phone font style**: no app can change the system font, even with Shizuku. Use your phone's settings (Samsung: Display → Font size and style). The app changes text size system-wide and gives you fancy fonts that paste anywhere.
- **No antivirus catches everything.** This scanner is tuned to avoid false alarms, so it relies on the signature list for confirmed threats. The more signatures you add, the more it catches.
- **FPS** needs Shizuku, and a few phones block the frame counter.

## Build locally

Open the folder in Android Studio and press Run, or run `./gradlew assembleRelease`.
