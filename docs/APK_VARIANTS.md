# Switchly APK variants
Switchly currently uses one Android app module with product flavors for service/payment behavior.

| Flavor | Firebase | Google Sign-In | Play Billing | Scanner model | External/direct payment | Redeem codes | Intended use |
| --- | --- | --- | --- | --- | --- | --- | --- |
| `full` | Yes | Yes | Yes | Play Services-backed ML Kit | No | Hidden | Google Play/official full build |
| `firebaseEmail` | Yes | No | No | Play Services-backed ML Kit | Yes | Online Switchly redeem codes | Direct/Firebase build |
| `offline` | No | No | No | Bundled ML Kit model | No | Optional private local allowlist | Offline/file-backup-only build |

The `offline` flavor bundles the ML Kit barcode/QR scanning model in the APK so scanning works without Google Play Services. The `full` and `firebaseEmail` flavors keep the smaller Play Services-backed scanner artifact.

Public/offline validation without Firebase or signing secrets:
```bash
./gradlew :app:public-release-apk
```

Official maintainer validation and packaging of all published flavors:
```bash
./gradlew :app:release-apk
```

The official task runs release lint for every flavor and requires private Firebase and signing inputs. The public task labels unsigned output explicitly. It does not include any offline Premium codes unless a private allowlist is supplied.

The `full` AAB is the Play Store artifact. Custom Premium redeem flows should stay hidden there so Google Play Billing remains the Premium purchase/restore path.
