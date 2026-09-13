# Switchly APK variants
Switchly uses one Android app module with product flavors that separate Firebase/account behavior from Premium/payment behavior.

## Flavor matrix
| Flavor | Firebase | Google sign-in | Play Billing | Scanner model | External/direct Premium | Redeem codes | Intended use |
| --- | --- | --- | --- | --- | --- | --- | --- |
| `full` | Yes | Yes | No | Play Services-backed ML Kit | Yes | Hidden | Direct Google + Firebase APK |
| `firebaseEmail` | Yes | No | No | Play Services-backed ML Kit | Yes | Online Switchly codes | Direct Firebase email/password APK |
| `offline` | No | No | No | Bundled ML Kit | No | Optional private local allowlist | Offline/file-backup-only APK |
| `playStore` | Yes | Yes | Yes | Play Services-backed ML Kit | No | Hidden | Google Play Store AAB |

The Play Store artifact must not expose external checkout or custom redeem-code UI. Direct APKs must not launch Play Billing simply because Google sign-in or Firebase is available.

## Scanner model
`offline` bundles the ML Kit barcode/QR model so scanning can work without Google Play Services. `full`, `firebaseEmail`, and `playStore` use the smaller Play Services-backed scanner artifact.

## Common build commands
Public/offline validation without Firebase or signing secrets:
```bash
./gradlew :app:public-release-apk
```

Official maintainer packaging:
```bash
./gradlew :app:release-apk
```

Individual release artifacts:
```bash
./gradlew :app:assembleFullRelease
./gradlew :app:assembleFirebaseEmailRelease
./gradlew :app:assembleOfflineRelease
./gradlew :app:bundlePlayStoreRelease
```

Run lint separately before packaging:
```bash
./gradlew clean lint
```

## Private configuration
The official Firebase-enabled variants require the maintainer's Firebase/signing inputs. The public offline build must remain buildable without those files.

Offline Premium codes are not part of a normal public build. They exist only when a private `SWITCHLY_OFFLINE_REDEEM_CODE_ALLOWLIST` is supplied at build time.
