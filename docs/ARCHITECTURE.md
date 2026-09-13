# Switchly architecture notes
Switchly is an Android app for profile-based blocking, schedules, in-app controls, and physical control methods. The codebase separates runtime enforcement from feature UI, persistence, platform integration, and Premium/account behavior.

## Main packages
| Package | Responsibility |
| --- | --- |
| `at.saltyy.switchly.blocking` | Accessibility, usage fallback, and blocking runtime |
| `at.saltyy.switchly.data.prefs` | Local stores for settings, profiles, schedules, diagnostics, and compatibility state |
| `at.saltyy.switchly.data.sync` | Cloud and local backup/restore |
| `at.saltyy.switchly.data.statistics` | Durable Room archive for counters, sessions, and Activity History |
| `at.saltyy.switchly.feature.*` | Screens and feature-specific UI |
| `at.saltyy.switchly.nfc` | NFC/deep-link command schema and tag handling |
| `at.saltyy.switchly.platform.receiver.*` | Android receivers/services for Wi-Fi, Bluetooth, location, schedules, and system events |
| `at.saltyy.switchly.premium` | Play Billing, external/direct payment, entitlement restore, and redeem handling |
| `at.saltyy.switchly.security` | App lock and related safety helpers |
| `at.saltyy.switchly.ui` | Shared UI behavior and app-level navigation |

## Protection state
`ProtectionStateProvider` is the canonical read-only view of the effective protection state. New UI or runtime code should prefer it over independently reconstructing base, temporary, emergency, and managed-device state from unrelated preferences.

Changes that weaken active protection should continue to pass through the established protection/change-gate logic. A guided UX destination is not permission to bypass those gates.

## Statistics persistence
Legacy `data.prefs` stores remain the low-latency compatibility cache used by blocking and UI code. `StatsPersistence` mirrors statistics into `switchly_statistics.db`, restores missing cache values when needed, and keeps structured app, website, screen-unlock, and Activity History data in Room.

Android `UsageEvents` is an import/repair source, not the durable history store. Imported sessions remain in Room after Android no longer exposes the original events.

Local JSON backups include a compressed Room snapshot. Cloud backups split the compressed statistics archive into chunk documents so the root Firestore backup document does not grow with long-term history.

Firestore access must therefore cover both:
```text
switchly_users/{uid}/backups/{backupId}
switchly_users/{uid}/backups/{backupId}/stats_chunks/{chunkId}
```

A full reset deletes preferences and app databases. Statistics-only deletion must also remove the compatibility preference keys so the persistence mirror can remove corresponding Room rows.

## Diagnostics
2.3.x adds local diagnostic stores for Billing, NFC, Accessibility work budgets, and general operational events. Support reports may expose these diagnostics, but should not include sensitive payload content unless explicitly required and safe.

Crashlytics context is intentionally metadata-oriented. Active profile identity is represented by a short one-way hash rather than profile content.

## Flavor boundaries
Runtime behavior is controlled by flavor-specific BuildConfig flags:
- `full` — direct Google + Firebase APK with external/direct Premium;
- `firebaseEmail` — Firebase email/password APK with external/direct Premium and online Switchly redeem codes;
- `offline` — no Firebase initialization or online purchase/restore; optional local redeem allowlist only when supplied privately;
- `playStore` — Google Play artifact with Play Billing only.

External checkout and custom redeem UI must remain disabled in the Google Play flavor.

## Guided prerequisite flows
When an action requires login, a permission, a control-mode change, or protection setup, feature code should use a direct guided path where safe instead of a dead-end Toast.

The preferred pattern is:
```text
requested action
→ explain missing prerequisite
→ open the exact setup/login destination
→ return to or resume the original action when safe
```

Never auto-enable a weaker control method or silently relax protection merely to complete the flow.

## Release-sensitive checks
Before release:
- run lint and fix all findings before packaging;
- validate every published flavor;
- verify Premium source labels and payment boundaries;
- test local and cloud backup/restore;
- test exported NFC/QR/barcode/deep-link actions with malformed input;
- verify active-protection management screens cannot reveal or create bypass payloads;
- test upgrades with App Lock/uninstall protection enabled on a real device.
