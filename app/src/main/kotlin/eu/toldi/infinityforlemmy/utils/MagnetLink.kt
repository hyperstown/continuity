package eu.toldi.infinityforlemmy.utils

import java.net.URLDecoder

/** The links of BitTorrent, which Lemmy's documentation suggests for large files. They name no website, but often the file. */
object MagnetLink {
    private const val START = "magnet:?"
    private const val NAME = "dn="

    @JvmStatic
    fun isOne(address: String) = address.startsWith(START)

    /** What it downloads, or null if it is no such link or does not say. */
    @JvmStatic
    fun nameOf(address: String): String? {
        val name = address.takeIf(::isOne)?.substring(START.length)?.split('&')?.find { it.startsWith(NAME) } ?: return null
        return try {
            URLDecoder.decode(name.substring(NAME.length), "UTF-8").trim().takeIf(String::isNotEmpty)
        } catch (e: IllegalArgumentException) {
            null
        }
    }
}
