# Changelog

All notable changes to the Liberation.Services Android app are documented here.

## [1.0.0] - 2026-12-20

### Added
- Native Kotlin + Jetpack Compose Android client for `https://liberation.services/api/v1/`.
- Paraguayan EMVCo QR code payment flow funded via Bitcoin Lightning (3.90% service fee) with live CameraX + ZXing QR scanner (zero Google Play Services / GrapheneOS ready), flashlight toggle, Gallery QR import, manual EMVCo paste, 1-tap `lightning:` wallet launch, live 2-second settlement polling, and instant payment receipts.
- Activity & Receipts tab showing QR payments, service orders, Personal Paraguay bill payments, and SET/DNIT tax payments.
- Full Liberation.Services catalog and Account tab with TOTP two-factor authentication (2FA) and Android Keystore AES-256-GCM encrypted token storage.
