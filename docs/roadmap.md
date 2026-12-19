# Continuity roadmap

The goal is a Lemmy client that follows Lemmy's documentation and behaves like
Lemmy's web interface, with Voyager as the minimum for features and polish.
[The Lemmy client review](lemmy-client-review.md) records what is done and how
it was checked; this page lists what is still open, in the planned order.

## 1. Finish the Infinity sync

[The commit inventory](infinity-commit-audit.tsv) has a decision for every
Infinity commit since the fork. The rows still marked *Port candidate*, by
area:
- the full-screen media viewers' insets, and the video pages of galleries and
  Imgur albums;
- gestures: swipe action sensitivity, the swipe-back panel, Markdown table
  scrolling and taps on links in Markdown;
- read posts;
- translations;
- the uploaded images sheet.

Refactor series stay under their own statuses until they are done as a
whole: view binding, JobService, playback (Media3) and AsyncTask to
Executor.

## 2. Security audit

Infinity's Reddit API clients still pointed at `oauth.reddit.com` until
December 19 and received the account's Lemmy token (see the review). An
audit should make sure nothing similar is left:
- **Reddit leftovers.** Remove the Reddit API code that is still compiled in:
  flairs, Reddit favorites and multireddits, following users, Reddit
  reports, gallery and poll submission, awards and history lookups. Most is
  unreachable from the interface, but none of it belongs in a Lemmy client.
- **Network.** List every HTTP client and every host the app contacts on
  its own: link and media resolvers (Redgifs, Imgur, Streamable), instance
  lists and image loading. Check what each host learns. Confirm the token
  only ever goes to the account's instance. The User-Agent sent with images, videos,
  downloads and Redgifs calls still names Eternity's package, version 5.3.0
  and its Reddit user. Limit cleartext HTTP, which the
  manifest allows everywhere, to loopback for tests.
- **Stored secrets.** Check where tokens and passwords are kept and what
  leaves the device with them: the settings backup, crash reports, logs,
  the clipboard and notifications.
- **App surface.** Check the exported components and deep links,
  intent extras, pending intent mutability, the FileProvider paths and the
  WebView settings.
- **Untrusted content.** Check what Markdown, links and remote images from
  other users can trigger, including loading images from third-party hosts.
- **Dependencies.** Check for known vulnerabilities in the bundled
  libraries, including the alpha AppCompat and ExoPlayer 2.

## 3. Release and platform

- Target Android 16 (API 36), which also enforces predictive back.
- Check on devices: Android 17 start-up, Android 15 with the immersive
  interface off, the media viewers, a settings backup and restore round
  trip, and spoilers in the reply and mention inbox tabs.
- Choose an app icon; the current one is still Eternity's.

## 4. Lemmy and Voyager parity

- Lemmy 1.0 (API v4) and PieFed, which Voyager supports.
- Upload progress and cancelling an upload.
- Markdown footnotes and custom emoji.
- Administrators: purging and hiding communities.
- Lemmy 1.0's random community endpoint.
- Comparisons still open with Voyager: cross-instance discovery, the server
  picker, read and hide settings, and the media, layout, accessibility and
  tablet controls.
