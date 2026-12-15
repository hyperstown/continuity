# Continuity

Continuity is a native Android client for Lemmy, based on Eternity. It keeps
Eternity’s card and compact layouts and brings the client up to date with the
features people use on current Lemmy instances.

## Features

- Browse, post, and reply across Lemmy communities with multiple accounts.
- Attach images to comments and upload videos on instances that accept them.
- Browse upvoted and downvoted posts and comments from the account drawer or a navigation-bar shortcut.
- Hide a post, undo the change, or find it later in Hidden posts.
- Read and reply to private conversations. Open inbox notifications with the account that received them.
- Switch between light, dark, and AMOLED themes.
- Edit your Lemmy profile and account settings, including the password, two-factor authentication, discussion languages, and settings export and import.
- Explore, create, and edit communities, and manage their moderators.
- Moderate with instance pins, distinguished comments, site bans, purges, vote lists, and registration applications.
- Save drafts of replies and edits, and use an optional proxy for all traffic.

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

The SHA-256 fingerprint of the Continuity Android signing certificate is
`B7:EF:E8:9A:13:A1:A7:89:CA:52:E5:51:40:AE:6D:15:4F:9F:17:DB:A2:0A:7E:2E:A3:7E:DD:23:0D:88:D9:40`.

## Credits and license

Continuity is a fork of [Eternity](https://codeberg.org/Bazsalanszky/Eternity),
which is based on [Infinity for Reddit](https://github.com/Docile-Alligator/Infinity-For-Reddit).
The project is licensed under the [GNU Affero General Public License](LICENSE).
