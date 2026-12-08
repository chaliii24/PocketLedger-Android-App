# Signing keystore

`pocketledger.keystore` is the **release signing key** for PocketLedger.

## Why it lives in this repository

Android refuses to install an APK over an existing install when the two are
signed with different keys (`INSTALL_FAILED_UPDATE_INCOMPATIBLE`). Until now CI
had no `KEYSTORE_BASE64` secret, so every run built `assembleDebug` with a
**freshly generated debug keystore** — v1.0.3 shipped key `bc364a53…`, v1.0.4
shipped key `5a86df87…`. As a result the in-app updater could download an
update but the system installer always rejected it.

Every build (CI and local) now signs with this one key, so updates install in
place from here on.

## Caveat

The key is public — this is a public repository. Anyone can sign an APK with
it, so treat it as a convenience key, not a trust anchor. The same was already
true of the debug keys that shipped in the published APKs.

## Overriding it (recommended once the app has real users)

1. Create a private keystore: `keytool -genkeypair -v -keystore private.jks -alias pocketledger -keyalg RSA -keysize 2048 -validity 10000`
2. Base64 it: `certutil -encode private.jks private.b64` (or `base64 -w0 private.jks` on Linux).
3. Add these GitHub Actions secrets: `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`,
   `KEY_ALIAS`, `KEY_PASSWORD`.
4. Remove this directory from the repository (and from history if the key was
   ever private).

The workflow prefers the secrets automatically — no workflow change needed.
The Gradle build likewise honours the `POCKETLEDGER_KEYSTORE*` environment
variables over the defaults in `app/build.gradle`.

Rotating the key means existing installs must be uninstalled and reinstalled
once, so only do it deliberately.
