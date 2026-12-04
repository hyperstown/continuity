# Lemmy client review

Continuity started from Eternity `55bbef25`. The first sync reviewed Infinity
`9a0e248c` against the common ancestor `d0a9d9af`. Continuity adopts Infinity’s
AGP and Gradle versions, library updates that apply to both clients, and the
neutral dark and AMOLED palettes. Eternity’s Lemmy request and view layers form
the basis of the app.

Voyager `aa0e587` provides a reference for instance uploads, vote history, the
inbox, and moderation. The official v0.19 client types describe separate vote
filters for posts and comments. The v0.19 media route accepts multipart data on
the account’s instance. Upload size and format limits are set by that instance.
[Voyager source](https://github.com/aeharding/voyager/tree/aa0e58796585eb6cd9ccb14a018a55faf581c204)
· [GetPosts](https://join-lemmy.org/lemmy-js-client-docs/v0.19/interfaces/GetPosts.html)
· [GetComments](https://join-lemmy.org/lemmy-js-client-docs/v0.19/interfaces/GetComments.html)
· [Media API](https://join-lemmy.org/docs/contributors/04-api.html#images)

| Area | Continuity |
| --- | --- |
| Image and video submissions | Stream files to pict-rs using the selected account. A post links the uploaded media. |
| Images in comments | Insert uploaded image Markdown from the comment and edit-comment toolbar. |
| Account-aware notifications | Poll replies for each signed-in account. Reply and inbox taps carry that account’s identity. |
| Personal vote history | Show separate post and comment lists for upvotes and downvotes. |
| Post visibility | Add the instance’s hide and unhide actions and a filtered hidden-post view. |
| Media editing | Add image alt text, upload progress and cancellation, and cleanup of abandoned uploads. |
| Inbox | Extend background checking to mentions and private messages, and review conversation grouping and read state. |
| Moderation | Compare moderation queues, report handling, and mod logs against current Lemmy capabilities. |
| Lemmy 1.0 | Add a versioned v4 client for account endpoints, media, cursor pagination, and unified notifications. [API v4 upgrade guide](https://join-lemmy.org/docs/contributors/09-api-v4.html) |

Lemmy 0.19.21 was the latest stable server release during the initial review.
The v4 guide provides the migration path for Lemmy 1.0.
[Release 0.19.21](https://github.com/LemmyNet/lemmy/releases/tag/0.19.21)
