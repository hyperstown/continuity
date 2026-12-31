package eu.toldi.infinityforlemmy.settings

import android.content.Context
import android.widget.TextView
import androidx.preference.Preference
import androidx.preference.PreferenceViewHolder
import com.google.android.material.card.MaterialCardView
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.activities.BaseActivity
import eu.toldi.infinityforlemmy.user.BasicUserInfo
import eu.toldi.infinityforlemmy.user.NamePlace
import eu.toldi.infinityforlemmy.user.NameSettings
import eu.toldi.infinityforlemmy.user.NameWriter
import eu.toldi.infinityforlemmy.utils.SharedPreferencesUtils
import java.time.LocalDate

/** A community and a person of the user's own instance and of another one, as they are named in a post. */
internal class NameExamples(context: Context, private val account: String?) : Preference(context) {
    private companion object {
        const val OTHER_INSTANCE = "lemmy.example"
    }

    init {
        layoutResource = R.layout.preference_name_examples
        isSelectable = false
    }

    /** Shows what the user has chosen now. */
    fun update() = notifyChanged()

    override fun onBindViewHolder(holder: PreferenceViewHolder) {
        super.onBindViewHolder(holder)
        val activity = BaseActivity.of(context) ?: return
        val settings = sharedPreferences ?: return
        val names = NameSettings.read(settings, account, NamePlace.LIST)
        val writer = NameWriter(activity, names)
        fun text(id: Int) = (holder.findViewById(id) as TextView).apply { activity.typeface?.let(::setTypeface) }

        (holder.itemView as MaterialCardView).setCardBackgroundColor(activity.customThemeWrapper.cardViewBackgroundColor)
        writer.writeCommunity(text(R.id.name_other_community), "Open Source", "opensource@$OTHER_INSTANCE")
        writer.writeAuthor(text(R.id.name_own_person), BasicUserInfo(1, "jane", "jane@${names.ownInstance}", null, "Jane Doe",
            LocalDate.now().minusDays(3).toString()), emptyList(), isBanned = false)
        writer.writeCommunity(text(R.id.name_own_community), "Pictures of Cats", "cats@${names.ownInstance}",
            settings.getBoolean(SharedPreferencesUtils.MARK_FOLLOWED_COMMUNITIES, false))
        writer.writeAuthor(text(R.id.name_other_person), BasicUserInfo(2, "daily_cat", "daily_cat@$OTHER_INSTANCE", null, "Daily Cat",
            isBot = true), emptyList(), isBanned = false)
    }
}
