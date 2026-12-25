package eu.toldi.infinityforlemmy.site

import eu.toldi.infinityforlemmy.utils.JSONUtils
import org.json.JSONArray
import org.json.JSONObject

/**
 * Another instance that the current one knows.
 *
 * @property software such as "lemmy 0.19.21"; null if nobody knows
 * @property isBlocked whether the administrators have cut it off
 */
data class LinkedInstance(val id: Int, val domain: String, val software: String?, val isBlocked: Boolean) {
    companion object {
        /** Reads the instances in the order of their names. There are none if the current one keeps to itself. */
        @JvmStatic
        fun read(body: String): List<LinkedInstance> {
            val lists = JSONObject(body).optJSONObject("federated_instances") ?: return emptyList()
            return (read(lists.optJSONArray("linked"), false) + read(lists.optJSONArray("blocked"), true)).sortedBy { it.domain }
        }

        private fun read(list: JSONArray?, areBlocked: Boolean) = List(list?.length() ?: 0) { index ->
            val instance = list!!.getJSONObject(index)
            val software = JSONUtils.text(instance, "software") + " " + JSONUtils.text(instance, "version")
            LinkedInstance(instance.getInt("id"), instance.getString("domain"), software.trim().ifEmpty { null }, areBlocked)
        }

        /** The instances whose names have a text in them. */
        @JvmStatic
        fun find(instances: List<LinkedInstance>, text: String, areBlocked: Boolean): List<LinkedInstance> =
            instances.filter { it.isBlocked == areBlocked && it.domain.contains(text.trim(), ignoreCase = true) }
    }
}
