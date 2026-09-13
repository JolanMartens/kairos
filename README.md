# Switchly
[Switchly](https://switchly.saltyy.at) is an Android app for profile-based app and website blocking, in-app surface controls, schedules, and physical control methods such as NFC, QR codes, and barcodes.

The project is designed around local-first protection, explicit control modes, and predictable recovery paths without hiding security-sensitive behavior behind implicit shortcuts.

## Repository layout
The Android source lives under:
```text
app/src/main/java/at/saltyy/switchly
```

Important project documentation lives under [`docs/`](./docs/).

Material icons are based on [Material Symbols](https://fonts.google.com/icons). See [`docs/DRAWABLE_CONVENTIONS.md`](./docs/DRAWABLE_CONVENTIONS.md) before adding or replacing vector assets.

## Requirements
| Requirement | Value |
| --- | --- |
| Minimum Android | Android 8.1/API 27 |
| `compileSdk` | 37 |
| `targetSdk` | 36 |
| Java | 17 |
| Android Gradle Plugin | 9.3.2 |
| Gradle wrapper | 9.7.1 |
| KSP | 2.3.11 |

`targetSdk 36` is intentional for Switchly 2.3.0. The app compiles against API 37 without opting into target-37 behavior changes before that migration is tested deliberately.

## Localization
All user-facing text belongs in Android string resources. Switchly currently maintains English and German resources, split across feature-specific `strings*.xml` files under:
```text
app/src/main/res/values/
app/src/main/res/values-de/
```

Guidelines:
- use `getString(R.string.some_key)` or `@string/some_key` instead of hard-coded UI text;
- use formatted resources instead of string concatenation;
- keep English and German keys aligned unless a resource is intentionally `translatable="false"`;
- treat Toasts, dialogs, notifications, content descriptions, empty states, and inline labels as user-facing text.

See [`docs/UI_CONVENTIONS.md`](./docs/UI_CONVENTIONS.md) for the broader UI/resource rules.

## Build variants
Switchly uses one Android app module with separate service/payment flavors.

| Variant | Gradle artifact | Account/backup behavior | Premium behavior |
| --- | --- | --- | --- |
| `full` | `fullRelease` APK | Google sign-in, Firebase email/password, Firebase cloud backup, file backup | External/direct checkout with Firebase entitlement restore |
| `firebaseEmail` | `firebaseEmailRelease` APK | Firebase email/password, Firebase cloud backup, file backup | External/direct checkout, Firebase entitlement restore, online Switchly redeem codes |
| `offline` | `offlineRelease` APK | File backup only; Firebase is not initialized | No online purchase/restore; optional private local redeem allowlist |
| `playStore` | `playStoreRelease` AAB | Google sign-in, Firebase email/password, Firebase cloud backup, file backup | Google Play Billing only |

The Google Play artifact intentionally keeps external checkout and custom redeem-code UI disabled. Direct-download builds must not depend on Google Play Billing merely because Firebase or Google sign-in is available.

See [`docs/APK_VARIANTS.md`](./docs/APK_VARIANTS.md) for the flavor boundaries and [`docs/EXTERNAL_PAYMENTS_STRIPE.md`](./docs/EXTERNAL_PAYMENTS_STRIPE.md) for direct-payment setup.

## Validation and release workflow
Run lint separately, fix every finding, then package the release. Release packaging intentionally does not rerun lint.
```bash
./gradlew clean lint
# Fix lint findings, then:
./gradlew :app:release-apk
```

Equivalent alias:
```bash
./gradlew :app:releaseApk
```

For a public/offline validation artifact without private Firebase/signing inputs:
```bash
./gradlew :app:public-release-apk
```

Without a release key, the public task labels the output as unsigned so it cannot be mistaken for an official artifact.

Individual release tasks:
```bash
./gradlew :app:assembleFullRelease
./gradlew :app:assembleFirebaseEmailRelease
./gradlew :app:assembleOfflineRelease
./gradlew :app:bundlePlayStoreRelease
```

Official release outputs are written to `dist/` with website-friendly names. Upload the Play Store AAB to Google Play Console and publish direct APKs through the website/download channel.

## Release signing and upgrade checks
The maintainer can verify that the previous direct-download APK uses the same signer as the configured release key:
```bash
./gradlew :app:checkSwitchlyUpgradeCompatibility \
  -PSWITCHLY_UPGRADE_BASE_APK=/path/to/previous-public.apk
```

If `SWITCHLY_UPGRADE_BASE_APK` is supplied to `release-apk`, the signer check runs automatically.

This check covers signing compatibility only. Before publishing, still perform a real on-device upgrade test with protection features enabled. Play Store upgrades must also be tested through a Play testing track.

## Firebase and Google services
Firebase is optional for the offline flavor. Official `full`, `firebaseEmail`, and `playStore` artifacts require Firebase configuration.

Place the Firebase config at:
```text
app/google-services.json
```
or point Gradle to an external file from `signing.properties`:
```properties
GOOGLE_SERVICES_JSON_PATH=/path/to/google-services.json
```

Google sign-in reads the Web client ID from `google-services.json` automatically. It can be overridden when needed:
```properties
GOOGLE_WEB_CLIENT_ID=your-web-client-id.apps.googleusercontent.com
```

Google Maps and release signing are also configured through private local properties:
```properties
MAPS_API_KEY=your-maps-api-key

SWITCHLY_RELEASE_STORE_FILE=/path/to/switchly-release.jks
SWITCHLY_RELEASE_STORE_PASSWORD=...
SWITCHLY_RELEASE_KEY_ALIAS=...
SWITCHLY_RELEASE_KEY_PASSWORD=...
```

These values can also be provided with Gradle properties or environment variables where supported.

Important flavor notes:
- `offline` skips Firebase initialization and online purchase/restore;
- `full` supports Google sign-in plus external/direct Premium checkout;
- `firebaseEmail` supports Firebase email/password, external/direct Premium, and online Switchly redeem codes;
- `playStore` uses Google Play Billing and keeps external Premium/redeem UI disabled;
- local file backup/restore remains available in every flavor;
- the offline APK bundles the barcode/QR scanner model so scanning can work without Google Play Services.

## Public links and contact configuration
Official builds can compile public website/contact values through `signing.properties`:
```properties
SWITCHLY_WEBSITE_URL=https://your-domain.example
SWITCHLY_DOWNLOADS_URL=https://your-domain.example/pages/download
SWITCHLY_DEV_EMAIL=support@example.com
```

These values are public and safe to compile into the app.

## External checkout configuration

Direct `full` and `firebaseEmail` builds can use hosted checkout endpoints:
```properties
SWITCHLY_EXTERNAL_PAYMENT_PROVIDER=stripe
SWITCHLY_EXTERNAL_CHECKOUT_URL=https://your-domain.example/pages/pay/checkout/
SWITCHLY_EXTERNAL_CUSTOMER_PORTAL_URL=https://your-domain.example/pages/pay/customer-portal/
```

Only public endpoint URLs belong in the APK. Stripe/Firebase secrets stay on the backend and must never be committed.

See [`docs/EXTERNAL_PAYMENTS_STRIPE.md`](./docs/EXTERNAL_PAYMENTS_STRIPE.md) for the entitlement model and backend requirements.

## Shrinking
Release builds use R8/minification and Android resource shrinking. Unused code and resources are therefore removed from release artifacts where the shrinker can prove that they are unreachable.

A quick offline release build is useful for local verification:
```bash
./gradlew :app:assembleOfflineRelease
```

## Versioning
Switchly follows `MAJOR.MINOR.PATCH` versioning.

| Type | Example | Meaning |
| --- | --- | --- |
| Patch | `2.3.1` | Bug fixes and small compatible changes |
| Minor | `2.4.0` | New backward-compatible features |
| Major | `3.0.0` | Potentially breaking product or compatibility changes |

## Contributing
Before starting a larger contribution, contact the maintainer at [andi@saltyy.at](mailto:andi@saltyy.at), especially for policy-sensitive or protection-sensitive areas.

Read these first:
- [`docs/CONTRIBUTING.md`](./docs/CONTRIBUTING.md)
- [`docs/ARCHITECTURE.md`](./docs/ARCHITECTURE.md)
- [`docs/UI_CONVENTIONS.md`](./docs/UI_CONVENTIONS.md)
- [`docs/DRAWABLE_CONVENTIONS.md`](./docs/DRAWABLE_CONVENTIONS.md)

## Useful commands
Run lint:
```bash
./gradlew clean lint
```

Inspect dependencies for a release variant:
```bash
./gradlew :app:dependencies --configuration fullReleaseRuntimeClasspath
```

---

## Maintainer
**Andi S.**
[https://saltyy.at](https://saltyy.at)

---

## License
Switchly is licensed under the **GNU General Public License v3.0**.

Distributed modifications must remain GPLv3-compatible. 
See [`docs/LICENSE`](./docs/LICENSE) and [`docs/NOTICE`](./docs/NOTICE).

---

**Made with ♥️ and 🍪 by saltyy**
