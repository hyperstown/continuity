# Continuity

Continuity is a native Android client for Lemmy, based on Eternity. It keeps
Eternity's card and compact layouts and brings the app up to date with what
people use on current Lemmy instances.

## Features

- Read with several accounts, or without one, in cards, compact lists or a
  gallery. Choose your own tabs, make groups of communities, and filter what you
  do not want to see.
- Write posts, comments and messages with formatting, pictures and videos, with
  any of your accounts. Drafts are kept.
- See everything that Lemmy's Markdown can do: spoilers, tables, footnotes,
  colored code, and links that open in the app.
- Watch videos and look at galleries in the feed or in full screen. If the image
  proxy of your instance fails, the app can ask the server that has the
  picture, after you agreed.
- Get notifications for every account, and answer in conversations.
- Moderate communities and instances: reports, removals, bans, registration
  applications, votes and the moderation log.
- Edit your profile and all of your account's settings, and export or import
  them.
- Put actions on short and long swipes, choose how communities and people are
  named, choose or make themes, use your own fonts, lock the app, back up its
  settings, and send all traffic through a proxy.

The [client review](docs/lemmy-client-review.md) compares this with Lemmy's
website and Voyager. The [roadmap](docs/roadmap.md) lists what is still open.

## Build

Use JDK 17 and Android SDK Platform 35. The minimum Android version is 6.0.

```sh
export ANDROID_HOME="$HOME/Android/Sdk"
./gradlew :app:assembleDebug
```

The debug APK is written to `app/build/outputs/apk/debug/` and can be installed
alongside the release and Eternity. The app uses the API of Lemmy 0.19.

On Linux with a systemd user session, use `./tools/vm-job.sh ./gradlew
:app:assembleDebug` to build in a memory-limited service. Builds get a 3 GiB
budget. Build release APKs in three runs so that no step needs more than that:
`:app:testReleaseUnitTest`, then `:app:lintVitalRelease`, then
`:app:assembleRelease -x lintVitalRelease`.

`tools/tests/run-smoke.sh` boots a test device, installs an APK and opens the
account, community, moderation and composer screens against a local Lemmy
fixture, saving a screenshot of each. Emulators use the larger `emulator`
budget:

```sh
CONTINUITY_JOB_PROFILE=emulator ANDROID_AVD_HOME=~/.cache/continuity-test/avd \
  ./tools/vm-job.sh env AVD=Continuity_API35 EMULATOR_MEMORY=1536 \
  WM_SIZE=1080x2400 WM_DENSITY=420 tools/tests/run-smoke.sh --shots /tmp/shots
```

1536 MB of guest RAM is enough for Android 15 phones and 1024 MB for
Android 6. The emulator job may use 7 GiB and is throttled above 5 GiB; the
Android 15 Google APIs image needs about 4.6 GiB of that. `APK`
and `APP_ID` choose another package than the debug build. The emulator
starts with transparent huge pages turned off, because memory compaction for
them stalls a virtual machine with fragmented memory.

### Release signing

Build the release variant with `./gradlew :app:assembleRelease`. On Linux,
maintainers can sign it using Android SDK Build Tools and the desktop Secret
Service (Python GObject and its Secret bindings).

```sh
./scripts/sign-continuity.py sign app/build/outputs/apk/release/app-release-unsigned.apk Continuity.apk
```

The signing helper uses the `continuity-release` alias in
`~/.local/share/continuity/signing/continuity-release.p12`. Its password is in
the desktop keyring under **Continuity Android release signing**. Keep a copy
of both outside the build machine: losing either means existing installs can
no longer be updated. To sign on another machine, copy the keystore there and
run `./scripts/sign-continuity.py restore continuity-release.p12`, which asks
for the password, checks that it opens the key and stores it in that machine's
keyring. The `init` command creates a new identity and refuses to replace an
existing one.

Releases from 0.2.0-alpha1 on are signed with the certificate whose SHA-256
fingerprint is
`8C:02:EE:67:FD:19:33:29:F7:D3:20:A2:0B:04:08:FF:0B:78:B4:3B:3D:39:5F:9E:72:DA:28:39:BB:6A:78:56`.
Versions 0.1.0 to 0.1.6 used an earlier key whose password was lost. Uninstall
those versions once before installing a newer release.

## Credits and license

Continuity is a fork of [Eternity](https://github.com/Bazsalanszky/Eternity),
which is based on [Infinity for Reddit](https://github.com/Docile-Alligator/Infinity-For-Reddit).
The project is licensed under the [GNU Affero General Public License](LICENSE).
