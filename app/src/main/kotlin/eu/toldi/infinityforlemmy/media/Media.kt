package eu.toldi.infinityforlemmy.media

import android.os.Parcel
import android.os.Parcelable
import eu.toldi.infinityforlemmy.post.Post
import eu.toldi.infinityforlemmy.utils.DownloadFileName
import eu.toldi.infinityforlemmy.utils.MediaKind

/**
 * A picture, an animation or a video.
 *
 * @property kind what it is, as far as its address tells. Some pictures turn out to move.
 * @property fileName what to save it as. Its ending is put right once the file is there.
 * @property caption what its author says about it, or nothing
 */
data class Media(val address: String, val kind: MediaKind, val fileName: String, val caption: String) : Parcelable {
    private constructor(parcel: Parcel) :
        this(parcel.readString()!!, MediaKind.valueOf(parcel.readString()!!), parcel.readString()!!, parcel.readString()!!)

    override fun writeToParcel(parcel: Parcel, flags: Int) {
        parcel.writeString(address)
        parcel.writeString(kind.name)
        parcel.writeString(fileName)
        parcel.writeString(caption)
    }

    override fun describeContents() = 0

    companion object {
        /** What a text shows, which is a picture unless the address says something else. */
        @JvmStatic
        fun inText(address: String, description: String?): Media {
            val kind = MediaKind.of(null, address).takeIf { it != MediaKind.NONE } ?: MediaKind.IMAGE
            return Media(address, kind, DownloadFileName.fromUrl(address, "image.jpg"), description.orEmpty())
        }

        /** What the post shows. That is nothing as long as it has to be looked up. */
        fun of(post: Post): List<Media> {
            val name = "${post.communityInfo.name}-${post.id}"
            val caption = post.altText.orEmpty()
            return when (post.postType) {
                Post.IMAGE_TYPE -> listOf(Media(post.url, MediaKind.IMAGE, "$name.jpg", caption))
                Post.GIF_TYPE -> listOf(Media(post.videoUrl!!, MediaKind.GIF, "$name.gif", caption))
                Post.VIDEO_TYPE -> listOfNotNull(post.videoUrl?.let { Media(it, MediaKind.VIDEO, "$name.mp4", caption) })
                Post.GALLERY_TYPE -> post.gallery
                else -> emptyList()
            }
        }

        @JvmField
        val CREATOR = object : Parcelable.Creator<Media> {
            override fun createFromParcel(parcel: Parcel) = Media(parcel)

            override fun newArray(size: Int) = arrayOfNulls<Media>(size)
        }
    }
}
