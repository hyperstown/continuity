package eu.toldi.infinityforlemmy.network

import com.bumptech.glide.load.resource.bitmap.DownsampleStrategy
import kotlin.math.sqrt

/**
 * Loads a picture as large as it is shown, but with [maxPixels] pixels at most. Requests with the same limit find each
 * other's pictures in memory.
 */
data class FitWithin(private val maxPixels: Int) : DownsampleStrategy() {
    override fun getScaleFactor(sourceWidth: Int, sourceHeight: Int, requestedWidth: Int, requestedHeight: Int): Float {
        val limit = sqrt(maxPixels / (sourceWidth.toFloat() * sourceHeight))
        return minOf(1f, limit, minOf(requestedWidth / sourceWidth.toFloat(), requestedHeight / sourceHeight.toFloat()))
    }

    override fun getSampleSizeRounding(sourceWidth: Int, sourceHeight: Int, requestedWidth: Int, requestedHeight: Int) =
        SampleSizeRounding.QUALITY
}
