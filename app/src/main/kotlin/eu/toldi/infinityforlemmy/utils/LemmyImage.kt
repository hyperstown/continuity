package eu.toldi.infinityforlemmy.utils

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/** Asks an instance for the pictures it serves in the format and size they are needed in. Others stay as they are. */
object LemmyImage {
    /** The longest side of a round icon next to a name, in pixels. */
    const val ICON = 96

    /** The longest side of the small picture next to a post's title, in pixels. */
    const val PREVIEW = 256

    /** The longest side of what stands in for a video until it plays, in pixels. */
    const val STILL = 640

    /** The whole picture in the format in which Lemmy's own website loads it, which makes it a much smaller download. */
    @JvmStatic
    fun compressed(address: String): String = convert(address, null)

    /** The picture scaled down until neither side is longer than size pixels. */
    @JvmStatic
    fun thumbnail(address: String, size: Int): String = convert(address, size)

    /** The first picture of a video, no larger than size pixels, or null if only the video itself has it. */
    @JvmStatic
    fun still(video: String, size: Int): String? = convert(video, size).takeIf { it != video }

    private fun convert(address: String, size: Int?): String {
        val url = address.toHttpUrlOrNull() ?: return address
        val isServedByLemmy = url.encodedPath.startsWith("/pictrs/image/") || url.encodedPath == "/api/v3/image_proxy"
        if (!isServedByLemmy || url.queryParameter("format") != null || url.queryParameter("thumbnail") != null) {
            return address
        }
        val converted = url.newBuilder().addQueryParameter("format", "webp")
        size?.let { converted.addQueryParameter("thumbnail", it.toString()) }
        return converted.build().toString()
    }
}
