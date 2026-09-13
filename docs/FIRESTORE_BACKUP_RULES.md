# Firestore rules for cloud backups
> For the complete production rules, use the repository-root `firestore.rules` and read [`FIRESTORE_PRODUCTION_RULES.md`](./FIRESTORE_PRODUCTION_RULES.md). The snippet here documents only nested backup paths.

## Backup paths
Backup metadata:
```text
switchly_users/{uid}/backups/{backupId}
```

Full backups may additionally store compressed statistics chunks at:
```text
switchly_users/{uid}/backups/{backupId}/stats_chunks/{chunkId}
```

## Required nested rules
Merge these matches into the existing production rules. Do not replace unrelated Premium, redeem-code, or server-managed entitlement rules.
```firestore
match /switchly_users/{uid}/backups/{backupId} {
  allow read, create, update, delete: if request.auth != null
    && request.auth.uid == uid;

  match /stats_chunks/{chunkId} {
    allow read, create, update, delete: if request.auth != null
      && request.auth.uid == uid;
  }
}
```

## Query/index behavior
The backup list orders by `created_at`. Statistics chunks order by `index`. Firestore's automatic single-field indexes cover these queries; no composite index is required for this layout.

## Retention
After a successful upload, Switchly keeps the newest 10 versioned cloud backups and removes older backup documents together with their `stats_chunks` documents.
