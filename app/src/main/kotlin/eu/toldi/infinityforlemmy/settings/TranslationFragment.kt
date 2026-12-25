package eu.toldi.infinityforlemmy.settings

import android.os.Bundle
import androidx.annotation.DrawableRes
import eu.toldi.infinityforlemmy.R
import eu.toldi.infinityforlemmy.customviews.CustomFontPreferenceFragmentCompat
import eu.toldi.infinityforlemmy.utils.ProjectLinks

/** Who has translated the app. */
class TranslationFragment : CustomFontPreferenceFragmentCompat() {
    private class Translators(val language: String, @DrawableRes val flag: Int?, val names: String)

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        preferenceScreen = preferenceManager.createPreferenceScreen(requireContext())
        for (translators in TRANSLATORS) {
            val row = preferenceScreen.addLink(translators.language, translators.names, ProjectLinks.REPOSITORY)
            row.hasColorfulIcon = true
            translators.flag?.let(row::setIcon)
        }
    }

    private companion object {
        val TRANSLATORS = listOf(
            Translators("Български", R.drawable.flag_bulgaria, "Ana patriciaaguayogomez, Iliqiliev373, Nane, zerw, Кристиян"),
            Translators("简体中文", R.drawable.flag_china,
                "1, 3273676671, AaronFeng, Angela Thayer, Bitlabwzh, cdggqa, deluxghost, Dwhite, Gloria, gzwoyikythba, History_exe, " +
                "hyl, Initial_Reading_197, Justin, Kai yuan, Ray, Steps, Tunicar, wert, WhiCCX5, 王昱程"),
            Translators("繁體中文", R.drawable.flag_china, "1, Angela Thayer, Hbhuh, Ray, shlp, Wolfy. coding"),
            Translators("Hrvatski", R.drawable.flag_croatia, "Andrej Ivanusec, Branimir, Josip Biondić"),
            Translators("Čeština", R.drawable.flag_czech, "Fjuro, Jeniktelefon, sidvic88"),
            Translators("Nederlands", R.drawable.flag_netherlands,
                "a, Anthony, Heimen Stoffels, KevinHF, Knnf, Khawkfist, Losms67, Mert, Viktor"),
            Translators("Esperanto", null, "Ana patriciaaguayogomez, AnimatorzPolski, LiftedStarfish"),
            Translators("Français", R.drawable.flag_france,
                "367, Charlito33, Clement. wawszczyk, Darkempire78, Darlene Sonalder, escatrag, Finn Olmsted, Furax-31, " +
                "Hypnoticbat9555, Imperator, Johan, Loïc, Me1s, oursonbleu, Owen, pinembour, Serviceclient3dmart, Thomas"),
            Translators("Deutsch", R.drawable.flag_germany,
                "adth03, Chris, ducc1, Fornball, Guerda, Hoangseidel02, James, Jan, Joe, Jorge, Justus, Lm41, Manuel, Maximilian. " +
                "neumann2, Netto Hikari, Nilsrie1, Nikodiamond3, NotABot34, PhCamp, Splat, Tischleindeckdich, translatewingman, " +
                "translatorwiz, vcdf"),
            Translators("Ελληνικά", R.drawable.flag_greece, "fresh, Marios, Viktor, Winston"),
            Translators("עִברִית", R.drawable.flag_israel, "Ofek Bortz, Yuval"),
            Translators("हिंदी", R.drawable.flag_india,
                "a, Anonymous, Arya, charu, EnArvy, Harshit S Lawaniya, Mrigendra Bhandari, Nikhilcaddilac, Niranjan, prat, raghav, " +
                "raj, Roshan, Sachin, saqib, Ved"),
            Translators("Magyar", R.drawable.flag_hungary,
                "Balázs, Bro momento, ekaktusz, Gilgames32, mdvhimself, Szmanndani, trebron, Zoltan"),
            Translators("Italiano", R.drawable.flag_italy,
                "Daniele Basso, DanOlivaw, Enri. braga, Gianni00palmieri, Gillauino, Gio. gavio01, Giovanni, Giovanni Donisi, Lorenzo, " +
                "Marco, Marco, Matisse, Simoneg. work, ztiaa"),
            Translators("日本語", R.drawable.flag_japan, "Hira, Issa, Mrigendra Bhandari, nazo6, Ryan"),
            Translators("한국어", R.drawable.flag_south_korea, "Jcxmt125, Me, noname"),
            Translators("Polski", R.drawable.flag_poland,
                "Adam, bbaster, Chupacabra, crash, Erax, Exp, Indexerrowaty, Kajetan, Maks, needless, quark, ultrakox, XioR112, xmsc"),
            Translators("Português", R.drawable.flag_portugal,
                "., Bruno Guerreiro, Francisco, Gabriel, Henry, Henry, Lucas, Miguel, Ricardo Fontão, Ricky"),
            Translators("Português (BR)", R.drawable.flag_brazil,
                "., Andreaugustoqueiroz999, Asfuri, Davy, Júlia Angst Coelho, João Vieira, John Seila, Kauã Azevedo, Laura Vasconcellos " +
                "Pereira Felippe, luccipriano, menosmenos, Murilogs7002, Raul S., Ricardo, Ricky, Sousa, Super_Iguanna, T. tony. br01, " +
                "vsc, Ryan Marcelo"),
            Translators("Română", R.drawable.flag_romania,
                "Arminandrey, BitterJames, Cosmin, Edward, Loading Official, Malinatranslates, RabdăInimăȘiTace"),
            Translators("Русский", R.drawable.flag_russia,
                "Angela Thayer, Anon, Arseniy Tsekh, aveblazer, CaZzzer, Coolant, Craysy, Draer, elena, flexagoon, Georgiy, " +
                "InvisibleRain, Overseen, solokot, Stambro, Tysontl2007, Vova"),
            Translators("Soomaali", R.drawable.flag_somalia, "Nadir Nour"),
            Translators("Español", R.drawable.flag_spain,
                "Agustin, Alejandro, Alfredo, Alonso, Angel, Angela Thayer, Armando, Armando Leyvaleyva, Canutolab, Freddy, Galdric, " +
                "Gaynus, Iván Peña, Joel. chrono, Jorge, Kai yuan, Luis Antonio, Marcelo, Mario, Meh, Miguel, mvstermoe, Nana Snixx, " +
                "Sergio, Sergio Varela, Sofia Flores, Suol, Theofficialdork, Tirso Carranza"),
            Translators("Svenska", R.drawable.flag_sweden, "Marcus Nordberg"),
            Translators("தமிழ்", null, "Gobinathal8"),
            Translators("Türkçe", R.drawable.flag_turkey,
                "adth03, Bahasnyldz, Berk Bakır \"Faoiltiarna\", cevirgen, Emir481, Kerim, Faoiltiarna, Mehmet Yavuz, Mert, Serif, Tuna " +
                "Mert"),
            Translators("Українська", R.drawable.flag_ukraine, "@andmizyk, Andrij Mizyk"),
            Translators("Tiếng Việt", R.drawable.flag_vietnam,
                "bruh, Đỗ Quang Vinh, fanta, harrybruh-kun, Kai, Khai, Laezzy, Lmao, Opstober, Ryan, viecdet69")
        )
    }
}
