# Lemmy client review

What Continuity can do, compared with Lemmy's website and Voyager, and how that
is checked. Open work is in the [roadmap](roadmap.md).

Compared with:
- Lemmy 0.19.21, its [server
  source](https://github.com/LemmyNet/lemmy/tree/0.19.21) and
  [API](https://join-lemmy.org/lemmy-js-client-docs/v0.19/classes/LemmyHttp.html);
- its website, [lemmy-ui](https://github.com/LemmyNet/lemmy-ui) 0.19.22;
- Voyager 2.49.2 at
  [`33470c1`](https://github.com/aeharding/voyager/tree/33470c173cc29d4b899ec12b01e2cf40129c16b7)
  of December 14, 2026.

## What the app can do

| Area | Continuity |
| --- | --- |
| Feeds | Subscribed, Local and All, communities, profiles, and groups of communities that exist only on the device. All of Lemmy's orders; a new home feed starts with the account's default. The tabs of the home screen can be chosen. Card, compact and gallery layouts, thumbnails in four sizes, and a post that was crossposted appears once. Filters for posts and comments, with conditions for titles, texts, people, communities, instances and votes. |
| Posts | Voting, saving, hiding, marking as read by hand or while scrolling, sharing as a link or an image, reporting, crossposting. The screen of a post names its crossposts and shows the post it was made from. Actions can be put on short and long swipes. |
| Comments | Loaded as a tree with the depth that Lemmy allows, and further on demand. Folding, search, all of Lemmy's orders, single threads and the comments above them, new comments since the last visit, jumping between threads. Deleted and removed comments keep their place with a note. Links can appear once more below a comment, in rows that are easier to tap. |
| Texts | Lemmy's Markdown: spoilers, superscript and subscript, footnotes, ruby text, tables, links to people and communities, pictures, videos and sounds. HTML shows as typed. Code in a block that names its language is colored. Titles show emphasis and code. |
| Writing | Posts with link, picture or video, alternative text, and the suggested title of a page; comments, messages, and changes to all of them. A new post begins with its type, each with a form of its own, or with one form that has everything. Posts and comments can have a language. Uploads show their progress and can be cancelled. Pictures that the instance would refuse for their size or type are converted. What was not sent is kept as a draft. Writing with another account, on another instance, too. A notice if a link was posted already. Magnet links, named by what they download. |
| Pictures and videos | A viewer with zoom, galleries, captions, download, and sharing. Videos can play in the feed, one at a time, in their own shape. The next ones can be loaded in advance, and each file is loaded only once. If the image proxy of the instance fails, the app can ask the server that has the picture, after the user agreed. |
| Inbox | Replies, mentions and messages, together or apart, with conversations, notifications for every account, changing, deleting and reporting messages. The colors of messages can be chosen. |
| Search | Posts, comments, communities and people, also inside a community or a profile, in titles only, and by typed names and links. |
| Communities and instances | A browser for communities, making and editing them, their languages and moderators, details about an instance and those it is linked with. Blocks for people, communities and instances, also by name. |
| Moderation | Removing, locking, pinning, distinguishing, banning with an end and with the person's content, appointing moderators, reports, applications, who voted, purging, and the moderation log, which everybody can read for a person, a community, a post, a comment or the instance. Counts of open cases in the drawer. |
| Accounts | Several accounts, registration with its questions and captchas, two-factor authentication, and all of Lemmy's account settings, including export and import, and deleting the account. A page with everything that the account has uploaded, to look at it, to share its addresses or to delete it, also several files at once. |
| The device | Light, dark and AMOLED themes, own themes, the colors of the wallpaper, own fonts, how communities and people are named, app lock, backup and restore, an HTTP or SOCKS proxy for all traffic, crash reports without personal details. |

## Where it differs

From Voyager:
- Voyager also supports Lemmy 1.0 and PieFed. Continuity uses the API of Lemmy
  0.19.
- Voyager guesses the language of code. Continuity only colors blocks that
  name it.

From the website:
- Administrators cannot hide communities or change the settings of the instance
  in the app.
- The website embeds the players of other video sites. The app plays videos
  from Redgifs, Streamable and Imgur, and opens other sites in their own app or
  in a browser.
- The website writes some characters differently than typed, such as `(c)` or
  `--`. The app shows them as typed, as Voyager does.
- Custom emoji appear as pictures, but there is no list to choose them from.
- The website links to RSS feeds and shows the taglines of the instance above
  its home page.
- The website names the language of a post or comment beside its author. The
  app only shows it where one writes.

## Decisions that follow from Lemmy

- **Hidden posts.** Lemmy has no list of them: `show_hidden` only adds them to
  the other posts. The app therefore remembers what was hidden with it.
- **Read posts.** Lemmy marks a post as read whenever an account fetches it,
  votes on it or saves it. If the app is set not to mark opened posts, it
  fetches them without the account.
- **Comments.** With `max_depth` Lemmy sends at most 300 comments and ignores
  `page` and `limit`. The app says when there are more, and loads the answers
  below a comment on demand.
- **Search for a link** compares the whole address, so a link that was posted
  with other parameters is not found.
- **Names** include the instance unless the user hides it, because the same name
  can exist on several. They come from the address that the server gives, or from
  the name and the host if the address has another form, as with Mastodon or
  PeerTube. Bots have a mark.
- **Videos** from most instances only come as a whole, whatever part of a file
  the app asks for, and mostly with their index at the end. The app therefore
  loads such a file once and lets all players read from that copy. A WebM video
  plays as soon as its beginning is there, while others need the index. Until
  then, the app shows the still picture that the instance makes.
- **Languages.** If Lemmy names none for a community, every language of the
  instance is allowed there.
- **The account's token** is only sent to the account's own instance: in the
  `Authorization` header since Lemmy 0.19, and also in the request for 0.18.
- **Removing content with a ban** cannot be undone by lifting the ban, so the
  app says so and asks separately.
- **Feeds of several communities** do not exist in Lemmy 0.19. The app asks for
  each community and puts the posts in order itself.

## Infinity sync

Continuity started from Eternity `55bbef25`, which was based on Infinity for
Reddit. The [inventory](infinity-commit-audit.tsv) has a decision for each of
the 1,267 commits that Infinity made between then and `3214e19a` (9.0.0-beta2,
December 2026), with the reason.

Since then most of the code that came from Infinity and Eternity has been
rewritten for Lemmy or removed. That includes everything that talked to Reddit:
until December 19, 2026 a few leftover clients sent the account's Lemmy token
to `oauth.reddit.com`.

## How it is checked

`./gradlew :app:testDebugUnitTest` runs the tests that need no device. They
cover what is easy to get wrong without noticing: Lemmy's Markdown, addresses
and names, the comment tree, paging, filters and their migration, themes,
downloads, and reading what an instance answers.

The scripts in `tools/tests` use the app on a device, through the same
information that a screen reader gets, against a small imitation of a Lemmy
instance that they start themselves. They sign in to it, count its requests and
compare what arrives. They delete the app's data, so use an emulator:

```sh
export ANDROID_HOME="$HOME/Android/Sdk"
adb root
python3 tools/tests/release-posts.py --serial emulator-5554 --app io.github.hyperstown.continuity.debug
```

`--app` chooses the build and `--only STEP` runs a single step where a script
has several. The reader for the screen is compiled when it is first needed,
which takes a JDK and the build tools of the Android SDK.

| Script | What it checks |
| --- | --- |
| `release-feeds.py` | Lists of posts: paging, order, voting, saving, reading and hiding, swiping from post to post, a failing instance |
| `release-posts.py` | Posts in every layout, their menus, changing own posts, and that lists and the post's screen agree |
| `release-crossposts.py` | Crossposts in feeds, on a post's screen and while writing |
| `release-comments.py` | Threads, folding, search, orders, replies, swiping, locked posts, long discussions |
| `release-comment-accounts.py` | Replying with another account, also from another instance |
| `release-writing.py` | Writing and changing posts, comments and messages, uploads, drafts, mentions, shared links and files; `--complete-image` looks at messages above the keyboard |
| `release-markdown.py` | How Lemmy's Markdown looks, and the toolbar that writes it |
| `release-viewers.py` | The viewer for pictures; `--complete-image` adds what only a full system image shows |
| `release-videos.py` | Videos in the feed and in full screen, sound, failures, the proxy, starting early, loading files once and in advance |
| `release-image-fallback.py` | Pictures that the instance cannot load |
| `release-inbox.py` | Inbox, conversations and their colors, notifications; `--system-notification` opens one from the notification shade (Android 6) |
| `release-search.py` | Suggestions, results, search inside a community or profile, recent searches |
| `release-lists.py` | Blocks, instances, profiles, the community browser |
| `release-uploads.py` | What the user has uploaded: paging, the viewer, selecting, sharing and deleting |
| `release-names.py` | How communities and people are named, and the mark of bots |
| `release-profiles.py` | People and communities from other software than Lemmy |
| `release-groups.py` | Groups of communities |
| `release-filters.py` | Filters for posts and comments |
| `release-links.py` | Where links lead, and the browser in the app |
| `release-moderation.py` | Everything for moderators and administrators, and the log |
| `release-navigation.py` | Drawer, tabs, round button, bottom bar and the rail on wide screens |
| `release-sign-up.py` | Signing in and signing up: what the forms say about their fields, and the rules of an instance |
| `release-account-settings.py` | Accounts whose shown name differs from their name, and how many requests a start takes |
| `release-themes.py` | Choosing, making, sharing and deleting themes |
| `release-media.py` | Files chosen with the device's own picker; needs a full system image and `--video FILE` |
| `release-crash-reports.py` | Crash reports without personal details |
| `smoke-lemmy-screens.py` | Opens the account, community and moderation screens and saves screenshots to `--shots DIR` |

The checks run on the light Android 15 image without Google apps. What it
cannot show is looked at on the full Android 15 image. All except
`release-media.py`, which is made for that one, also pass on the light Android
17 image and on Android 6. There, a page first needs as much room as on the
light images, without a keyboard and beside the system's bars:

```sh
adb shell 'for i in $(ime list -s); do ime disable $i; done; wm size 480x881'
```
