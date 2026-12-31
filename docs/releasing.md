# Releasing

This is about the TV app. The web version has [its own releases](#the-web-version).

A release is a signed APK on GitHub Releases, built by [the release workflow](../.github/workflows/release.yml) when a `v*` tag is pushed.

## Once: make the signing key

Android only installs an update over an app signed with the same key. Keep the key and its password somewhere safe: if either is lost, everyone has to uninstall and sign in again to update.

In PowerShell, from a folder **outside** the repository (`keytool` comes with Android Studio, in `jbr\bin`):

```powershell
keytool -genkeypair -keystore harmonious.jks -alias harmonious -keyalg RSA -keysize 4096 -validity 10000
```

```powershell
[Convert]::ToBase64String([IO.File]::ReadAllBytes("$PWD\harmonious.jks")) | Set-Clipboard
```

Then add these under the repository's **Settings → Secrets and variables → Actions**:

| Secret | Value |
| --- | --- |
| `KEYSTORE_BASE64` | What the second command put on the clipboard |
| `KEYSTORE_PASSWORD` | The keystore password you chose |
| `KEY_ALIAS` | `harmonious` |
| `KEY_PASSWORD` | The key password (the same as the keystore's unless you chose another) |

## Each release

1. Raise `versionCode` and set `versionName` in [app/build.gradle.kts](../app/build.gradle.kts).
2. Merge to `main`.
3. Tag that commit with the same version and push the tag:

```powershell
git tag v1.0.0
```

```powershell
git push origin v1.0.0
```

The workflow refuses a tag that doesn't match `versionName`.

## Building a signed APK yourself

Set `HARMONIOUS_KEYSTORE` (the full path to the `.jks` file), `HARMONIOUS_KEYSTORE_PASSWORD`, `HARMONIOUS_KEY_ALIAS` and `HARMONIOUS_KEY_PASSWORD`, then run `gradle assembleRelease`. Without them the release APK comes out unsigned.

## The web version

A release is an image for `amd64` and `arm64` at `ghcr.io/joesefrr/harmonious-web`, built by [its own workflow](../.github/workflows/web-release.yml) when a `web-v*` tag is pushed. It needs no secrets.

1. Set the same version in `web/server/Cargo.toml` and `web/ui/package.json`. Run `cargo check` in `web/server` and `npm install` in `web/ui`, so that their lock files follow.
2. Merge to `main`.
3. Tag that commit and push the tag:

```powershell
git tag web-v1.0.0
```

```powershell
git push origin web-v1.0.0
```

The workflow refuses a tag that doesn't match both versions, and runs all checks before it publishes. A version with a dash, such as `web-v1.1.0-beta.1`, is published without becoming `latest`.

**Once, after the first release:** GitHub makes a new image private. Open the package from your profile's **Packages**, then **Package settings → Change visibility → Public**. Until then, nobody else can download it.
