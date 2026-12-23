# Continuity roadmap

The goal is a Lemmy client that follows Lemmy's documentation and behaves like
Lemmy's web interface, with Voyager as the minimum for features and polish.
[The Lemmy client review](lemmy-client-review.md) records what is done and how
it was checked; this page lists what is still open, in the planned order.

## 1. Infinity sync

Done for Infinity up to `3214e19a` (9.0.0-beta2): every commit since the fork
has a decision in [the inventory](infinity-commit-audit.tsv). What waits under
its own status:
- refactor series, to be done as a whole: view binding
  (23 commits), playback with Media3 (9), JobService (10)
  and AsyncTask to Executor (12);
- commits tied to targeting Android 16 (7), see section 3;
- one pending port (`5fbfbad6`): reading an attachment's image format from its
  header when a provider reports the wrong type.

Still to check on a device: the uploaded images sheet with a long list.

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
  only ever goes to the account's instance. Limit cleartext HTTP, which the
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
- Show the bio and banner on user profiles. The app reads both and drops them.
- Full names of communities and users come from the last part of their address,
  which is wrong for WordPress blogs, Discourse and Mobilizon. Use the name and
  the host, as Lemmy's web interface does.
- Use the image size that Lemmy 0.19.6 and later sends, so that posts do not
  change height while their image loads.
- A screen opened straight from a link or notification keeps the orientation of
  the home screen behind it, which is upright on most phones, because it is
  see-through for swiping back.
- Comparisons still open with Voyager: cross-instance discovery, the server
  picker, read and hide settings, and the media, layout, accessibility and
  tablet controls.
