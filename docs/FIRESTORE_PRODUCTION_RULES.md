# Switchly Firestore production rules
The repository-root `firestore.rules` file is the canonical client-rule source for production when included in the checkout/deployment workspace.

## Data model
Switchly user data is stored below:
```text
switchly_users/{uid}
└── backups/{backupId}
    └── stats_chunks/{chunkId}
```

The production rules enforce these boundaries:
- signed-out clients cannot access Switchly user data;
- an authenticated user can access only their own `switchly_users/{uid}` data and backups;
- `hasPremiumExternal` is server-managed and cannot be created or changed by the mobile/web client;
- `hasPremiumClientMirror` is diagnostic only and never grants Premium;
- legacy `hasPremium` is ignored for external entitlement restore;
- unmatched paths are denied by default.

## Deploy
In Firebase Console, open **Firestore Database → Rules**, replace the current rules with the repository-root `firestore.rules`, and publish them.

Publishing rules changes access control only; it does not delete existing documents.

## Minimum validation
Test at least these cases in the Rules Playground or Emulator:
1. signed-out read of `switchly_users/<uid>` → denied;
2. user A read/write of `switchly_users/A` → allowed except client changes to `hasPremiumExternal`;
3. user A read/write of `switchly_users/B` → denied;
4. user A backup and `stats_chunks` access under `switchly_users/A` → allowed;
5. client create/update that changes `hasPremiumExternal` → denied.

Admin SDK/backend writes are not authorized by these client rules. The payment backend remains responsible for updating `hasPremiumExternal` only after entitlement state is verified server-side.
