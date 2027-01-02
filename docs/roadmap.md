# Continuity roadmap

The goal is a Lemmy client that follows Lemmy's documentation and behaves like
Lemmy's website, with Voyager as the minimum for features and polish. [The
Lemmy client review](lemmy-client-review.md) says what the app can do and how
it is checked. This page lists what is still open, in the planned order.

## 1. Release and platform

- Target Android 16 (API 36), which also enforces predictive back.
- Move video playback from ExoPlayer 2, which gets no more updates, to Media3.
- Try the app lock on Android 9 and 10. It never worked there; the correction
  follows Android's documentation, but no emulator with these versions was at
  hand.
- On Android 6 and 7.0, instances with a certificate from Let's Encrypt cannot
  be reached, among them lemmy.ml and feddit.org: these versions do not know
  that authority. The app would have to bring its certificate along for them.
- Choose an app icon and take new pictures for app stores
  (`fastlane/metadata`); the current ones are still Eternity's.
- Translate what has been added since the fork. New texts are only in English.

## 2. Security

Done: the leftover Reddit clients are gone, and the account's token only goes
to the account's instance. Everything goes through the proxy if there is one,
also videos and the browser in the app. Restoring a backup no longer creates
objects from what a file says, other apps can no longer have the app send its
own private files, and own fonts are kept where other apps cannot change them.

Still open:
- A backup is encrypted with a password that is the same for everybody. It has
  no accounts in it, but drafts, tags for people and filters. Let the user
  choose the password.
- Unencrypted connections are allowed everywhere, because an instance's address
  may begin with `http://`. Warn before signing in to such an instance.
- Look for known vulnerabilities in the libraries, among them ExoPlayer 2 and
  an alpha version of AppCompat.

## 3. Lemmy and Voyager

- Lemmy 1.0 (API v4) and PieFed, which Voyager supports.
- Lemmy 1.0's random community endpoint.
- Hiding communities, for administrators.
- Players of other video sites inside a post, as on the website.
- Smaller things that the website has: a list of the instance's own emoji while
  writing, the addresses of RSS feeds for communities and people, and the lines
  that an instance shows above its home page (taglines).
- A screen opened straight from a link or notification keeps the orientation of
  the home screen behind it, which is upright on most phones, because it is
  see-through for swiping back.

## 4. Infinity

Every commit up to `3214e19a` (9.0.0-beta2) has a decision in [the
inventory](infinity-commit-audit.tsv). Two groups wait for the first section:
playback with Media3 (9) and what Android 16 needs (3).
