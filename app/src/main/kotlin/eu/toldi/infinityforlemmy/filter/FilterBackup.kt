package eu.toldi.infinityforlemmy.filter

import com.google.gson.Gson
import com.google.gson.JsonObject
import com.google.gson.JsonParser

/**
 * Reads the filters of a backup. Versions before 0.2.0-alpha6 kept the places of the filters in a file of their own, the
 * types of posts that pass instead of the others, and -1 for no limit.
 */
object FilterBackup {
    /** @param oldPlaces what the other file contains; null if there is none */
    @JvmStatic
    fun <T : Filter> read(filters: String, oldPlaces: String?, type: Class<T>): List<T> {
        val places = oldPlaces?.let(::readArray).orEmpty().groupBy { it["name"].asString }
        return readArray(filters).map { json ->
            Gson().fromJson(json, type).also { filter ->
                if (!json.has("places")) {
                    renew(filter, json, places[filter.name].orEmpty().map(::readPlace))
                }
            }
        }
    }

    private fun readArray(text: String): List<JsonObject> = JsonParser.parseString(text).asJsonArray.map { it.asJsonObject }

    private fun renew(filter: Filter, json: JsonObject, places: List<Pair<Int, String?>>) {
        filter.minScore = filter.minScore?.takeIf { it >= 0 }
        filter.maxScore = filter.maxScore?.takeIf { it >= 0 }
        if (filter !is PostFilter) {
            // They applied everywhere unless communities were chosen.
            filter.places = if (places.isEmpty()) FilterPlace.EVERYWHERE
                else FilterPlace.write(places.map { (_, name) -> FilterPlace(FilterPlace.Kind.COMMUNITY, name) })
            return
        }
        filter.places = FilterPlace.write(places.mapNotNull { (usage, name) -> USAGES[usage]?.let { FilterPlace(it, name) } })
        filter.minComments = filter.minComments?.takeIf { it >= 0 }
        filter.maxComments = filter.maxComments?.takeIf { it >= 0 }
        for (type in PostFilter.Type.entries) {
            val name = type.name.lowercase().replaceFirstChar(Char::uppercase)
            if (json["contain${name}Type"]?.asBoolean == false) {
                filter.exclude(type)
            }
        }
    }

    private fun readPlace(json: JsonObject) = json["usage"].asInt to json["nameOfUsage"].asString.takeIf { it != "--" }

    private val USAGES = mapOf(1 to FilterPlace.Kind.HOME, 2 to FilterPlace.Kind.COMMUNITY, 3 to FilterPlace.Kind.PERSON,
        4 to FilterPlace.Kind.GROUP, 5 to FilterPlace.Kind.SEARCH)
}
