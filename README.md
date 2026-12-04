<div align="center">

# Amperly

**An unofficial, privacy-first Android companion for Renault electric cars.**

Designed and built with [Claude Code](https://claude.com/claude-code).

![Android](https://img.shields.io/badge/Android-8.0%2B-3DDC84?logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-2.0-7F52FF?logo=kotlin&logoColor=white)
![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?logo=jetpackcompose&logoColor=white)
![Version](https://img.shields.io/badge/version-1.2-3DDC97)
![License](https://img.shields.io/badge/license-MIT-lightgrey)
![Tested target](https://img.shields.io/badge/target-Megane%20E--Tech-FFCC33)
<br/>
[![CodeQL](https://github.com/mattygazzo/Amperly/actions/workflows/codeql.yml/badge.svg)](https://github.com/mattygazzo/Amperly/actions/workflows/codeql.yml)
[![Dependency submission](https://github.com/mattygazzo/Amperly/actions/workflows/dependencies.yml/badge.svg)](https://github.com/mattygazzo/Amperly/actions/workflows/dependencies.yml)
![Dependabot](https://img.shields.io/badge/Dependabot-enabled-025E8C?logo=dependabot&logoColor=white)
![No trackers](https://img.shields.io/badge/trackers-none-3DDC97?logo=shieldsdotio&logoColor=white)
![Network](https://img.shields.io/badge/network-Renault%20servers%20only-3DDC97)
[![Claude Code](https://img.shields.io/badge/built%20with-Claude%20Code-D97757?logo=claude&logoColor=white)](https://claude.com/claude-code)

</div>

---

Amperly shows your car's battery, charging and climate status and lets you control it, without sending your MY Renault credentials or your data to anyone but Renault. It has no backend, no analytics and no ads: the app talks directly to Renault's own servers and refuses any other connection.

Developed against the **Renault Megane E-Tech**; other Renault EVs work with model-dependent features, see [Compatibility](#compatibility).

> ⚠️ **Unofficial project.** Amperly is not affiliated with, endorsed, sponsored or supported by Renault Group or any of its brands. It uses the same unofficial connected-car API as the MY Renault app, which Renault may change or block at any time. Use it at your own risk; see [Legal](#legal).

<p align="center">
  <img src="docs/screenshots/car.png" width="220" alt="Car dashboard" />
  <img src="docs/screenshots/charging.png" width="220" alt="Charging settings" />
  <img src="docs/screenshots/climate.png" width="220" alt="Climate" />
</p>
<p align="center">
  <img src="docs/screenshots/history.png" width="220" alt="Charge history" />
  <img src="docs/screenshots/settings.png" width="220" alt="Settings" />
  <img src="docs/screenshots/about.png" width="220" alt="About, disclaimer and licenses" />
</p>
<p align="center">
  <img src="docs/screenshots/widget.png" width="300" alt="Home-screen widget" />
</p>

<sub>Screenshots taken in demo mode with simulated data.</sub>

## Features

### Car
- Battery level with the charge limit marked on the gauge, estimated range, available energy, battery temperature
- Live charging status: power, time left, plugged/unplugged, waiting for schedule
- Start and stop charging
- Car position: open it in any maps app or ask the car for a fresh position
- Flash lights and sound the horn (with confirmation)
- Odometer

### Charging
- **Charge limit** (55–100%) and **minimum level** charged immediately when plugged in (15–45%)
- Charge mode: charge now / scheduled
- Up to **5 weekly charge programs** with days, start and end time

### Climate
- Start and stop pre-conditioning at a chosen temperature (16–26 °C)
- Start at a set time (once)
- Up to **5 weekly climate programs**

### History
- Charge sessions over the last 30 days, 90 days or year: start/end level, energy, duration, power
- Totals for the period

### Widget and notifications
- Home-screen widget: level, range, progress bar, charging status, charge limit, outside temperature, refresh button
- Background checks every 15 min – 2 h (WorkManager, network-constrained), or **Off**: then the app never contacts the car in the background and data is refreshed only when you ask (opening the app, pull to refresh, or the ↻ button on the widget)
- Notifications: charging finished/stopped, charging started, low battery (adjustable threshold); they need background checks to be on

### Account
- Sign in with your MY Renault e-mail and password
- Supports Renault's **e-mail two-factor authentication**; the phone is remembered afterwards
- Optional automatic re-login (password stored encrypted on the device)
- Multiple vehicles on one account
- **Demo mode** to try everything without an account

## Compatibility

Renault exposes different endpoints for different models, so what works depends on your car. The table below reflects what Amperly implements today, cross-checked against the per-model endpoint table of the open-source [renault-api](https://github.com/hacf-fr/renault-api) project.

> Amperly is developed for the **Megane E-Tech**. No model has been verified on a real car yet: treat every row as expected behaviour, not a guarantee. Reports are welcome.

✅ supported · ⚠️ partial / experimental · ❌ not available

| Model (Renault code) | Battery & range | Location | Climate | Start charge | Stop charge | Charge limit | Charge programs |
|---|:-:|:-:|:-:|:-:|:-:|:-:|:-:|
| **Megane E-Tech** (`XCB1VE`) | ✅ | ✅ | ✅ | ✅ | ⚠️ ¹ | ✅ | ✅ |
| Zoe phase 2 (`X102VE`) | ✅ | ✅ | ✅ | ✅ | ❌ ² | ❌ | ✅ |
| Zoe phase 1 (`X101VE`) | ⚠️ ³ | ❌ | ✅ | ✅ | ✅ | ❌ | ✅ |
| Twingo III Z.E. (`X071VE`) | ✅ | ✅ | ⚠️ ⁴ | ❌ ² | ❌ | ❌ | ✅ |
| Renault 5 E-Tech (`R5E1VE`) | ✅ | ✅ | ⚠️ ⁴ | ❌ ² | ❌ | ✅ | ❌ |
| Renault 4 E-Tech (`A4E1VE`) | ✅ | ✅ | ✅ | ❌ ² | ❌ | ✅ | ❌ |
| Alpine A290 (`A5E1AE`) | ✅ | ✅ | ✅ | ❌ ² | ❌ | ✅ | ❌ |
| Scenic E-Tech (`XCB1SE`) | ✅ | ✅ | ✅ | ❌ ² | ❌ | ✅ | ❌ |
| Master E-Tech (`XDD1VE`) | ✅ | ✅ | ✅ | ❌ ² | ❌ | ✅ | ❌ |
| Twingo E-Tech 2026 (`TWE1VE`) | ✅ | ✅ | ✅ | ⚠️ | ⚠️ | ✅ | ❌ |
| Dacia Spring (`XBG1VE`) | ✅ | ✅ | ⚠️ ⁴ | ❌ ² | ❌ ² | ❌ | ❌ |
| Dacia Spring MY25 (`XBG2VE`) | ✅ | ✅ | ⚠️ ⁴ | ❌ ² | ❌ | ✅ | ❌ |
| Hybrids and petrol models (Captur, Arkana, Austral, Rafale, Clio, Espace, Symbioz…) | ❌ | ✅ | ❌ | ❌ | ❌ | ❌ | ❌ |

1. Renault does not officially support stopping a charge on the Megane E-Tech; Amperly sends the *pause* command, which the car may refuse.
2. The model uses a different charge-control endpoint (*kcm* start, *pause/resume* or *ev/settings*) that Amperly does not implement for it yet.
3. Zoe phase 1 reports charging power in watts instead of kilowatts, so the power shown is wrong.
4. Starting the climate works; stopping it uses a variant Amperly only sends to the Megane E-Tech and Alpine A290, so *Stop* may fail.

Charge history availability varies by model and is shown when Renault provides it. Models not listed fall back to the generic endpoints and may work partially.

## Privacy and security

This is the reason the app exists.

| | |
|---|---|
| **Servers contacted** | Only `accounts.eu1.gigya.com` (Renault's login provider, SAP Customer Data Cloud) and `api-wired-prod-1-euw1.wrd-aws.com` (Renault's Kamereon connected-car API) |
| **Other hosts** | Blocked in code: an OkHttp interceptor (`HostGuard` in [`RenaultClient.kt`](app/src/main/java/com/amperly/app/data/RenaultClient.kt)) rejects any request that is not HTTPS to one of those two hosts |
| **Transport** | HTTPS only, system certificate authorities only (user-installed CAs are not trusted), no redirects followed |
| **Storage** | Login token, short-lived JWT, settings and (optionally) the password live in `EncryptedSharedPreferences` (AES-256-GCM, key in the Android Keystore) |
| **Backups** | Disabled (`allowBackup=false` plus data-extraction rules excluding everything) |
| **Third-party SDKs** | None that phone home: no analytics, crash reporting, ads or tracking. Dependencies are AndroidX, Jetpack Compose, OkHttp and kotlinx.serialization |
| **Sign out** | Deletes all stored credentials and car data |

Automated checks and the full security notes are in [SECURITY.md](SECURITY.md).

The API keys in the source are the **public** keys shipped inside Renault's own app (they are also published in the open-source `renault-api` library). They identify the app to Renault, not you.

## How it works

```
Amperly ──► Gigya (accounts.eu1.gigya.com)
               accounts.login            → login token
               accounts.getAccountInfo   → person id
               accounts.getJWT           → 15-minute JWT
               accounts.tfa.*            → e-mail 2FA when required

Amperly ──► Kamereon (api-wired-prod-1-euw1.wrd-aws.com)
               /commerce/v1/persons/{id}               → MY Renault account
               /commerce/v1/accounts/{id}/vehicles     → vehicles
               …/kamereon/kca/car-adapter/…            → battery, cockpit, location, HVAC, charges, schedules, actions
               …/kamereon/kcm/v1/vehicles/{vin}/…      → charge levels, charge start/pause (newer models)
```

Some endpoints differ by model. The Megane E-Tech (`XCB1VE`) uses the newer *kcm* API for charge start, charge pause and charge schedules; other models use the classic *kca* endpoints. Schedule times are stored by Renault in UTC per weekday; Amperly converts them to and from local time, shifting the weekday when needed.

### Known limitations
- Car data is only as fresh as the last time the car reported to Renault; the app always shows when that was.
- Stopping a charge is not officially supported on the Megane E-Tech; Amperly sends the *pause* command, which the car may refuse.
- Background notifications rely on polling (no push), so they can be delayed by up to the chosen interval plus Android's battery optimisations.
- Only the EU Renault servers are configured.

## Project structure

```
app/src/main/java/com/amperly/app/
├── MainActivity.kt            entry point, notification permission
├── Background.kt              Application, WorkManager sync, notifications, widget
├── data/
│   ├── RenaultClient.kt       Gigya + Kamereon HTTP client, host allow-list
│   ├── Repository.kt          session/JWT handling, status, commands, demo mode
│   ├── Schedules.kt           weekly programs, UTC ↔ local conversion
│   ├── Store.kt               encrypted storage
│   ├── Models.kt              API models
│   └── Format.kt              formatting helpers
└── ui/
    ├── App.kt                 theme, navigation, shared components
    ├── MainViewModel.kt
    └── screens/               Login, Home, Charging, Climate, History, Settings
```

## Building

Requirements: JDK 17, Android SDK with platform 36.

```bash
./gradlew assembleDebug      # debug APK
./gradlew assembleRelease    # minified release APK
```

The release build is signed with `keystore/amperly.jks` when `keystore/keystore.properties` exists (both are git-ignored); otherwise it falls back to the debug key, so a fresh clone builds out of the box.

- Min SDK 26 (Android 8.0), target SDK 35
- Kotlin 2.0, Jetpack Compose (Material 3)

## Legal

### Disclaimer
Amperly is an independent, non-commercial hobby project. It is **not affiliated with, endorsed, sponsored or supported by Renault SAS, Renault Group, Dacia, Alpine or any of their subsidiaries**, nor by SAP (Gigya).

The app relies on Renault's **unofficial and undocumented** connected-car API. Renault may change, restrict or discontinue it at any time, which can make some or all features stop working without notice. Using a third-party client may not be permitted by the terms of service of your MY Renault account: it is your responsibility to check them and decide whether to use this app.

Amperly can send **remote commands** to your vehicle (start/stop charging, charge limits and schedules, climate, horn and lights). These commands go through Renault's servers and may fail, be delayed or be executed differently than expected. Always verify the actual state of your car, and do not rely on this app for anything safety-critical.

The software is provided **"as is", without warranty of any kind**, as stated in the [MIT License](LICENSE). To the maximum extent permitted by applicable law, the authors and contributors are **not liable** for any damage, cost or loss arising from its use, including but not limited to damage to the vehicle or its battery, charging costs, a blocked or suspended account, or data loss.

### Trademarks
Renault, MY Renault, Megane E-Tech, Zoe, Twingo, Scenic, Master, Renault 4, Renault 5, Dacia, Spring, Alpine and A290 are trademarks of Renault SAS or their respective owners. Gigya is a trademark of SAP SE. They are used here only to describe compatibility (nominative use); no logo or brand asset of these companies is included in this project. Android is a trademark of Google LLC.

### Privacy
Amperly has no server and collects no data. Your credentials and car data are exchanged only between your phone and Renault's servers and are stored only on your phone, encrypted (see [Privacy and security](#privacy-and-security)). Renault's own privacy policy applies to the data you exchange with its services.

### License
Amperly is released under the [MIT License](LICENSE). It bundles open-source libraries under the Apache License 2.0; see [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md). Screenshots show simulated demo data.

## Credits

Endpoint and payload knowledge comes from the excellent open-source [**renault-api**](https://github.com/hacf-fr/renault-api) project (MIT License), whose per-model endpoint table was the reference for this app. No code was copied; Amperly is an independent Kotlin implementation.
