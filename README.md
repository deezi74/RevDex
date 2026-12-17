# RevDex

Point your phone at a car, scan it, and keep it in a virtual garage with its own service history.
An original, fan-made Android app inspired by the car-scanner phone app idea in open-world games.
Not affiliated with Rockstar Games; no game names, logos or art are used.

## Features

| Area | What it does |
|---|---|
| **Vehicle type, offline** | On-device EfficientNet-Lite0 (ImageNet, Apache 2.0) names the kind of vehicle: car, pickup, SUV, minivan, ambulance, police vehicle, fire truck, bus, box truck, tow truck, semi, RV, taxi, limo, sports car and more. |
| **Car scan** | Live camera with a glowing outline around the detected vehicle and a segmented scan bar. Identifies make/model by reading badges on-device (ML Kit OCR + 300-model dictionary), with an honest confidence score. Optional AI photo ID with your own key (Claude, OpenAI or Gemini). |
| **VIN scan** | Reads VIN barcodes (Code 39/128, PDF417, Data Matrix, QR) and printed VINs, validates the check digit, decodes year/make/model/trim/engine/drive with NHTSA vPIC (free, no key). Or type it. |
| **Garages** | Any number of garages: *My cars* (maintenance tracking), *Spotted* (cars you scanned), *Dream cars*. Photos, VIN, plate, specs, notes. |
| **History (your own Carfax)** | Odometer log, every service with cost/shop/notes, total spent, average miles per month, PDF history report you can share. |
| **Maintenance & reminders** | Oil, tire rotation, filters, brakes, fluids, plugs, battery, wipers, alignment, inspection, insurance. Due by miles *or* months; mileage is estimated forward from your driving pace. Daily check posts notifications for due-soon / overdue items. Health score per car. |
| **Recalls** | NHTSA recalls for the year/make/model, plus a one-tap link to check open recalls for your exact VIN on nhtsa.gov. |

### What scanning can and can't identify

- **Exact:** VIN scan/typing → year, make, model, trim, engine, drive (U.S.-market vehicles; vPIC coverage for others varies).
- **Good, offline:** badge reading → make + model when a model badge is readable (best from behind, ~1–4 m, decent light). Everyday-word models (Pilot, Edge, Escape…) require the make badge too, to avoid false hits. No year/trim.
- **Estimate, online:** AI photo ID (Gemini has a free tier; Claude/OpenAI bill per lookup). Put a key in Settings, or build one in with the repo secrets `REVDEX_AI_KEY` + `REVDEX_AI_PROVIDER` (`GEMINI`, `CLAUDE` or `OPENAI`) for your own copy; a key built into an APK can be extracted, so don't share that APK. → make, model, year range, body, color, with the model's own confidence.
- **Not possible from a photo:** exact year/trim/engine without the VIN; logo-only recognition offline (there is no openly licensed on-device make/model classifier).

## Directory structure

```
RevDex/
├── .github/workflows/build.yml   # CI: unit tests + signed release APK → apk-builds branch
├── core/                          # plain Kotlin/JVM, unit-tested
│   └── src/main/kotlin/com/deezi/revdex/core/
│       ├── Vin.kt          # check digit, OCR clean-up, barcode payloads, model year
│       ├── Badges.kt       # badge text → make/model, multi-frame voting
│       ├── Maintenance.kt  # service types, due-by-miles/months, mileage pace, health
│       ├── Nhtsa.kt        # vPIC decode, recalls, models
│       ├── AiIdentify.kt   # optional Claude (Anthropic Java SDK) / OpenAI / Gemini photo ID
│       └── Http.kt
├── app/                           # Android (Kotlin, Jetpack Compose, Room, CameraX, ML Kit, WorkManager)
│   └── src/main/java/com/deezi/revdex/
│       ├── scan/CarAnalyzer.kt     # ML Kit object detection + labeling + OCR + barcodes
│       ├── ui/ScanScreen.kt        # camera, outline effect, scan bar, results
│       ├── ui/{Home,Garage,Vehicle,EditScreens,Settings}Screen.kt
│       ├── data/                   # Room entities, DAO, repo
│       ├── work/ReminderWorker.kt  # daily due check + notifications
│       └── report/Report.kt        # PDF history report
└── gradlew, settings.gradle.kts, build.gradle.kts
```

## Install the APK

Download `RevDex.apk` from the `apk-builds` branch (or the latest **Build APK** run's artifact).

- **Android (Xiaomi/HyperOS and others):** open the APK → allow *Install unknown apps* for your browser/file manager → Install. On Xiaomi, also set RevDex → *Autostart: on* and *Battery saver: No restrictions* so reminders run.
- **ADB from Linux / Windows / Chromebook:** `adb install -r RevDex.apk`
  (Linux: `sudo apt install android-tools-adb`; Windows: Android platform-tools zip; Chromebook: enable Linux, `sudo apt install adb`, enable ADB debugging in Settings → Linux → Develop Android apps.)

The app targets Android 8.0+ (API 26), arm64 and x86_64.

## Build it yourself

Requires JDK 17 and the Android SDK (API 35).

```bash
# Linux / macOS / Chromebook (Crostini) / Termux with an Android SDK set up
./gradlew :core:test :app:assembleRelease
# Windows
gradlew.bat :core:test :app:assembleRelease
```

The APK lands in `app/build/outputs/apk/release/app-release.apk`. It is signed with the committed
`app/debug.keystore` (public test key) so updates install over each other; use your own key before publishing.

Core logic only (no Android SDK needed): `./gradlew :core:test` from a checkout whose settings include only `:core`.

## Privacy

Garages, photos and history stay on the phone (Room database, app storage). Network calls: NHTSA (VIN decode, recalls), and only if you turn it on, the AI provider you choose, which receives one photo per lookup. API keys are stored encrypted (Android Keystore).

## Ideas for later

- On-device make/model classifier (needs a dataset with a license that allows it)
- Fuel log and MPG, document storage (registration, insurance cards), Google Drive backup
- Plate OCR, trade-in value estimates, a 3D card view of each car, achievements for spotted cars
