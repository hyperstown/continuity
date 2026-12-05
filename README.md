# Continuity

Continuity is a native Android client for Lemmy, based on Eternity. It keeps
Eternity’s card and compact layouts and brings the client up to date with the
features people use on current Lemmy instances.

## Features

- Browse, post, and reply across Lemmy communities with multiple accounts.
- Attach images to comments and upload videos on instances that accept them.
- Browse your upvoted and downvoted posts and comments from the account drawer.
- Open reply notifications with the account that received them.
- Switch between light, dark, and AMOLED themes.

## Build

Use JDK 17 and Android SDK Platform 35. The minimum Android version is 6.0.

```sh
export ANDROID_HOME="$HOME/Android/Sdk"
./gradlew :app:assembleDebug
```

The debug APK is written to `app/build/outputs/apk/debug/` and can be installed
alongside Eternity. The app uses the Lemmy 0.19 API. See the [upstream and API
review](docs/lemmy-client-review.md) for the initial port and remaining gaps.

On Linux with a systemd user session, use `./tools/vm-job.sh ./gradlew
:app:assembleDebug` to build in a memory-limited service. The same runner can
launch the Android emulator after the build finishes.

### Release signing

Build the release variant with `./gradlew :app:assembleRelease`. On Linux,
maintainers can sign it using Android SDK Build Tools and the desktop Secret
Service (Python GObject and its Secret bindings).

```sh
./scripts/sign-continuity.py sign app/build/outputs/apk/release/app-release-unsigned.apk Continuity.apk
```

The signing helper uses the `continuity-release` alias in
`~/.local/share/continuity/signing/continuity-release.p12`. Its password is in
the desktop keyring under **Continuity Android release signing**. Back up
both before replacing the development machine. The `init` command creates a
new identity for a first release. To sign updates from another machine,
restore the existing identity.

## Credits and license

Continuity is a fork of [Eternity](https://codeberg.org/Bazsalanszky/Eternity),
which is based on [Infinity for Reddit](https://github.com/Docile-Alligator/Infinity-For-Reddit).
The project is licensed under the [GNU Affero General Public License](LICENSE).
