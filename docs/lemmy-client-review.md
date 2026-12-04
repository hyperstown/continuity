# Lemmy client review

Continuity keeps Eternity’s native Android interface. This review compares its
Lemmy workflows with Voyager `aa0e587`, the upstream main revision inspected
on December 4, 2026. Voyager’s Android, iOS, desktop, and web apps share the
same client features. The comparison below tracks the Android workflows.

[Voyager source](https://github.com/aeharding/voyager/tree/aa0e58796585eb6cd9ccb14a018a55faf581c204)
· [Voyager routes](https://github.com/aeharding/voyager/tree/aa0e58796585eb6cd9ccb14a018a55faf581c204/src/routes/pages)
· [Lemmy 0.19 client API](https://join-lemmy.org/lemmy-js-client-docs/v0.19/classes/LemmyHttp.html)

## Feature coverage

| Workflow | Continuity |
| --- | --- |
| Feeds and communities | Local, All, and subscription feeds with paging, sorting, subscriptions, favorites, and grouped community feeds. Voyager’s community exploration, cross-instance discovery, and combined feed behavior still need comparison and testing. |
| Search and links | Post, comment, user, and community search. Existing Lemmy link resolution and sharing. Shared URL titles now use Android’s title or subject. Test searches and links on an instance other than the signed-in account’s. |
| Sign-in and accounts | Multiple accounts, an optional two-factor code, and scoped requests to the selected instance. The form accepts a custom instance port. Voyager’s sign-up, server discovery, and registration flows are missing. |
| Posts | Text, links, images, and video uploads on servers that accept them. The media composer also handles Android shares. Authors can add or edit media descriptions, and readers can open them from the post menu. Upload management, progress, cancellation, and cleanup of abandoned media still need work. |
| Comments | Replies, edit and delete, Markdown images, sorting, collapsing, filtering, and single-thread viewing. Voyager’s controls for new-comment highlighting, jump navigation, and per-community sort preferences still need comparison. |
| Votes and saved items | Post and comment voting, saved items, and separate upvote and downvote history. Test the history filters on a signed-in Lemmy 0.19 account. |
| Hidden posts and read state | Hide and unhide from post details and browse the posts hidden by this app from the account drawer. Guest hiding is local. Signed-in hiding also updates the instance. The list is local to each account and instance. Local multi-community filtering, undo, swipe actions, and the complete read/hide settings still need work. |
| User and instance controls | Profiles, reports, and lists for blocked users, communities, and instances. Voyager’s user tags, vote tracking, source links, and tracking controls are missing. |
| Inbox | Replies, mentions, and private messages have separate tabs and background notifications. Taps carry the receiving account and open the reply or the corresponding inbox tab. Conversation threads and grouped read state still need work. |
| Moderation | Existing report actions. Voyager’s moderator report queue, mod log, and full post, comment, and user moderation workflows are missing. |
| Appearance and navigation | Eternity’s feed layouts, gestures, filtering, and customization with Infinity’s dark and AMOLED palettes. Compare the remaining Voyager controls for media, layouts, accessibility, and tablets. Continuity’s Android layout remains based on Eternity. |
| Device access and preferences | Biometric launch protection and local settings backup. Voyager’s full backup coverage, settings sharing, and biometric timeout behavior still need comparison. |
| Server support | Lemmy 0.19 is the implemented API. Voyager’s Lemmy 1.0 and PieFed support require additional client adapters. |

Lemmy’s `show_hidden` option includes ordinary posts alongside hidden posts. The
app keeps the IDs of posts hidden through Continuity so that the Hidden posts
screen can page directly through those posts. Ordinary feeds can also honor
server-side hiding for signed-in accounts.
[Lemmy post list implementation](https://github.com/LemmyNet/lemmy/blob/0.19.21/crates/db_views/src/post_view.rs)
· [HidePost](https://join-lemmy.org/lemmy-js-client-docs/v0.19/interfaces/HidePost.html)

The review uses the stable 0.19.21 server, the v0.19 request types for vote
filters and media descriptions, and the v4 migration guide for Lemmy 1.0.
[Lemmy 0.19.21](https://github.com/LemmyNet/lemmy/releases/tag/0.19.21)
· [GetPosts](https://join-lemmy.org/lemmy-js-client-docs/v0.19/interfaces/GetPosts.html)
· [GetComments](https://join-lemmy.org/lemmy-js-client-docs/v0.19/interfaces/GetComments.html)
· [CreatePost](https://join-lemmy.org/lemmy-js-client-docs/v0.19/interfaces/CreatePost.html)
· [Media API](https://join-lemmy.org/docs/contributors/04-api.html#images)
· [API v4 upgrade guide](https://join-lemmy.org/docs/contributors/09-api-v4.html)

## Infinity sync

Continuity started from Eternity `55bbef25`. The Infinity `master` branch was
fetched through `17649df5`, with 1,234 commits since the common ancestor
`d0a9d9af`. Continuity takes the applicable Android changes with Lemmy-specific
request and storage code retained.

The [commit inventory](infinity-commit-audit.tsv) records every commit in that
range. It includes a metadata pass over titles and changed paths, and records
the patch-level decisions made so far. Rows marked Review still need patch-level
inspection. Reddit-related rows with shared Android changes also need a look
at those shared hunks before they can be ruled out.

| Upstream area | Decision |
| --- | --- |
| Build and palette | The initial port brought across AGP, Gradle, compatible library updates, and dark and AMOLED color values. |
| Sharing and media | Ported shared-link titles, video screen timeout, GIF and bitmap stream cleanup, and media-download response cleanup. Continuity’s media shares use its Lemmy composer. |
| Paging | Adopted the independent page result used by Infinity to avoid retaining a mutable list view. Post lists use Lemmy’s API and local filters. |
| Filters and sorting | Merged title filters keep every configured pattern. The comment sort picker handles missing sort state. |
| Account notifications | Continuity already handles account-aware routing for reply notifications. Infinity’s Reddit Mod Mail implementation uses a different server API. |
| Video tracks | Continuity already checks that a second audio track exists before selecting it. |
| Newer Android changes | Target SDK, insets, storage, and background scheduling changes need their respective platform tests. The Android 17 phone emulator exceeded the development VM’s memory budget. |
| Larger refactors | Media3 upgrades, binding migration, post-detail state management, and UI restructuring need a file-level review of their dependencies and Lemmy behavior. |

## Verification

The December 4 debug build passed the guarded Gradle build. The compiled client
passed local HTTP checks for scoped sign-in, a custom instance port, hide and
unhide, media description serialization, the vote filter, and replies, mentions,
and private messages. The memory guard stopped both Android 6 emulator runs
during installation. Those HTTP checks do not cover the Android UI or
notification delivery.
