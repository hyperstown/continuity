package eu.toldi.infinityforlemmy.utils

import android.os.Handler
import android.os.Looper
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner

/** Does something as soon as a screen comes to the front, and again and again for as long as it stays there. */
class Repeat(private val everyMillis: Long, private val action: Runnable) : DefaultLifecycleObserver, Runnable {
    private val handler = Handler(Looper.getMainLooper())

    override fun onResume(owner: LifecycleOwner) = run()

    override fun onPause(owner: LifecycleOwner) = handler.removeCallbacks(this)

    override fun run() {
        action.run()
        handler.postDelayed(this, everyMillis)
    }
}
