# Google sign-in release certificates
Google sign-in verifies the Android package name together with the SHA-1 fingerprint of the certificate that signed the installed app.

Switchly can therefore use different official certificates depending on the distribution path:
- the direct-download `full` APK is signed with the Switchly release keystore;
- the `playStore` build may be signed on-device with the Google Play App Signing certificate.

Register every certificate used for Google sign-in with the Android app `at.saltyy.switchly` in Firebase/Google Cloud. After changing fingerprints, download the updated `google-services.json` and rebuild the affected artifacts.

## Direct-download APK
The release workflow can verify that the configured release-keystore SHA-1 exists as an Android OAuth client in `google-services.json` before packaging.

You can inspect a built APK manually with Android Build Tools:
```text
apksigner verify --print-certs Switchly-<version>-full.apk
```

For upgrade compatibility, the previous direct APK and the new direct APK must use compatible signing identity.

## Play Store build
Copy the SHA-1 from **Google Play Console → App integrity → App signing key certificate** and register it for the same Firebase Android app.

When Play App Signing is enabled, the app-signing certificate seen by users differs from the local upload/release key. Test sign-in through a Play testing track before production rollout.
