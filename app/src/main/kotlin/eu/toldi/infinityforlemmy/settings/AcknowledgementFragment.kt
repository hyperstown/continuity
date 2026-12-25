package eu.toldi.infinityforlemmy.settings

import android.os.Bundle
import eu.toldi.infinityforlemmy.customviews.CustomFontPreferenceFragmentCompat

/** The libraries in the app. */
class AcknowledgementFragment : CustomFontPreferenceFragmentCompat() {
    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        preferenceScreen = preferenceManager.createPreferenceScreen(requireContext())
        for ((name, purpose, link) in LIBRARIES) {
            preferenceScreen.addLink(name, purpose, "https://$link").isIconSpaceReserved = false
        }
    }

    private companion object {
        val LIBRARIES = listOf(
            Triple("AndroidX and Material Components", "The libraries of Android for user interfaces, databases, background work and more, by Google",
                "github.com/androidx/androidx"),
            Triple("ExoPlayer", "An application level media player for Android", "github.com/google/ExoPlayer"),
            Triple("Glide", "A fast and efficient open source media management and image loading framework for Android", "github.com/bumptech/glide"),
            Triple("Glide Transformations", "Transformations of pictures for Glide, such as blurring", "github.com/wasabeef/glide-transformations"),
            Triple("Subsampling Scale Image View",
                "A custom image view for Android, designed for photo galleries and displaying huge images without OutOfMemoryErrors",
                "github.com/davemorrissey/subsampling-scale-image-view"),
            Triple("Lottie", "Shows animations that were made with Adobe After Effects", "github.com/airbnb/lottie-android"),
            Triple("Markwon", "A Markdown library for Android", "github.com/noties/Markwon"),
            Triple("commonmark-java", "Java library for parsing and rendering Markdown text according to the CommonMark specification",
                "github.com/commonmark/commonmark-java"),
            Triple("BetterLinkMovementMethod", "Attempts to improve how clickable links are detected, highlighted and handled in TextView",
                "github.com/saket/Better-Link-Movement-Method"),
            Triple("OkHttp", "An HTTP client for Android and Java by Square, Inc.", "github.com/square/okhttp"),
            Triple("Retrofit", "Type-safe HTTP client for Android and Java by Square, Inc.", "github.com/square/retrofit"),
            Triple("Gson", "A Java library that converts Java objects into their JSON representation", "github.com/google/gson"),
            Triple("Dagger", "A fast dependency injector for Java and Android", "github.com/google/dagger"),
            Triple("EventBus", "A publish/subscribe event bus for Android and Java", "github.com/greenrobot/EventBus"),
            Triple("Android-State", "Saves objects in a Bundle without any boilerplate", "github.com/evernote/android-state"),
            Triple("Bridge", "Avoids TransactionTooLargeException while the state of a screen is saved and restored", "github.com/livefront/bridge"),
            Triple("Slidr", "Closes a screen with a swipe", "github.com/r0adkll/Slidr"),
            Triple("AndroidFastScroll", "Fast scroll for Android RecyclerView and more", "github.com/zhanghai/AndroidFastScroll"),
            Triple("FlowLayout", "A layout whose views flow to the next row when there is not enough space", "github.com/nex3z/FlowLayout"),
            Triple("Zip4j", "A Java library for zip files, also for encrypted ones", "github.com/srikanth-lingala/zip4j"),
            Triple("Apache Commons IO", "Helpers for reading and writing files", "github.com/apache/commons-io"),
            Triple("Crashy", "Keeps a report when the app crashes, on the device only", "github.com/FunkyMuse/Crashy"),
        )
    }
}
