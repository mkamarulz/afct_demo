# TransitPass AFC

Multi-user **Automatic Fare Collection (AFC)** classroom demonstration app targeting **Android 16 (API 36)** built with **Kotlin**, **Jetpack Compose**, **Material 3**, **CameraX + ML Kit**, **Android NFC HCE (`HostApduService`) / Reader Mode**, and **Room**.

## Roles & Modules

1. **Passenger**
   - Switch between pre-seeded demo accounts (`Maya Lin`, `Arjun Patel`, `Elena Rostova`)
   - View e-wallet balance, active trip status, and top-up presets (`+$5`, `+$10`, `+$20`)
   - Generate time-limited, HMAC-SHA256 signed dynamic **QR passes** with live countdown and classroom fault toggles (**Expired** / **Tampered Signature**)
   - Present contactless **NFC HCE smartcard** (`AID: F05452414E534954`) or trigger **Virtual NFC Tap**
2. **Transit Validator (Gate Inspector)**
   - Select any station across Zones 1–4 (`Z1-UNI` through `Z4-AIR`)
   - Scan passenger QR codes in real time using **CameraX + ML Kit** or test with **Scan Active Pass**
   - Read HCE phones, NDEF tags, or NFC UIDs using **`NfcAdapter.enableReaderMode`**
   - Instant **GATE OPEN** / **GATE DENIED** feedback with replay-nonce protection and Tap-In / Tap-Out fare calculation
3. **System / Fleet Admin**
   - Switch tariff modes (**Flat Fare**, **Zone-Based**, **Per-Stop Tier**) and tune fare parameters
   - Monitor revenue, approved boardings, denials, and in-transit riders
   - Filter system-wide transaction logs and reset/re-seed demo accounts

---

## Direct APK Downloads

Installable Android APKs (signed with the project debug key for classroom sideloading) are included in `releases/`:
- **Full Multi-Role (Passenger + Validator + Admin):** [`releases/TransitPass-AFC-v1.0.0.apk`](releases/TransitPass-AFC-v1.0.0.apk) (`releases/TransitPass-AFC-v1.0.0.apk.sha256`)
- **Passenger-Only Edition (Student Phone):** [`releases/TransitPass-AFC-passenger-v1.0.0.apk`](releases/TransitPass-AFC-passenger-v1.0.0.apk) (`releases/TransitPass-AFC-passenger-v1.0.0.apk.sha256`)
- **Validator-Only Edition (Gate Terminal Phone):** [`releases/TransitPass-AFC-validator-v1.0.0.apk`](releases/TransitPass-AFC-validator-v1.0.0.apk) (`releases/TransitPass-AFC-validator-v1.0.0.apk.sha256`)

To install on an Android device:
1. Download the desired `.apk` from GitHub (`TransitPass-AFC-passenger-v1.0.0.apk` for passenger devices, `TransitPass-AFC-validator-v1.0.0.apk` for gate validator devices, or `TransitPass-AFC-v1.0.0.apk` for full multi-role demos).
2. Open the `.apk` file on your Android phone and allow installation from your browser/files app if prompted.

---

## GitHub Integration & Automated APK Releases

This repository includes two GitHub Actions workflows in `.github/workflows/`:

1. **Continuous Integration (`.github/workflows/android-ci.yml`)**
   - Runs on every push and pull request to `main` / `master`.
   - Executes unit tests (`AfcCryptoEngineTest`) and builds `app-debug.apk` as a downloadable workflow artifact.
2. **Release APK Builder (`.github/workflows/android-release.yml`)**
   - Runs automatically when you push a version tag (e.g., `v1.0.0`) or manually via **Actions -> Release APK to GitHub -> Run workflow**.
   - Publishes a **GitHub Release** with attached `.apk` files:
     - Always attaches `TransitPass-AFC-<tag>-debug.apk` (ready to sideload on classroom devices).
     - When signing secrets are configured, also builds and attaches a signed `TransitPass-AFC-<tag>-release.apk`.

### Publishing to GitHub from AI Studio

1. Open the **Settings** menu in AI Studio and select **Push to GitHub** (or export as ZIP and push to your repository).
2. In your GitHub repository, open the **Actions** tab:
   - Run **Release APK to GitHub** manually with tag `v1.0.0`, or push a git tag:
     ```bash
     git tag v1.0.0
     git push origin v1.0.0
     ```
3. Download the `.apk` directly from the repository's **Releases** page.

### Optional: Signing Release APKs in GitHub Actions

To produce a signed `TransitPass-AFC-<tag>-release.apk` in GitHub Releases, generate a release keystore locally and add three repository secrets under **Settings -> Secrets and variables -> Actions**:

1. Generate an upload keystore:
   ```bash
   keytool -genkeypair -v -keystore my-upload-key.jks -keyalg RSA -keysize 2048 -validity 10000 -alias upload
   base64 -w 0 my-upload-key.jks
   ```
2. Add these GitHub Actions Secrets:
   - `RELEASE_KEYSTORE_BASE64`: Base64 output of `my-upload-key.jks`
   - `STORE_PASSWORD`: Your keystore password
   - `KEY_PASSWORD`: Your `upload` key password

Never commit `.jks` keystores or `.env` secrets to Git.

---

## Local Build Commands

```bash
# Run AFC cryptographic & NDEF unit tests
./gradlew :app:testDebugUnitTest --tests "com.example.AfcCryptoEngineTest"

# Build installable Full Multi-Role debug APK (output: app/build/outputs/apk/debug/app-debug.apk)
./gradlew :app:assembleDebug

# Build installable Passenger-Only debug APK
./gradlew :app:assembleDebug -PpassengerOnly=true

# Build installable Validator-Only debug APK
./gradlew :app:assembleDebug -PvalidatorOnly=true

# Build signed release APK (requires KEYSTORE_PATH, STORE_PASSWORD, KEY_PASSWORD env vars)
./gradlew :app:assembleRelease
```
