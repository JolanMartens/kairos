# Contributing to Switchly
Thanks for your interest in contributing to Switchly.

This repository contains the public release code. Development may continue in private test branches before release-ready changes are synchronized here.

Before starting a larger change, contact the maintainer so policy-sensitive and protection-sensitive work can stay coordinated.

## Repository scope
Switchly publishes multiple variants:
- `offline` — local/offline build without Firebase or online Premium restore;
- `firebaseEmail` — direct Firebase email/password build with external/direct Premium;
- `full` — direct Google + Firebase build with external/direct Premium;
- `playStore` — Google Play build with Play Billing only.

The public repository must remain able to build the offline variant without private Firebase/signing inputs.

## Getting started
1. Install a current stable Android Studio.
2. Use JDK 17.
3. Clone the repository.
4. Build the offline debug variant:
```bash
./gradlew :app:assembleOfflineDebug
```

For public/offline release validation:
```bash
./gradlew :app:public-release-apk
```

Unsigned public output is labeled explicitly so it cannot be mistaken for an official release artifact.

## Validation workflow
Run lint separately before packaging:
```bash
./gradlew clean lint
```

Fix lint findings first, then run the relevant build or release task. Do not hide lint failures behind a combined packaging task.

## Firebase and Google builds
Firebase/Google configuration is needed for account, cloud, Crashlytics, Maps, and configured Premium functionality.

Local setup:
1. create or use a Firebase project;
2. add an Android app with application ID `at.saltyy.switchly`;
3. download `google-services.json`;
4. place it in `app/google-services.json`, or point Gradle to an external file through local configuration.

Never commit:
- `google-services.json` when it contains project-private configuration not intended for the public repository;
- `signing.properties`;
- keystores or signing passwords;
- Stripe/Firebase backend secrets;
- API tokens or private keys;
- generated APK/AAB/build output unless a release workflow explicitly requires it.

Maintainer release packaging:
```bash
./gradlew :app:release-apk
```

## Translation rules
All user-facing text belongs in Android resources.

- keep English and German keys aligned where possible;
- use formatted string resources instead of concatenation;
- preserve the existing three-line section banner style in split string-resource files;
- update FAQ/help copy when behavior or setup changes materially.

## Policy- and protection-sensitive areas
Take extra care with:
- Accessibility disclosure and runtime behavior;
- Google Play Billing and Play Store flavor boundaries;
- external/direct payment links in non-Play builds;
- location, Wi-Fi, Bluetooth, exact alarms, and background execution;
- exported NFC/QR/barcode/deep-link entry points;
- backup/restore and Firestore rules;
- support/debug reports and diagnostics;
- App Lock, uninstall protection, Emergency Unlock, and control-mode changes.

For changes in these areas, test the affected flavor on a real device when practical.

Before changing navigation, dialogs, security-sensitive screens, or selection controls, read [`UI_CONVENTIONS.md`](./UI_CONVENTIONS.md). For vector assets, read [`DRAWABLE_CONVENTIONS.md`](./DRAWABLE_CONVENTIONS.md).

## Code and review guidelines
- Keep changes focused and reviewable.
- Prefer small, coherent commits over unrelated cleanup mixed into a functional change.
- Reuse existing helpers and patterns before adding screen-local alternatives.
- Keep file structure and naming aligned with the surrounding feature.
- Do not commit generated `build/` output.
- Do not weaken protection semantics just to simplify a UI flow.
- When a prerequisite is known, prefer a guided setup/login destination over a dead-end message.

## Naming
| Suffix | Intended responsibility |
| --- | --- |
| `*Activity`, `*Fragment` | Screen entry points |
| `*Adapter` | RecyclerView/list adapters |
| `*Store` | Key-value/local persisted state |
| `*Repository` | Grouped feature data access |
| `*Runtime` | Runtime/system integration |
| `*Mapper` | Model/UI mapping |
| `*Formatter` | Display formatting |
| `*Validator` | Validation and rule checks |

## Merge requests
Include:
- what changed and why;
- screenshots or recordings for visible UI changes;
- behavior notes for blocking, permissions, schedules, NFC/QR/barcode, Premium, profiles, or protection;
- the variants/devices you tested;
- any known limitations or follow-up work.
