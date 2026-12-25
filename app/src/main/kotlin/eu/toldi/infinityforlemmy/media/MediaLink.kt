package eu.toldi.infinityforlemmy.media

import android.os.Parcel
import android.os.Parcelable
import eu.toldi.infinityforlemmy.utils.DownloadFileName
import eu.toldi.infinityforlemmy.utils.MediaKind
import okhttp3.HttpUrl
import java.util.Locale

/** What a link leads to, if the app can show it without a browser. */
sealed class MediaLink {
    /** The thing itself. */
    data class File(val media: Media) : MediaLink()

    /** A page whose website has to be asked for its files. */
    data class Page(val website: Website, val id: String) : MediaLink(), Parcelable {
        private constructor(parcel: Parcel) : this(Website.valueOf(parcel.readString()!!), parcel.readString()!!)

        override fun writeToParcel(parcel: Parcel, flags: Int) {
            parcel.writeString(website.name)
            parcel.writeString(id)
        }

        override fun describeContents() = 0

        companion object {
            @JvmField
            val CREATOR = object : Parcelable.Creator<Page> {
                override fun createFromParcel(parcel: Parcel) = Page(parcel)

                override fun newArray(size: Int) = arrayOfNulls<Page>(size)
            }
        }
    }

    /** @property isVideo whether there is nothing but one video on its pages */
    enum class Website(val isVideo: Boolean) {
        REDGIFS(true), STREAMABLE(true), IMGUR(false), IMGUR_ALBUM(false), IMGUR_GALLERY(false)
    }

    companion object {
        private val STREAMABLE_PATH = Regex("/(?:[eos]/)?([A-Za-z0-9_]+)/?")

        /**
         * @param contentType what the server says about it, if that is known
         * @return null if it is only something for a browser
         */
        @JvmStatic
        fun read(address: HttpUrl, contentType: String?): MediaLink? {
            val isImgur = address.isOn("imgur.com")
            val kind = MediaKind.of(contentType, address.toString())
            if (kind == MediaKind.VIDEO && isImgur) {
                // Its .gifv addresses are pages with a video of the same name.
                val video = address.newBuilder().encodedPath(address.encodedPath.replace(Regex("\\.gifv$", RegexOption.IGNORE_CASE), ".mp4")).build()
                return file(video, kind, "imgur-")
            } else if (kind != MediaKind.NONE) {
                return file(address, kind)
            }
            val path = address.pathSegments.filter { it.isNotEmpty() }
            return when {
                address.isOn("streamable.com") ->
                    STREAMABLE_PATH.matchEntire(address.encodedPath)?.let { Page(Website.STREAMABLE, it.groupValues[1]) }
                address.isOn("redgifs.com") && path.size == 2 && path[0].lowercase(Locale.ROOT) in listOf("watch", "ifr") ->
                    // Some links name the size after the id.
                    Page(Website.REDGIFS, path[1].substringBefore('-').lowercase(Locale.ROOT))
                isImgur && path.size == 1 -> Page(Website.IMGUR, readImgurId(path[0]))
                isImgur && path.size == 2 -> when (path[0].lowercase(Locale.ROOT)) {
                    "gallery" -> Page(Website.IMGUR_GALLERY, readImgurId(path[1]))
                    "a", "album" -> Page(Website.IMGUR_ALBUM, readImgurId(path[1]))
                    else -> null
                }
                else -> null
            }
        }

        private fun HttpUrl.isOn(website: String) = host == website || host.endsWith(".$website")

        private fun file(address: HttpUrl, kind: MediaKind, namePrefix: String = ""): File {
            val name = DownloadFileName.fromUrl(address.toString(), if (kind == MediaKind.VIDEO) "video.mp4" else "image")
            return File(Media(address.toString(), kind, namePrefix + name, ""))
        }

        /** The id can follow a title: funny-cat-AbC123 is AbC123. */
        private fun readImgurId(segment: String) = segment.substringAfterLast('-').ifEmpty { segment }
    }
}
