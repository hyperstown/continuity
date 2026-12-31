package eu.toldi.infinityforlemmy.composer

import androidx.annotation.StringRes
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.post.Post
import eu.toldi.infinityforlemmy.utils.MagnetLink
import eu.toldi.infinityforlemmy.utils.MediaKind
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.json.JSONObject

/** A post as its author enters it, a new one or one to be changed. */
data class PostForm @JvmOverloads constructor(
    /** The post to change; 0 for a new one. */
    val postId: Int = 0,
    /** The full name of its community, or "" as long as none is chosen. */
    val community: String = "",
    val title: String = "",
    val link: String = "",
    /** Describes the picture to those who cannot see it. */
    val altText: String = "",
    /** The address of a picture that stands for the link; "" for the one that the linked page names. */
    val thumbnail: String = "",
    val text: String = "",
    val isNsfw: Boolean = false,
    /** The instance's number for the language that the author chose. With null, the instance chooses for a new post, and a change keeps the language. */
    val languageId: Int? = null,
    /** What its author said it is about. With null, they see all of the fields. */
    val type: PostType? = null,
) {
    val isNew get() = postId == 0

    /** Whether its author has not entered anything yet. */
    val isEmpty get() = listOf(title, link, altText, text).all(String::isBlank)

    /** The link as the instance takes it: "" without one, null if it cannot be one. */
    val address: String?
        get() {
            val typed = link.trim()
            return when {
                typed.isEmpty() -> ""
                MagnetLink.isOne(typed) -> typed
                typed.any(Char::isWhitespace) -> null
                "://" in typed -> typed.takeIf { it.toHttpUrlOrNull() != null }
                // Without a scheme, only something like "example.org/page" can be meant as an address.
                else -> "https://$typed".takeIf { it.toHttpUrlOrNull()?.host?.contains('.') == true }
            }
        }

    /** What it is about if its author did not say so. */
    fun guessType() = when {
        link.isBlank() -> PostType.TEXT
        isMedia(link) -> PostType.MEDIA
        else -> PostType.LINK
    }

    /** A few words by which its author recognizes it. */
    val summary: String
        get() = listOf(title, text, link).map(String::trim).firstOrNull(String::isNotEmpty).orEmpty().lineSequence().first().let {
            if (it.length > MAX_SUMMARY) it.take(MAX_SUMMARY).trimEnd() + "…" else it
        }

    /** What the instance would not take, or null. */
    @StringRes
    fun findProblem(): Int? {
        val length = lengthOf(title)
        val address = address
        return when {
            community.isEmpty() -> R.string.select_a_community
            length == 0 -> R.string.title_required
            length < MIN_TITLE -> R.string.post_title_too_short
            length > MAX_TITLE -> R.string.post_title_too_long
            address == null -> R.string.post_link_invalid
            address.isEmpty() && type == PostType.LINK -> R.string.post_link_missing
            address.isEmpty() && type == PostType.MEDIA -> R.string.post_media_missing
            altText.codePointCount(0, altText.length) > MAX_ALT_TEXT -> R.string.post_description_too_long
            text.codePointCount(0, text.length) > MAX_TEXT -> R.string.post_text_too_long
            else -> null
        }
    }

    /**
     * The request that sends it.
     *
     * @param communityId the number that the author's instance has for the community
     */
    fun toRequest(communityId: Int): Map<String, Any> = buildMap {
        val link = address.orEmpty()
        put(if (isNew) "community_id" else "post_id", if (isNew) communityId else postId)
        put("name", oneLine(title))
        put("nsfw", isNsfw)
        languageId?.let { put("language_id", it) }
        for ((key, value) in listOf("url" to link, "body" to text.trimEnd(), "alt_text" to if (link.isEmpty()) "" else altText.trim())) {
            // A change keeps what is missing and removes what is empty.
            if (value.isNotEmpty() || !isNew) {
                put(key, value)
            }
        }
        if (link.isNotEmpty() && thumbnail.isNotBlank()) {
            // Also when it stays: the instance would look for a new one.
            put("custom_thumbnail", thumbnail.trim())
        }
    }

    fun toJson(): JSONObject = JSONObject()
        .put("post", postId).put("community", community).put("title", title).put("link", link)
        .put("alt_text", altText).put("thumbnail", thumbnail).put("text", text).put("nsfw", isNsfw)
        .putOpt("language", languageId).putOpt("type", type?.name)

    companion object {
        const val MIN_TITLE = 3
        const val MAX_TITLE = 200
        private const val MAX_ALT_TEXT = 1500
        private const val MAX_TEXT = 50_000
        private const val MAX_SUMMARY = 60

        /** The beginning of a post that repeats another one: the address of that and what it said. All clients write it like this. */
        private val CROSSPOST = Regex("\\Across-posted from: \\S+\\s*(?:>.*\\n?)*")
        private val ADDRESS = Regex("(?:https?://|magnet:\\?)\\S+")

        /** A title as the instance takes it: without line breaks, which can only have been pasted. */
        private fun oneLine(title: String) = title.trim().replace(Regex("\\s*\\n\\s*"), " ")

        /** How many characters the instance will count in this title. */
        fun lengthOf(title: String) = oneLine(title).let { it.codePointCount(0, it.length) }

        /** Whether it is a picture or a video. What instances keep for their users is, whatever it is called. */
        @JvmStatic
        fun isMedia(address: String) = MediaKind.of(null, address.trim()) != MediaKind.NONE || "/pictrs/image/" in address

        @JvmStatic
        fun fromJson(json: JSONObject) = PostForm(json.optInt("post"), json.optString("community"),
            json.optString("title"), json.optString("link"), json.optString("alt_text"),
            json.optString("thumbnail"), json.optString("text"), json.optBoolean("nsfw"),
            if (json.has("language")) json.getInt("language") else null, PostType.values().find { it.name == json.optString("type") })

        @JvmStatic
        fun edit(post: Post) = PostForm(postId = post.id, community = post.subredditNamePrefixed, title = post.title, link = post.link,
            altText = if (post.link.isEmpty()) "" else post.altText.orEmpty(), thumbnail = post.thumbnailUrl, text = post.selfText,
            isNsfw = post.isMarkedAsNSFW)

        /** The same post for another community. What repeats another post already goes back to that one. */
        @JvmStatic
        fun crosspost(post: Post): PostForm {
            val text = CROSSPOST.find(post.selfText)?.value
                ?: ("cross-posted from: ${post.permalink}\n\n" + post.selfText.trim().replace(Regex("^", RegexOption.MULTILINE), "> "))
            // The other community may not allow posts without a language, which have the number 0.
            return edit(post).copy(postId = 0, community = "", text = text.removeSuffix("> ").trim(), languageId = post.languageId.takeIf { it != 0 })
        }

        /** What another app shares: an address becomes the link, and other words the title if they can be one. */
        @JvmStatic
        fun share(text: String, title: String?): PostForm {
            val subject = title.orEmpty().trim().take(MAX_TITLE)
            val found = ADDRESS.findAll(text).singleOrNull()?.value ?: return PostForm(title = subject, text = text.trim())
            // The point after an address is not a part of it, nor are the parentheses around it.
            val address = found.trimEnd('.', ',', ';', ':', '!', '?', '"', '\'').let { if ('(' in it) it else it.trimEnd(')') }
            val words = text.replace(found, "").replace(Regex(" {2,}"), " ").trim().removeSuffix("(").trimEnd()
            val isTitle = subject.isEmpty() && words.length in MIN_TITLE..MAX_TITLE && '\n' !in words
            return PostForm(title = if (isTitle) words else subject, link = address, text = if (isTitle || words == subject) "" else words)
        }
    }
}
