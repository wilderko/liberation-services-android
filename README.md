# Liberation.Services Android App

Official open-source Android client for **[Liberation.Services](https://liberation.services)** — pay Paraguayan merchant QR codes with Bitcoin Lightning and manage your Liberation.Services orders, bills, and taxes directly from your phone.

## Features

- **Pay Paraguay QR with Bitcoin Lightning (3.90% fee):**
  - Live camera QR scanner (CameraX + pure-Java ZXing — **zero Google Play Services**, GrapheneOS / CalyxOS ready) with flashlight toggle.
  - Gallery QR screenshot import and manual EMVCo QR paste.
  - Supports Paraguayan EMVCo payment QR codes (Bancard / Infonet, SIPAP, Bepsa / Dinelco, and local Paraguayan banks) — both dynamic (fixed amount) and static (custom PYG amount).
  - Instant BOLT11 Lightning invoice QR, 1-tap `lightning:` wallet launch, clipboard copy, 2-second live settlement polling, and bank payment receipt display.
- **Activity & Receipts:** View history and receipts for QR payments, service orders, Personal Paraguay bill payments, and SET/DNIT tax payments.
- **Services Catalog:** Browse Liberation.Services banking, residency, hotel, and Paraguay utility services.
- **Privacy & Security First:**
  - Zero trackers, zero ads, zero Google Play Services.
  - Only two permissions: `INTERNET` and `CAMERA`.
  - HTTPS-only (`cleartextTrafficPermitted="false"`), `allowBackup="false"`.
  - API bearer token encrypted with AES-256-GCM inside **Android Keystore**.
  - Full **Passkey (WebAuthn)** support (native Android 14+ Credential Manager with zero Google Play Services + PKCE browser fallback for hardware security keys) and TOTP two-factor authentication (2FA).

## Download

- **[GitHub Releases](https://github.com/wilderko/liberation-services-android/releases)**
- **[Zapstore](https://zapstore.dev/apps/services.liberation.app)**

## Build from Source

Requires JDK 17+ and Android SDK (API 35):

```bash
./gradlew testDebugUnitTest assembleRelease
```

## License

MIT License — see [LICENSE](LICENSE).
