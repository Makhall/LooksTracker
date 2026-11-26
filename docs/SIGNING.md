# Signing keys and fingerprints

## Debug key (P1)

| Field | Value |
|---|---|
| Keystore | `%USERPROFILE%\.android\debug.keystore` |
| Alias | `androiddebugkey` |
| Store / key password | `android` (Android default, not a secret) |
| Created | 2026-11-25 by the first `assembleDebug` build |

SHA-1:

```
D5:64:96:D1:B2:05:9B:02:3A:E7:66:CE:F0:97:20:45:A8:F7:AF:3A
```

SHA-256:

```
76:38:48:23:11:81:B9:F0:64:98:BC:0C:B8:2A:CF:DA:E7:E8:BB:3C:70:52:7F:75:C4:68:4B:95:40:E9:9C:00
```

## Release key (P9)

| Field | Value |
|---|---|
| Keystore | `C:\keys\looks-release.jks` |
| Alias | `looks` |
| Passwords | `C:\keys\looks-release-credentials.txt` (offline only) |
| Valid | 2026-11-26 to 2054-04-13 |
| Type | PKCS12, RSA 4096 |

SHA-1:

```
E7:9D:9E:3F:E2:67:73:11:6F:52:13:DF:29:FD:6C:2E:7A:34:07:4F
```

SHA-256:

```
12:DC:E7:4E:F1:C1:2C:98:A2:4A:C3:C4:85:A1:9E:7A:20:BC:72:BF:91:32:27:4A:CF:68:B1:14:81:3B:88:0D
```

## Firebase registration

Status: **4 certificates registered** on the Android app `com.looks.app`
(debug SHA-1/SHA-256 + release SHA-1/SHA-256).

## Build configuration

Gradle reads `keystore.properties` from the repo root (gitignored):

```
storeFile=C:/keys/looks-release.jks
storePassword=...
keyAlias=looks
keyPassword=...
```

Never commit `keystore.properties`, the JKS, or the credentials file.

## Backup

Keep at least two offline copies of the JKS and the credentials file. Losing
the release key prevents updates to an installed APK. Do not regenerate the key
for an existing installation.
