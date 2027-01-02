package eu.toldi.infinityforlemmy.user

import android.os.Parcel
import android.os.Parcelable
import eu.toldi.infinityforlemmy.utils.JSONUtils
import eu.toldi.infinityforlemmy.utils.LemmyUtils
import java.time.Instant
import java.time.ZoneId
import org.json.JSONException
import org.json.JSONObject

/**
 * Who has written something, as far as the instance says so along with it.
 *
 * @property joined the day on which they came to Lemmy, where the user is, as in "2023-06-30", or "" if that is not known
 */
data class BasicUserInfo @JvmOverloads constructor(
    val id: Int,
    val username: String,
    val qualifiedName: String,
    val avatar: String?,
    val displayName: String,
    val joined: String = "",
    val isBot: Boolean = false,
) : Parcelable {
    constructor(parcel: Parcel) : this(parcel.readInt(), parcel.readString()!!, parcel.readString()!!, parcel.readString(), parcel.readString()!!,
        parcel.readString()!!, parcel.readInt() != 0)

    override fun writeToParcel(parcel: Parcel, flags: Int) {
        parcel.writeInt(id)
        parcel.writeString(username)
        parcel.writeString(qualifiedName)
        parcel.writeString(avatar)
        parcel.writeString(displayName)
        parcel.writeString(joined)
        parcel.writeInt(if (isBot) 1 else 0)
    }

    override fun describeContents() = 0

    companion object CREATOR : Parcelable.Creator<BasicUserInfo> {
        override fun createFromParcel(parcel: Parcel) = BasicUserInfo(parcel)

        override fun newArray(size: Int): Array<BasicUserInfo?> = arrayOfNulls(size)

        /** @param person what Lemmy says about people wherever it names them */
        @JvmStatic
        @Throws(JSONException::class)
        fun read(person: JSONObject): BasicUserInfo {
            val name = person.getString("name")
            return BasicUserInfo(person.getInt("id"), name, LemmyUtils.fullName(name, person.getString("actor_id")),
                JSONUtils.text(person, "avatar"), JSONUtils.text(person, "display_name", name), readDay(JSONUtils.text(person, "published", "")),
                person.optBoolean("bot_account"))
        }

        private fun readDay(time: String): String {
            val millis = LemmyUtils.dateStringToMills(time)
            return if (millis == 0L) "" else Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalDate().toString()
        }

        /** Reads the person whom the instance was asked for. */
        @Throws(JSONException::class)
        fun readAnswer(body: String) = read(JSONObject(body).getJSONObject("person_view").getJSONObject("person"))
    }
}
