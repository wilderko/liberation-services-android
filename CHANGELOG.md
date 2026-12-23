# Changelog

All notable changes to the Liberation.Services Android app are documented here.

## [1.4.0] - 2026-12-23

### Improved
- **Faster QR settlement feedback:** immediately refreshes payment status on returning from your Lightning or Zcash wallet (`ON_RESUME`) and polls every 1s during active bank settlement (~8–12s with backend pre-warming).
- **Much more reliable QR gallery & camera scanning (`QrCodec`, `QrCameraScanner`):** multi-pass ARGB decoder with quiet-zone padding, high-contrast `min(R,G,B)` monochrome projection for colored Paraguayan bank/wallet QRs (blue, green, orange, red), `GlobalHistogramBinarizer` + inverted fallback, banner/screenshot region crops, and accurate camera YUV `rowStride` cropping.

## [1.3.0] - 2026-12-21

### Added
- Native **Zcash (ZEC)** support for paying Paraguayan QR codes alongside Bitcoin Lightning (3.90% fee): live ZEC/EUR quote, shielded Unified Address (`u1...`) QR code, 1-tap **Open Zcash Wallet** (`zcash:` URI), copy ZEC address/amount buttons, and instant mempool transaction detection notice while waiting for 1-block confirmation.

## [1.2.0] - 2026-12-21

### Added
- Live **sequential payment queue** status during Paraguayan QR settlement: displays your live queue position (e.g. `#2 • 1 ahead` or `Processing now`), animated progress bar, estimated time remaining (ETA), and settlement stage.
- Pre-payment queue notice on the Lightning invoice screen whenever other client payments are currently ahead in the sequential queue.

## [1.1.0] - 2026-12-20

### Added
- Native **Passkey (WebAuthn)** sign-in via AndroidX Credential Manager (`androidx.credentials`, zero Google Play Services — works on GrapheneOS with Bitwarden, KeePassDX, Proton Pass, 1Password, and Android 14+ passkey providers), supporting both 1-tap passwordless sign-in and Passkey 2FA.
- **Sign in via Browser (PKCE)** fallback (`liberationservices://auth-callback`) for hardware FIDO2 security keys (YubiKey USB/NFC), browser-stored passkeys, and email sign-in codes, with encrypted Android Keystore PKCE state persistence.

## [1.0.0] - 2026-12-20

### Added
- Native Kotlin + Jetpack Compose Android client for `https://liberation.services/api/v1/`.
- Paraguayan EMVCo QR code payment flow funded via Bitcoin Lightning (3.90% service fee) with live CameraX + ZXing QR scanner (zero Google Play Services / GrapheneOS ready), flashlight toggle, Gallery QR import, manual EMVCo paste, 1-tap `lightning:` wallet launch, live 2-second settlement polling, and instant payment receipts.
- Activity & Receipts tab showing QR payments, service orders, Personal Paraguay bill payments, and SET/DNIT tax payments.
- Full Liberation.Services catalog and Account tab with TOTP two-factor authentication (2FA) and Android Keystore AES-256-GCM encrypted token storage.
