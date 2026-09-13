# External/direct Premium payments
External payment links are for direct/non-Play builds only. The Google Play flavor must keep external checkout and custom redeem UI disabled.

## Build behavior
| Build | Premium behavior |
| --- | --- |
| `full` / direct APK | External/direct checkout + Firebase entitlement restore; Google sign-in remains available |
| `firebaseEmail` / direct APK | External/direct checkout + Firebase entitlement restore + online Switchly redeem codes |
| `offline` / offline APK | No online payment or account restore; optional private local redeem allowlist only |
| `playStore` / Play Store AAB | Google Play Billing only; external checkout/redeem UI disabled |

Do not reuse the Play Store artifact as a website/direct APK.

## Local configuration
Configure public endpoint URLs through `signing.properties`, Gradle properties, or supported environment variables:
```properties
SWITCHLY_EXTERNAL_PAYMENT_PROVIDER=stripe
SWITCHLY_EXTERNAL_CHECKOUT_URL=https://example.com/pages/pay/checkout/
SWITCHLY_EXTERNAL_CUSTOMER_PORTAL_URL=https://example.com/pages/pay/customer-portal/
SWITCHLY_REDEEM_API_URL=https://example.com/pages/pay/redeem-code/
```

Do not commit `signing.properties`, Stripe secrets, webhook secrets, Firebase private keys, signing keys, license secrets, or production tokens.

## Authentication and checkout flow
A direct build should require an authenticated Firebase user before opening an account-bound checkout. If the user starts checkout while signed out, Switchly should offer sign-in directly and resume the requested checkout after successful authentication.

The same principle applies to account-bound redeem and cloud actions: complete the missing prerequisite, then return to the original action where safe.

## Checkout parameters
The app may append non-authoritative context parameters when opening checkout or the customer portal:
```text
app=at.saltyy.switchly
variant=<build variant>
version=<app version>
provider=stripe
action=checkout or portal
uid=<Firebase uid when signed in>
email=<Firebase email when signed in>
```

Treat every client-provided value as a hint. The backend must independently verify entitlement state.

## Recommended Stripe setup
1. Create the Switchly Premium product/price in Stripe.
2. Expose a server-side checkout endpoint.
3. Create the Checkout Session or PaymentIntent on the server.
4. Associate the Firebase `uid` with the transaction when available.
5. Configure a Stripe webhook endpoint.
6. Verify webhook signatures server-side.
7. Grant Premium only after verified payment state.
8. Store the external entitlement server-side for the authenticated Switchly user.
9. Let the app restore the verified entitlement after sign-in.
10. Keep offline/local redeem behavior independent from online entitlement restore.

## Entitlement security
Opening checkout does not activate Premium.

`hasPremiumExternal` is server-managed and is the only Firestore field trusted for external entitlement restore. Client-side mirrors such as `hasPremiumClientMirror` are diagnostic only. The legacy `hasPremium` field is intentionally ignored for entitlement restore.

Never unlock Premium simply because a checkout page opened or returned to the app.

## Direct Firebase builds
For `full` and `firebaseEmail`, the intended flow is:
```text
sign in
→ open external checkout with user/session context
→ backend verifies payment or redeem result
→ backend stores entitlement
→ app restores entitlement for the signed-in account
```

`full` can offer Google sign-in plus Firebase email/password. `firebaseEmail` uses Firebase email/password.

## Offline build
`offline` disables online checkout and account restore.

Local Premium redeem is enabled only when a private `SWITCHLY_OFFLINE_REDEEM_CODE_ALLOWLIST` is supplied at build time using `SALT-OFFLINE-XXXX-XXXX` codes. The allowlist is compiled into the APK and can be extracted by a determined user; use signed license payloads if stronger offline protection is required.

## Hosted endpoints
A Switchly-hosted deployment may expose endpoints such as:
```text
https://example.com/pages/pay/checkout/
https://example.com/pages/pay/customer-portal/
https://example.com/pages/pay/stripe-webhook/
https://example.com/pages/pay/redeem-code/
```

Public endpoint URLs can be compiled into the app. Backend secrets must remain outside the public repository.
