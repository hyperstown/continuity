package eu.toldi.infinityforlemmy.moderation

import org.json.JSONObject

/** What waits for the current account as a moderator: open reports, and for administrators people who want to join the instance. */
data class OpenCases(val posts: Int, val comments: Int, val messages: Int, val applications: Int) {
    val all get() = posts + comments + messages + applications

    /** @param body the answer to a question that only administrators can ask */
    fun withApplications(body: String) = copy(applications = JSONObject(body).getInt("registration_applications"))

    companion object {
        @JvmField
        val NONE = OpenCases(0, 0, 0, 0)

        @JvmStatic
        fun readReports(body: String): OpenCases {
            val counts = JSONObject(body)
            return OpenCases(counts.getInt("post_reports"), counts.getInt("comment_reports"), counts.optInt("private_message_reports"), 0)
        }
    }
}
