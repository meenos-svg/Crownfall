# Release signing (for testers now, the Play Store later)

GitHub builds are debug-signed until you add a release key. A release key makes Play Protect treat the game as a
proper app, and it's the key you'll register with Google (developer verification) and use on the Play Store.

**Never share the key file or its passwords with anyone, including in chat. Keep a backup somewhere safe:
if it's lost, existing installs can't be updated and must be reinstalled.**

## 1. Make the key (once, on a computer with Java)

```
keytool -genkeypair -v -keystore my-upload-key.jks -alias upload -keyalg RSA -keysize 2048 -validity 10000
```

It asks for a password (use the same one for the store and the key) and your name / organisation.

## 2. Add it to GitHub

Repo → Settings → Secrets and variables → Actions → New repository secret:

| Name | Value |
| :--- | :--- |
| `UPLOAD_KEYSTORE_B64` | the file as base64: `base64 -w0 my-upload-key.jks` (macOS: `base64 -i my-upload-key.jks`) |
| `UPLOAD_STORE_PASSWORD` | the password |
| `UPLOAD_KEY_PASSWORD` | the password |

The next build on `main` is a signed release APK.

## 3. Keep Google sign-in working

Google sign-in only accepts apps whose signing key it knows. Get the key's SHA-1:

```
keytool -list -v -keystore my-upload-key.jks -alias upload
```

Google Cloud Console → APIs & Services → Credentials → your **Android** OAuth client (package
`com.aistudio.crownfall.qrxvmk`) → add this SHA-1 (or create a second Android client with it). Do this before
the first release build reaches testers.

## 4. One-time reinstall

Android only updates an app with one signed by the same key. Anyone who has the debug-signed build must
uninstall it once and install the first release build. Progress lives on the server, so nothing is lost.
After that, updates (including the loading-screen updater) work normally.
