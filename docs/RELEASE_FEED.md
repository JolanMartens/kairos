# Switchly release feed integration
Switchly can enrich the Google Play update prompt with public metadata from:
```text
https://release.saltyy.at/data/releases.json
```

Google Play remains the source of truth for whether an update is available. The release feed is optional. If it cannot be reached, Switchly falls back to the generic update prompt and may reuse the last successfully cached feed response.

## Current timeline fields
The parser understands the existing release-site shape:
```json
{
  "date": "2026-08-17",
  "title": "Switchly",
  "subtitle": "Android App",
  "version": "2.2.5-beta",
  "desc": "Release description...",
  "type": "app"
}
```

Only entries that identify Switchly as an Android app release are considered.

## Optional richer fields
Future entries can include richer update metadata without breaking the public release site:
```json
{
  "version": "3.0.0",
  "versionCode": 300,
  "updateType": "major",
  "breaking": true,
  "highlights": [
    "New protection engine",
    "Updated setup flow",
    "Review compatibility changes before updating"
  ]
}
```

Field behavior:
- `versionCode` matches the exact Play target version without inferring it from SemVer;
- `updateType` can classify maintenance/patch/hotfix, feature/minor, or major releases;
- `breaking` is explicit and should be set only when users need to review compatibility or behavior changes;
- `highlights` contains concise bullets for the update dialog. Without it, Switchly derives a short preview from `desc`.

## Classification fallback
If `updateType` is absent, Switchly compares semantic versions:
- `2.2.4 → 2.2.5` → maintenance update;
- `2.1.6 → 2.2.5` → feature update;
- `2.x.x → 3.0.0` → major update.

A major version alone does not imply `breaking=true`.
