# Lemmy client review

Continuity keeps Eternity’s native Android interface. Open work is listed in the [roadmap](roadmap.md). This review compares its
Lemmy workflows with Voyager through `33470c1`, checked on December 14, 2026.
Voyager’s four latest changes cover comment collapse animations, server-specific
actions, rapid swipe-to-hide, and which visible posts a scroll marks as read.
Continuity’s Android 6 tests cover Hide and Undo from post details. Rapid swipes,
scrolling after switching feeds, and server-specific controls still need coverage.

[Voyager source](https://github.com/aeharding/voyager/tree/33470c173cc29d4b899ec12b01e2cf40129c16b7)
· [Voyager routes](https://github.com/aeharding/voyager/tree/33470c173cc29d4b899ec12b01e2cf40129c16b7/src/routes/pages)
· [Lemmy 0.19 client API](https://join-lemmy.org/lemmy-js-client-docs/v0.19/classes/LemmyHttp.html)

## Feature coverage

| Workflow | Continuity |
| --- | --- |
| Feeds and communities | Local, All, and subscription feeds with paging, sorting, subscriptions, favorites, and grouped community feeds. Explore communities pages through Local, All, or Subscribed communities with subscribe buttons. Signed-in users can create communities, and moderators can edit a community’s name, sidebar, images, NSFW flag, posting restriction, languages and (on 0.19.4 and later) local-only visibility, add or remove moderators, transfer it and delete or restore it. Random community and random post sample Lemmy’s lists. Cross-instance discovery and combined feed behavior still need comparison. |
| Search and links | Post, comment, user, and community search. Existing Lemmy link resolution and sharing. Shared URL titles now use Android’s title or subject. Test searches and links on an instance other than the signed-in account’s. |
| Sign-in and accounts | Multiple accounts, an optional two-factor code, and scoped requests to the selected instance. The form accepts a custom instance port. The sign-in screen suggests instance domains. Native registration supports open instances, application questions, email verification, and CAPTCHAs with an image or a playable audio challenge. The form links to the instance’s own registration page. Sign-in can request a password reset email, explains unverified, pending, denied, banned and deleted accounts, and can resend the verification email. Logging out invalidates the token on the instance. Account settings on the profile menu edit the avatar, banner, display name, bio, Matrix user, email and bot flag; the instance’s NSFW, bot, read-post, score and avatar filters; discussion languages; default sort and feed; and email notifications. They can also change the password, set up or turn off two-factor authentication, export and import Lemmy settings, and delete the account. Voyager’s curated server discovery still needs comparison. |
| Posts | Text, links, images, and video uploads on servers that accept them. The media composer also handles Android shares. Authors can add or edit media descriptions, and readers can open them from the post menu. Media display uses Lemmy’s thumbnail, URL content type, and alt text. The composer can request a suggested title from the selected instance. Text, link, media and crosspost composers can set the post language, or leave Lemmy to choose; editing a post keeps its language. Account settings list the images you uploaded (Lemmy 0.19.4 and later), which you can view, copy or delete, including those left by abandoned drafts. A video that plays in the feed keeps its own shape and opens in full screen on a tap. When the instance's image proxy cannot load an image, the app offers to load it from the server that has it; Miscellaneous settings can make that always or never happen. Upload progress and cancellation still need work. |
| Comments | Replies, edit and delete, Markdown images, sorting, collapsing, filtering, and single-thread viewing. The composer submits as the selected account. When that account belongs to another instance, it resolves the post or parent comment there and reloads the original thread after sending. The comment sort picker supports Hot, Top, New, Controversial, and Old. Sort settings can remember each community’s choice per account. Tap the comment navigation button to advance to the next top-level comment or hold it to go back. A reply’s menu can jump directly to its parent, including from a comment list. Leaving a reply or edit with unsent text offers to save a draft for 30 days. Comments posted since the previous visit to a post are tinted, which a comment setting can turn off. |
| Markdown | Continuity renders Lemmy's Markdown dialect. A `::: spoiler title` block shows its title and opens or closes on tap, in posts, comments, messages and the composer preview. `^superscript^` and `~subscript~` follow Lemmy's rules: no spaces inside, and never inside code or URLs. Raw HTML shows as typed, as on Lemmy. Feed previews are plain text that names a spoiler without its content. The Markdown toolbar writes Lemmy's spoiler block, superscript and subscript. Footnotes and custom emoji, which Lemmy's web interface renders, are not supported yet. |
| Votes and saved items | Post and comment voting, saved items, and separate upvote and downvote history. An optional setting upvotes posts that are saved without a vote. The Android 6 release test displayed upvoted and downvoted posts and comments and checked each authenticated request. |
| Hidden posts and read state | Hide and unhide from post details and browse the posts hidden by this app from the account drawer. Guest hiding is local. Signed-in hiding also updates the instance. The list is local to each account and instance. Combined community feeds filter hidden posts for the active account and keep independent paging state per community. Post details offer Undo after hiding or unhiding an item. A swipe action can hide a post from a feed, with Undo, or collapse a comment’s replies in a thread. The remaining read/hide settings still need comparison. |
| User and instance controls | Profiles, reports, and lists for blocked users, communities, and instances. Profiles support a local colored tag and a link to the original profile. They do not show the user's bio and banner yet. Appearance settings control tag display and opt-in per-author vote counts. The tag editor displays counts of votes cast while tracking was enabled. Full settings backup and device coverage need verification. |
| Inbox | Replies, mentions, and private messages have separate tabs and background notifications. Taps carry the receiving account and open the reply or the corresponding inbox tab. The Messages tab groups by correspondent. Opening a conversation fetches sent and received messages from the active instance, marks loaded incoming messages read, and supports loading older pages. Compose accepts typed handles and search results. Replying to a sent message goes to the other person. Read and send failures retain retry paths. Tap a received message to report it. Its report dialog also offers to block the sender. The conversation menu can block the correspondent directly. |
| Moderation | Instance and community moderation logs, paginated post and comment report queues for moderators, and private message reports for instance administrators. Moderators can resolve or reopen reports and open the affected content. Post and comment menus open their moderation history. Moderators can remove or restore content, lock or unlock posts, pin or unpin them in the community, and ban or unban the author there. Logs can be filtered by action. Moderators can distinguish their own comments and list who voted on an item. Administrators can pin posts on the instance, ban authors from the instance, purge posts and comments, and approve or deny registration applications. From a profile, administrators can ban or unban the person on the instance (optionally for a number of days and removing their content), appoint or remove administrators and purge the person. The moderation screen lists banned users with their ban expiry and can unban them. Purging or hiding communities remains. |
| Appearance and navigation | Eternity’s feed layouts, gestures, filtering, and customization with Infinity’s dark and AMOLED palettes. Continuity targets Android 15 (API 35) and draws edge to edge the way Infinity does: each screen keeps its toolbar below the status bar, its lists and buttons above the navigation bar, and its text fields above the keyboard. With the immersive interface off, the window keeps content below the status bar instead. Compare the remaining Voyager controls for media, layouts, accessibility, and tablets. Continuity’s Android layout remains based on Eternity. |
| Device access and preferences | App lock supports immediate locking and delays from one minute to 24 hours, including every timeout offered by Voyager. Continuity’s ZIP backup includes themes, post and comment filters with their usages, anonymous subscriptions, user tags and comment drafts. Backup and restore still need a device round-trip test. Settings > Proxy routes API, image and download traffic through an HTTP or SOCKS proxy. Settings > Advanced lists crash reports, which can be saved to a file, shared, or opened as a GitHub issue. They hold the time, the app version, the device, the Android version and the stack trace, and nothing that identifies the user. |
| Server support | Lemmy 0.19 is the implemented API. Voyager’s Lemmy 1.0 and PieFed support require additional client adapters. |

Lemmy’s `show_hidden` option includes ordinary posts alongside hidden posts. The
app keeps the IDs of posts hidden through Continuity so that the Hidden posts
screen can page directly through those posts. Ordinary feeds can also honor
server-side hiding for signed-in accounts.
[Lemmy post list implementation](https://github.com/LemmyNet/lemmy/blob/0.19.21/crates/db_views/src/post_view.rs)
· [HidePost](https://join-lemmy.org/lemmy-js-client-docs/v0.19/interfaces/HidePost.html)

The review uses the 0.19.21 server source, the v0.19 request types for vote
filters and media descriptions, and the v4 migration guide for Lemmy 1.0.
The local test fixture models these v3 requests and responses. Lemmy published
0.19.22 on December 8.
[Lemmy 0.19.21](https://github.com/LemmyNet/lemmy/releases/tag/0.19.21)
· [Lemmy 0.19.22](https://github.com/LemmyNet/lemmy/releases/tag/0.19.22)
· [GetPosts](https://join-lemmy.org/lemmy-js-client-docs/v0.19/interfaces/GetPosts.html)
· [GetComments](https://join-lemmy.org/lemmy-js-client-docs/v0.19/interfaces/GetComments.html)
· [CreatePost](https://join-lemmy.org/lemmy-js-client-docs/v0.19/interfaces/CreatePost.html)
· [Media API](https://join-lemmy.org/docs/contributors/04-api.html#images)
· [API v4 upgrade guide](https://join-lemmy.org/docs/contributors/09-api-v4.html)

### Differences visible in the Android UI

| Workflow | Voyager | Continuity |
| --- | --- | --- |
| Revisiting a discussion | Can highlight comments posted since the previous visit. | Comments by others posted since the previous visit are tinted with the theme accent. The visit is recorded per account and instance. Search can also highlight a matching comment. |
| Moving between replies | Tap the jump button to advance or hold to go back. A focused discussion can load five additional levels of parent context. | Tap or hold the navigation button to move between top-level comments. “Jump to parent comment” follows one Lemmy parent ID at a time. |
| Reading comment links and images | Can put links into separate touch targets and replace inline images with links. | Authors can insert Markdown images. The comment settings have no corresponding controls for readers. |
| Saving a post | An optional setting also upvotes the saved post. | Post settings include the same option. It never replaces a downvote. |
| Finding a random community | Uses the backend’s random-community method where available and samples the community list on older servers. | Samples the instance’s community list using its community count. Random posts are sampled from top posts. Lemmy 1.0’s random endpoint is not used yet. |
| Reading private messages | Supports selecting part of a message and opening its sender’s profile from the message menu. | A long press or the copy button offers copying or selecting part of the text or its Markdown. The sender’s avatar opens their profile. Received messages have an action to report or block the sender. |

[Voyager comment controls](https://github.com/aeharding/voyager/blob/33470c173cc29d4b899ec12b01e2cf40129c16b7/src/features/settings/general/comments/Comments.tsx)
· [Parent context](https://github.com/aeharding/voyager/blob/33470c173cc29d4b899ec12b01e2cf40129c16b7/src/features/comment/inTree/LoadParentComments.tsx)
· [Random community selection](https://github.com/aeharding/voyager/blob/33470c173cc29d4b899ec12b01e2cf40129c16b7/src/features/community/useGetRandomCommunity.ts)
· [Saving and voting](https://github.com/aeharding/voyager/blob/33470c173cc29d4b899ec12b01e2cf40129c16b7/src/features/post/postSlice.ts)
· [Private message actions](https://github.com/aeharding/voyager/blob/33470c173cc29d4b899ec12b01e2cf40129c16b7/src/features/inbox/PrivateMessageMoreActions.tsx)
· [Settings backup](https://github.com/aeharding/voyager/blob/33470c173cc29d4b899ec12b01e2cf40129c16b7/src/features/settings/general/other/backup/helpers.ts)
· [App lock delays](https://github.com/aeharding/voyager/blob/33470c173cc29d4b899ec12b01e2cf40129c16b7/src/features/settings/biometric/settings/BiometricTimeout.tsx)

## Infinity sync

Continuity started from Eternity `55bbef25`. The Infinity `master` branch was
fetched through `33ffe86a`, with 1,248 commits since the common ancestor
`d0a9d9af`. Continuity takes the applicable Android changes with Lemmy-specific
request and storage code retained.

The [commit inventory](infinity-commit-audit.tsv) records every commit in that
range. It includes a metadata pass over titles and changed paths, and records
the patch-level decisions made so far. All 7,474 distinct objects changed
across these commits, including the before and after versions, are available
in the local Git checkout for offline patch review. Reddit-related rows with
shared Android changes still need a look at those shared hunks before they can
be ruled out. As of December 22 every one of the 1,267 commits through `3214e19a` has a decision: 193 are ported and none is left as a port candidate. Refactor series wait under their migration statuses: binding (23), JobService (10), playback (9) and AsyncTask-to-Executor (12). Rows were decided by comparing each added and removed line with Continuity and with Infinity master, so that code later rewritten upstream did not count as missing. A full mirror of Infinity's history on the build VM keeps that comparison offline. The six newer changes since `17649df5` implement Reddit’s
Mod Mail composer. Each patch was inspected, including the shared paging
imports, shrinker rules, and Compose sizing helper. Four more commits through
`e8233482` change the Mod Mail launch, shared error types and Compose snackbar
host. The notification worker change only moves an import. The three commits
through `d7193be8` add Reddit Mod Mail recipient validation and preview.
The shared Markdown preview change renames an intent extra across all callers. The next
commit, `33ffe86a`, updates the Reddit Mod Mail text field and its Compose
toolbar. Continuity’s native Android message composer uses neither component.

Infinity's Reddit API clients outlived the fork. Until December 19 the
`oauth` Retrofit clients still pointed at `oauth.reddit.com`. Community
suggestions in Search and the go-to dialogs sent the account's Lemmy token
there in an `Authorization` header. So did a few Lemmy calls routed through
those clients, such as marking a message read from a notification, with the
token in their body. Both clients are now built on the account's instance,
and community suggestions use Lemmy's search.

Until December 22 the shared API client started out on `lemmy.world`, without
the account's token, and only the home screen and the link resolver pointed it
at the account's instance. A screen that started without them, such as a post
that Android restored after stopping the app, asked lemmy.world for a post
with the same number or showed nothing. The client now starts on the current
account's instance.

| Upstream area | Decision |
| --- | --- |
| Build and palette | The initial port brought across AGP, Gradle, compatible library updates, and dark and AMOLED color values. The theme picker uses the selected background color. Dagger 2.51.1 matches the reviewed Infinity version and processes Continuity’s Kotlin activities. |
| Sharing and media | Ported shared-link titles, video screen timeout, GIF and bitmap stream cleanup, and media-download response cleanup. Continuity’s media shares use its Lemmy composer. The Lemmy uploader streams video directly from the selected URI and closes the stream. Image uploads still depend on the Android provider returning the correct MIME type. Streamable share URLs use the video path segment. Post title suggestions tolerate missing metadata. Downloads are saved under the type the server sends, with a matching extension, and their names come from the URL's path without its query, or from the link behind Lemmy's image proxy. Redgifs uses the temporary tokens Redgifs hands out without credentials; Continuity no longer ships Infinity's Redgifs client ID and secret. |
| Paging | Adopted the independent page result used by Infinity to avoid retaining a mutable list view. Post lists use Lemmy’s API and local filters. |
| Filters and sorting | Merged title filters keep every configured pattern. The comment sort picker handles missing sort state. |
| Account notifications | Continuity already handles account-aware routing for reply notifications. Infinity’s Reddit Mod Mail implementation uses a different server API. Continuity shows the unread count in the account drawer and on a configurable Inbox option of the bottom bar or navigation rail. |
| Feed and settings UI | Ported compact-card comment icons, the empty single-thread comment screen, the settings toolbar title, text selection colors, and an additional timestamp format. Read-history cleanup keeps each account’s newest entries. |
| Video tracks | Continuity already checks that a second audio track exists before selecting it. |
| Newer Android changes | The signed 0.1.6 APK passed the comment composer tests on Android 15 and installed on an Android 17 automated test device. Launcher and runtime behavior on Android 17 remain unverified. Insets, storage, and background scheduling still need platform tests. |
| Network proxy | Ported. The base HTTP client, from which every instance client and the image loader derive, and both download services apply the proxy setting. |
| Comment drafts and playback | Ported comment drafts (in preferences rather than a Room table), backups of drafts, the inbox badge, backup and download resource handling, the internal cache fallback, keep-awake autoplay, a load control per autoplay player, app-wide Remember Mute and stopping sound when the video viewer closes. |
| Larger refactors | Media3 upgrades, binding migration, post-detail state management, and UI restructuring need a file-level review of their dependencies and Lemmy behavior. |

## Problems reported on December 22

**Videos in the feed had the wrong shape, and a tap did not play them in full
screen.** The feed passed the player a height divided by a width, forced videos
of unknown size into a square and never corrected that. A tap opened the
full-screen player without the video's type, so it treated plain video files as
Reddit streams. A video now starts in the shape of its thumbnail, or 16:9, takes
its own shape once the player knows it, and is at most 80% of the window's
height. A tap opens it in full screen, touch and hold shows its controls, and a
button in its corner turns the sound on.

**Replying to some posts closed the app.** The reply screen, sidebars, the
composer's preview, rules, wiki pages and instance information lay tables out as
views, but rendered Markdown with the plugin that draws tables into text, and
the first table then crashed. Links in tables in posts and comments could not be
tapped either.

**Some images do not load on one instance only.** The example was an image that
ani.social proxies from europe.pub, which proxies it from lemmy.ml. ani.social
once answered 404, and Lemmy lets caches keep that answer for a week. The app
now notices an error that a cache sent, which has an `Age` header, and asks the
same instance again with an address that no cache knows. That loads the example.
If the instance itself fails, the image can only come from the server that has
it, which then sees the user's IP address, and somebody can host an image that
only fails for instances. So the app names that server and asks first. A setting
makes it always or never do so. Lemmy's web interface shows a broken-image
picture instead, and Voyager has no fallback either.

Looking into these also turned up:
- A community's sidebar requested the community without end, about 30 times a
  second, if its address did not have Lemmy's form, as with a PeerTube channel.
  The address was a guess from the community's name, and every answer that did
  not match it caused the next request. Communities and users are now looked up
  by name and host. This also fills in the profile headers of Mastodon users,
  and keeps their avatars from being requested again for every thread.
- Profiles briefly showed the name a user chose and then replaced it with the
  user name. Filtering a user's posts from their profile used the chosen name,
  which matched nothing.
- Images in a text that had no description left nothing to see or tap when they
  failed.
- On the small Android 15 test image, turning the phone with two screens open
  over its home screen, for example after following a link from another app,
  made it switch between upright and sideways about twice a second, and both
  screens repeated their requests each time. A change ported from Infinity on
  December 19 caused it. The full system image with Google's launcher rotates
  once, with or without the fix.

## Verification

The December 4 debug build passed the guarded Gradle build. The compiled client
passed local HTTP checks for scoped sign-in, a custom instance port, hide and
unhide, media description serialization, the vote filter, and replies, mentions,
and private messages. The memory guard stopped both Android 6 emulator runs
during installation. Those HTTP checks do not cover the Android UI or
notification delivery.

On December 5, the optimized release and debug builds passed. Four JVM
regressions cover remote recipient resolution, send/read JSON and account
routing, unread conversation previews, moderation report IDs and mod-log order.
That release APK uses the Continuity signing identity and includes ARMv7,
ARM64, x86 and x86_64. The release variant sets minSdk 23 and targetSdk 34.

On December 11, the signed 0.1.0 APK installed on Android 6 but crashed in
`LemmyAPI.userUnreadCount` during launch. R8 erased the generic return type.
A compiled-APK regression check also caught an intermediate build where Gson’s
response class had been replaced with `Object`. The check inspects the startup,
private-message and paged-feed method signatures in the release DEX.

The signed 0.1.2 APK passed ten JVM tests and the release DEX check. An Android
6 emulator installed it over 0.1.1 and opened the home screen. Using a local
Lemmy 0.19 fixture, the app displayed incoming and outgoing messages, marked the
incoming message read, and sent a reply to the correspondent. With a second
account active, the same intent used by inbox notifications switched back to
the receiving account and opened its Messages tab. Reporting a received message
and blocking its sender both reached the correct endpoints. The emulator also
locked a test post, displayed the updated Unlock action, and loaded both
upvoted and downvoted post lists. Delivery of a system notification by the
background worker still needs an end-to-end test. A repeat on December 12
exposed a race in 0.1.2. The receiving account’s inbox showed a load error
when its first request ran before the instance authentication mode was restored.

To repeat the inbox test, install the signed release on a disposable Android 6
emulator, run `adb root` for that emulator, and pass its ADB serial. The test
starts its own loopback server and signs in two fixture accounts.

```sh
python3 tools/tests/release-inbox.py --serial emulator-5554
```


On December 12, the signed 0.1.3 APK upgraded the Android 6 installation from
0.1.2. The two-account inbox test passed with a delayed site response. Both
vote-history tabs displayed the matching posts and comments for each vote
direction. A second emulator started with a fresh app profile. Android’s
background worker posted a notification for the first account while the second
was selected. Tapping that notification in the system shade opened the first
account’s Messages tab and loaded its conversation through its own credentials.
The release build used at most 2.2 GiB and zero swap. The first Android 15
launch attempts stopped at the VM memory guard.

To exercise delivery through the Android 6 notification shade on a fresh
disposable emulator profile, use the same test with `--system-notification`.


The signed 0.1.4 APK passed 11 JVM tests and the release DEX check. On Android
6 it installed over 0.1.3, switched between two inboxes, and displayed upvoted
and downvoted posts and comments. Hiding a post and tapping Undo sent two
authenticated requests for the same post and restored the Hide Post menu item.
Add `--post-actions` to the inbox test to cover this workflow.

On a fresh Android 6 profile, tapping a background notification for the first
account opened its inbox while the second account was active. The 0.1.4 media
test switched between light and dark themes, published a WebM video to the
local instance, and opened the published post. It then selected a PNG in the
Android document picker and submitted a comment containing its Markdown image
link. The fixture checked the bytes and MIME type of each upload, the post’s
community and URL, and the authenticated comment body.

```sh
python3 tools/tests/release-media.py --serial emulator-5554 --video ./sample.webm
```

The same signed APK installed and displayed the home screen on Android 15.
The test used the x86_64 AOSP automated test device with 1,536 MiB of guest
RAM and one virtual CPU. The systemd service peaked at 2.2 GiB with zero swap.
That run covered Android 15.

On December 13 the signed 0.1.5 APK upgraded the Android 6 installation from
0.1.4 and passed all 11 JVM tests and the release DEX signature check. In
a local three-level discussion, a reply in vote history opened its immediate
parent. With that parent loaded, the same action moved back to it inside the
thread. Replying from that row sent the correct Lemmy parent ID and displayed
the newly submitted reply.

```sh
python3 tools/tests/release-comments.py --serial emulator-5554
```

On Android 15, 0.1.5 passed the two-account inbox, all four vote-history lists,
Hide and Undo, parent navigation, and nested reply tests. The Undo test restored
the emulator’s accessibility timeout after tapping the snackbar. On a fresh
Android 6 profile, tapping a background notification opened the receiving
account. That same release also switched themes, posted a WebM video, and
attached a PNG to a comment using the document picker.

On December 14 the signed 0.1.6 APK passed all 11 JVM tests and the release DEX
check. Android Build Tools verified 16 KiB APK alignment, and the GIF decoder
has 16 KiB ELF load segment alignment on all four packaged ABIs. The Android 6
composer test signed in three accounts across two local instances. Its checks covered changing the author on the same instance and
replying on another instance where both the post and comment IDs differed.
When the destination could not resolve the parent, the composer kept the draft
and the user could retry. The post toolbar also offered Add a comment after a
direct post lookup. Sending from that toolbar under the other instance’s
account returned to the original thread and reloaded it as the browsing user.

```sh
python3 tools/tests/release-comment-accounts.py --serial emulator-5554
```

On the same signed APK, the Android 6 system notification opened the receiving
account while another account was active. The inbox test read, sent, and
reported messages, blocked the sender, and opened both directions of post and
comment vote history. The media test switched themes, posted a WebM video,
picked a PNG through Android’s Documents picker, and submitted it in a
comment. The local instance verified both files’ bytes and the comment body.

On Android 15 the same APK also passed same-instance author selection,
cross-instance replies, draft recovery, and posting from the thread toolbar.
The test worker peaked at 2.2 GiB and used no swap.

On Android 17 the AOSP automated test image booted and installed the signed
APK. A package-scoped launcher intent did not resolve. A separate boot showed
the package recorded as installed for the owner but returned no launcher
activity during startup. The follow-up emulator runs hit a boot timeout or
the VM’s memory-pressure limit before the launcher could be verified. Android
17 startup, messaging, and posting remain open device checks.

On December 18 a debug build passed the Markdown test on the Android 15
automated test image at 480×800. The test checks:
- the feed preview: plain text, with no spoiler content;
- the post body: superscript, subscript, `~5 minutes` text, a sourcehut URL,
  HTML shown as typed, and a spoiler that opens and closes on tap;
- a comment whose spoiler holds a paragraph and a list;
- the composer toolbar writing `^2^`, `~x~` and a spoiler block, and the
  preview hiding that spoiler until tapped;
- a spoiler in the private message list and in the conversation.

The same test on 0.2.0-alpha2 found these problems:
- the feed preview showed raw Markdown, spoiler content included;
- `~5 minutes, maybe ~10` became subscript;
- a sourcehut link lost its tildes;
- `<user>` disappeared;
- the private message list showed the spoiler as text.

```sh
python3 tools/tests/release-markdown.py --serial emulator-5554
```

Also on December 18, a debug build targeting API 35 was checked on the Android 15
Google APIs image with screenshots, with the immersive interface on:
- the feed, post detail, comments, the comment composer with the keyboard open,
  the Markdown preview, the inbox, login, account settings, community browsing
  and editing, moderation and uploaded images all kept their toolbars below the
  status bar and their content above the gesture bar and the keyboard;
- the screen smoke test also passed on Android 6, with no doubled padding.

Still open on a device:
- Android 15 with the immersive interface off;
- the Settings pages;
- the media viewers.

The Google APIs image ran at the job's 4 GiB memory cap during these runs, so
repeated runs there were unreliable.

A separate read-only check on lemmy.ml and lemmy.world resolved the same public
post and comment on both servers. Their canonical URLs matched, while the
numeric IDs on each server differed. The Android tests use the same response
shape in their local fixtures for submissions.
[Lemmy 0.19 ResolveObjectResponse](https://join-lemmy.org/lemmy-js-client-docs/v0.19/interfaces/ResolveObjectResponse.html)

On December 19 the debug build passed 61 JVM tests, among them new ones for
download names and types, Imgur IDs and the Redgifs token flow. On the Android
15 test device the smoke test checked that clearing the search hides community
suggestions, that an NSFW post opened directly shows only the sensitive content
warning and that Leave closes it, and that an image the post names `.jpg`,
behind a pict-rs URL ending in `.webp` and sent as PNG, downloads as
`sample-7.png` with the type `image/png`. The comment and Markdown device tests
passed. On the full Android 15 system image the image viewer's action bar sits
below the status bar, and its Download action saves the file.

On December 22 the comment device test on Android 15 also covered swipe
actions: a short drag does nothing, a full swipe votes once and the comment
slides back. It checked them with the system's animations turned off, with
swiping between posts turned on, and in the saved comments next to another
tab. The same test opens a post without the home screen first. On the full
Android 15 system image the video viewer's controls sit above the navigation
bar.

On December 23 the debug build with the fixes above passed 72 JVM tests and these
device tests on the Android 15 test image:

```sh
python3 tools/tests/release-videos.py --serial emulator-5554
python3 tools/tests/release-image-fallback.py --serial emulator-5554
python3 tools/tests/release-profiles.py --serial emulator-5554
python3 tools/tests/release-crash-reports.py --serial emulator-5554
```

- Videos: landscape, upright and square samples have their own shape in the
  feed and in the post itself, the sound button is there, and a tap plays the
  video in full screen. The test covers all three card layouts.
- Images: an old error from a cache is passed without another server; the feed,
  a post and the image viewer ask before another server is contacted; the
  setting works at once. The local server counted every request.
- Profiles: a PeerTube channel and a Mastodon user show their details and
  picture after two requests each, and turning the phone with both open rotates
  them once.
- Crash reports: the report holds no personal details, and reporting opens
  GitHub. Saving and sharing need a file picker and a share sheet, so that part
  ran on the full Android 15 system image.

The comment, Markdown and screen smoke tests passed as well. The Markdown test
now also taps links in tables and opens the reply screen, a sidebar and the
composer's preview with a table.
