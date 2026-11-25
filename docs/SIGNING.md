# Signing keys and fingerprints

## Debug key (P1)

| Field | Value |
|---|---|
| Keystore | `%USERPROFILE%\.android\debug.keystore` |
| Alias | `androiddebugkey` |
| Store / key password | `android` (Android default, not a secret) |
| Valid until | 2056-11-17 |
| Created | 2026-11-25 by the first `assembleDebug` build |

### SHA-1

```
D5:64:96:D1:B2:05:9B:02:3A:E7:66:CE:F0:97:20:45:A8:F7:AF:3A
```

### SHA-256

```
76:38:48:23:11:81:B9:F0:64:98:BC:0C:B8:2A:CF:DA:E7:E8:BB:3C:70:52:7F:75:C4:68:4B:95:40:E9:9C:00
```

These match the signing certificate of
`app/build/outputs/apk/debug/app-debug.apk` (verified with `apksigner`).

### Re-read them at any time

```powershell
& "$env:JAVA_HOME\bin\keytool.exe" -list -v `
  -keystore "$env:USERPROFILE\.android\debug.keystore" `
  -alias androiddebugkey -storepass android -keypass android
```

## Firebase registration

Status: **registered** (2026-11-25, verified via Firebase Management API: 2 certificates).

1. Firebase Console -> project `looks-b3c51` -> Project settings -> General.
2. Your apps -> Android app `com.looks.app`.
3. SHA certificate fingerprints -> Add fingerprint -> paste SHA-1, Save.
4. Repeat for SHA-256.
5. Wait a few minutes. No rebuild or `google-services.json` re-download is needed.

## Release key (P9 - not created yet)

Create once, store offline with a backup, then register its SHA-1 and SHA-256
in the same Firebase Android app. Losing the release key prevents updating an
installed APK under the same signature.
