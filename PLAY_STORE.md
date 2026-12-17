# Publishing Heros on Google Play

Everything you need, in order.

## 1. What you need first

- A **Google Play Console developer account** (one-time $25 fee): https://play.google.com/console
- **New personal accounts must run a closed test first:** at least 12 testers opted in for 14 days in a row before you can publish to everyone. Invite friends by email in Play Console → Testing → Closed testing.
- An **upload key** so GitHub can build a Play-ready bundle (step 2).

## 2. Upload key (one time)

Play only accepts app bundles signed with your own upload key. Once the key is added to the repo, every GitHub build also makes `Heros-play.aab` in **Releases**.

Add these 4 secrets in GitHub → repo **Settings → Secrets and variables → Actions**:

| Secret | Value |
|---|---|
| `KEYSTORE_BASE64` | your `.jks` file, base64-encoded |
| `KEYSTORE_PASSWORD` | keystore password |
| `KEY_ALIAS` | key alias (for example `baryal`) |
| `KEY_PASSWORD` | key password |

Make the key on a computer with Java installed:

```bash
keytool -genkeypair -v -keystore upload.jks -alias baryal -keyalg RSA -keysize 2048 -validity 10000
base64 -w 0 upload.jks > upload.b64
```

**Back up `upload.jks` and the passwords.** If you lose them, Play support can reset the upload key, but it takes days. In Play Console, keep **Play App Signing** turned on (the default).

## 3. Create the app in Play Console

- App name: **Heros**
- Default language: English (United States)
- App or game: **App**
- Free or paid: **Free**

## 4. Store listing

**Short description (80 characters max):**
> Virus scanner, security checkup, real FPS meter, game booster & power tools.

**Full description:**
> Heros keeps your Android safe, fast and under your control, with a clean black design.
>
> 🛡️ SECURITY
> • Virus scanner: checks every app and file against known threats
> • Install Guard: automatically checks new apps and downloads
> • Daily automatic scans
> • Security Checkup: your phone's safety score, with one-tap fixes
> • Link Checker: spot scam and phishing links before you tap (share links straight to the app)
> • Privacy Check: see which apps can use your camera, mic, location and more
>
> ⚡ PERFORMANCE
> • Real FPS meter with a floating overlay for games (uses Shizuku)
> • Game Booster: clear memory, max refresh rate and Do Not Disturb, then launch
> • Live CPU, RAM, battery and temperature
> • Charge limit and overheat alerts
>
> 🧰 POWER TOOLS (with Shizuku, no root)
> • App Manager: freeze, force stop, block background, optimize
> • Safe DNS, system toggles, screen density, battery tools
> • Terminal for ADB commands
>
> ✨ EVERYDAY
> • QR scanner and QR maker
> • Screen Time
> • Storage Cleaner
> • Speed test
> • Fancy text fonts
> • Code editor with JavaScript and HTML preview
> • Hardware test: screen, touch, flashlight, sensors, bubble level
>
> No accounts. No ads. No tracking. Scans run on your phone.

**Graphics** (in the `store/` folder of this repo):
- App icon: `store/icon-512.png`
- Feature graphic: `store/feature-graphic-1024x500.png`
- Phone screenshots: take 2–8 on your phone (Home, Shield, Performance, Security Checkup, Game Booster, Tools)

**Category:** Tools. **Tags:** Security, Antivirus, Utilities.
**Contact:** an email address (required) and the website `https://github.com/bkbkbkbkbk122/Bklarp`.

## 5. App content (Policy → App content)

**Privacy policy URL:**
`https://github.com/bkbkbkbkbk122/Bklarp/blob/main/PRIVACY.md`

**Ads:** No ads.

**App access:** All functionality is available without special access. Note for reviewers: Shizuku features are optional and need the free Shizuku app.

**Content rating:** fill in the questionnaire. Category: Utility/Productivity. Answer **No** to violence, sexual content, gambling and similar questions. Expected rating: Everyone / PEGI 3.

**Target audience:** 13+ (not designed for children).

**Data safety** (answer exactly like this):
- Does your app collect or share any of the required user data types? → **Yes**, only: **Device or other IDs** (a random install ID for the live user count). Collected, not shared, not linked to the user, processed ephemerally, optional (users can turn it off), purpose: **Analytics**.
- Is all user data encrypted in transit? → **Yes**
- Do you provide a way for users to request deletion? → Not applicable: no data is collected.

**Permission declarations** Play will ask for:

1. **QUERY_ALL_PACKAGES**: choose *Antivirus / security* and paste:
   > The app is an antivirus and security scanner. It needs to see all installed apps to scan each one for malware, warn about apps from unknown sources, and show which apps have sensitive permissions (Privacy Check). The list is processed only on the device.

2. **All files access (MANAGE_EXTERNAL_STORAGE)**: choose *Anti-virus* and paste:
   > The app scans files on shared storage for known malware (signature/hash matching) and helps users delete junk files. It cannot do this with the Storage Access Framework, because malware can be placed in any folder. Files are processed on the device and never uploaded. A disclosure explains this before the permission is requested.

3. **Foreground service (special use)**:
   > A floating FPS/performance meter that stays on screen over games while the user plays. It starts only when the user turns it on and shows an ongoing notification. Video: show turning on Performance → Floating FPS meter.

4. **Usage access (PACKAGE_USAGE_STATS)**: used only for the Screen Time feature, after the user grants it in Settings.

## 6. Build and upload

1. Push to `main`. GitHub builds both files.
2. Download `Heros-play.aab` from the newest **Release**.
3. Play Console → Testing → **Closed testing** → Create release → upload the `.aab`.
4. Release notes: "First release."
5. Add 12+ testers, wait 14 days, then **Production → Create release** with the same or a newer bundle.

## 7. Play version vs GitHub version

The `play` build automatically:
- shows **Safe DNS** (Quad9 malware blocking) instead of the AdGuard ad blocker, because Play doesn't allow apps that block other apps' ads;
- hides the silent APK installer.

The GitHub APK keeps everything.

## 8. Common rejection reasons and fixes

- **"Misleading claims"**: don't promise "100% protection". The listing above is worded safely.
- **Permissions**: if a declaration is rejected, reply with the text from step 5 and a short screen recording of the feature.
- **Target API**: the app targets Android 16 (API 36), which Play requires.
