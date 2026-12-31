package eu.toldi.infinityforlemmy.media

import android.net.Uri
import com.google.android.exoplayer2.C
import com.google.android.exoplayer2.extractor.DefaultExtractorsFactory
import com.google.android.exoplayer2.extractor.DummyExtractorOutput
import com.google.android.exoplayer2.extractor.DummyTrackOutput
import com.google.android.exoplayer2.extractor.Extractor
import com.google.android.exoplayer2.extractor.ExtractorInput
import com.google.android.exoplayer2.extractor.ExtractorOutput
import com.google.android.exoplayer2.extractor.ExtractorsFactory
import com.google.android.exoplayer2.extractor.PositionHolder
import com.google.android.exoplayer2.extractor.SeekMap
import com.google.android.exoplayer2.extractor.SeekPoint
import com.google.android.exoplayer2.extractor.TrackOutput
import com.google.android.exoplayer2.extractor.mkv.MatroskaExtractor

/**
 * Reads WebM videos from their beginning, so that they can play as soon as that is there.
 *
 * Where in the file each moment is stands in its index, which mostly comes last. ExoPlayer looks that up before anything else, for which a
 * server that only sends whole files has to send all of it. Here, nobody looks for a moment until the user goes there. In a file that comes
 * as a whole, it is found by reading everything before it, because that arrives first anyway.
 *
 * @param comesInParts whether the server sends any part of the file
 */
internal class WebmExtractor(private val comesInParts: () -> Boolean) : Extractor {
    /** Has all of ExoPlayer's, but the one above for WebM. */
    class Factory(private val files: VideoFiles) : ExtractorsFactory {
        private val extractors = DefaultExtractorsFactory()

        override fun createExtractors(): Array<Extractor> = extractors.createExtractors()

        override fun createExtractors(uri: Uri, headers: Map<String, List<String>>): Array<Extractor> =
            extractors.createExtractors(uri, headers)
                .map { if (it is MatroskaExtractor) WebmExtractor { files.comesInParts(uri.toString()) } else it }.toTypedArray()
    }

    private val extractor = MatroskaExtractor(MatroskaExtractor.FLAG_DISABLE_SEEK_FOR_CUES)
    private var hasIndex = false
    /** Null as long as it is clear where to read. */
    private var search: Search? = null

    override fun sniff(input: ExtractorInput) = extractor.sniff(input)

    override fun init(output: ExtractorOutput) = extractor.init(object : ExtractorOutput by output {
        override fun seekMap(map: SeekMap) {
            hasIndex = map.isSeekable
            output.seekMap(if (hasIndex || map.durationUs == C.TIME_UNSET) map else AnyMoment(map.durationUs))
        }
    })

    override fun seek(position: Long, timeUs: Long) {
        if (hasIndex || timeUs == 0L) {
            search = null
            extractor.seek(position, timeUs)
        } else {
            search = Search(timeUs, if (comesInParts()) 0 else MatroskaExtractor.FLAG_DISABLE_SEEK_FOR_CUES)
        }
    }

    override fun read(input: ExtractorInput, next: PositionHolder): Int {
        val search = search ?: return extractor.read(input, next)
        val result = search.read(input, next)
        if (!search.isOver && result != Extractor.RESULT_END_OF_INPUT) {
            return result
        }
        this.search = null
        extractor.seek(search.position, search.moment)
        next.position = search.position
        return Extractor.RESULT_SEEK
    }

    override fun release() = extractor.release()

    /** Every moment can be reached: [seek] begins at the start of the file, and looks for it. */
    private class AnyMoment(private val duration: Long) : SeekMap {
        override fun isSeekable() = true

        override fun getDurationUs() = duration

        override fun getSeekPoints(timeUs: Long) = SeekMap.SeekPoints(SeekPoint.START)
    }

    /**
     * Looks for the place in the file from which a moment can be shown.
     *
     * @param moment in microseconds
     * @param flags whether to look into the index, if there is one
     */
    private class Search(val moment: Long, flags: Int) : MatroskaExtractor(flags) {
        private companion object {
            const val CLUSTER = 0x1F43B675
        }

        /** Where to read, once the search is over. Until then, the best place so far. */
        var position = 0L
            private set
        var isOver = false
            private set
        /** Where the frames are that come next. */
        private var cluster = 0L
        private var hasPictures = false

        init {
            init(object : ExtractorOutput by DummyExtractorOutput() {
                override fun track(id: Int, type: Int): TrackOutput {
                    val isPicture = type == C.TRACK_TYPE_VIDEO
                    hasPictures = hasPictures || isPicture
                    return Track(isPicture)
                }

                override fun seekMap(map: SeekMap) {
                    if (map.isSeekable) {
                        position = map.getSeekPoints(moment).first.position
                        isOver = true
                    }
                }
            })
        }

        override fun startMasterElement(id: Int, contentPosition: Long, contentSize: Long) {
            super.startMasterElement(id, contentPosition, contentSize)
            if (id == CLUSTER) {
                cluster = contentPosition
            }
        }

        private inner class Track(private val isPicture: Boolean) : TrackOutput by DummyTrackOutput() {
            override fun sampleMetadata(timeUs: Long, flags: Int, size: Int, offset: Int, cryptoData: TrackOutput.CryptoData?) {
                if (isPicture != hasPictures || isOver) {
                    return
                }
                if (timeUs > moment) {
                    isOver = true
                } else if (flags and C.BUFFER_FLAG_KEY_FRAME != 0) {
                    // Only these can be shown without the ones before.
                    position = cluster
                }
            }
        }
    }
}
