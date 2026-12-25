package eu.toldi.infinityforlemmy.user

import java.time.DateTimeException
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** What the day on which somebody joined Lemmy says about them, as a sign to stand at their name. */
object AccountAge {
    private const val NEW_FOR_DAYS = 30

    /**
     * A cake on every anniversary, as on Lemmy's website, and for new accounts how many days they have been there.
     *
     * @param joined the day, as in "2023-06-30". It is the same one everywhere, whatever the time zone.
     * @return "" if there is nothing to say
     */
    @JvmStatic
    fun describe(joined: String, marksNewAccounts: Boolean, today: LocalDate): String {
        val day = try {
            LocalDate.parse(joined)
        } catch (e: DateTimeException) {
            return ""
        }
        // Where the next day has not begun yet, somebody can have joined tomorrow.
        val age = ChronoUnit.DAYS.between(day, today).coerceAtLeast(0)
        return when {
            age <= NEW_FOR_DAYS -> if (!marksNewAccounts) "" else if (age == 0L) "👶 < 1 d" else "👶 $age d"
            // The day after the 28th of February stands for the 29th when there is none.
            LocalDate.of(today.year, day.month, 1).plusDays(day.dayOfMonth - 1L) == today -> "🍰"
            else -> ""
        }
    }
}
