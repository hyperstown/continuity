package eu.toldi.infinityforlemmy.composer

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import eu.toldi.infinityforlemmy.R

/** What a new post is about. Each type has a form with only what belongs to it. */
enum class PostType(@DrawableRes val icon: Int, @StringRes val title: Int) {
    TEXT(R.drawable.ic_text_24dp, R.string.bottom_sheet_post_text),
    LINK(R.drawable.ic_link, R.string.bottom_sheet_post_link),
    MEDIA(R.drawable.ic_image_24dp, R.string.post_type_image_or_video),
}
