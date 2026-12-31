package eu.toldi.infinityforlemmy.media

import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.InterruptedIOException
import java.io.RandomAccessFile
import java.util.concurrent.TimeUnit
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.thread
import kotlin.concurrent.withLock

/**
 * A file that its server only gives as a whole, while it is on its way. Everyone reads what they need of it from a copy on the device, as
 * soon as that is there.
 *
 * Players jump: what is in a video is often written at its end, so they read that first and then come back. Such a server would have to send
 * everything again each time.
 *
 * @param source the whole file
 * @param copy an empty file, which is deleted at the end
 * @param keep what to do with a complete file once nobody reads it any more. It can still be read then.
 * @param onEnd called when nobody can join any more
 */
internal class SharedDownload(
    private val source: InputStream,
    size: Long?,
    private val copy: File,
    private val limits: Limits,
    private val keep: () -> Unit,
    private val onEnd: (SharedDownload) -> Unit,
) {
    /**
     * @property largest how much of one file the device may store, in bytes
     * @property ahead how far it goes on before anybody asks for it, in bytes
     * @property patience how long it waits for the next reader, in milliseconds. Players close a file before they jump.
     */
    class Limits(val largest: Long = 200L shl 20, val ahead: Long = 16L shl 20, val patience: Long = 5_000)

    private companion object {
        const val PART = 64 * 1024
        /** How often those who wait are asked whether they still want to, in milliseconds. */
        const val PAUSE = 250L
    }

    private val lock = ReentrantLock()
    private val change = lock.newCondition()

    // All of these only change while the lock is held.

    /** In bytes, or null if nobody knows. */
    @Volatile
    var size = size
        private set
    /** Whether the device has no room for it. */
    @Volatile
    var isTooLarge = false
        private set
    private var arrived = 0L
    private var farthest = 0L
    private var readers = 0
    private var lastLeft = System.nanoTime()
    private var isComplete = false
    private var hasEnded = false
    private var failure: IOException? = null

    /** Has to be called once the first reader is there. */
    fun start() {
        thread(isDaemon = true, name = "Video download") { work() }
    }

    /**
     * @param isWanted is asked now and then as long as what comes next is not there. If not, the reader fails.
     * @return the file from this position on, or null if it is too late
     */
    fun open(position: Long, isWanted: () -> Boolean): InputStream? = lock.withLock {
        if (hasEnded) {
            return null
        }
        val file = try {
            RandomAccessFile(copy, "r")
        } catch (e: IOException) {
            // The user has emptied the cache.
            return null
        }
        file.seek(position)
        farthest = maxOf(farthest, position)
        readers++
        change.signalAll()
        Reader(file, position, isWanted)
    }

    private fun work() {
        try {
            load()
            if (lock.withLock { isComplete }) {
                awaitLastReader()
                keep()
            }
        } catch (e: IOException) {
            lock.withLock { failure = e }
        } finally {
            lock.withLock {
                hasEnded = true
                change.signalAll()
            }
            onEnd(this)
            // Those who are still reading have it open.
            copy.delete()
        }
    }

    private fun load() = source.use { source ->
        RandomAccessFile(copy, "rw").use { file ->
            val part = ByteArray(PART)
            while (awaitDemand()) {
                val count = source.read(part)
                if (count > 0) {
                    store(file, part, count)
                }
                lock.withLock {
                    arrived += maxOf(count, 0)
                    if (count < 0 || arrived == size) {
                        size = arrived
                        isComplete = true
                    }
                    change.signalAll()
                }
            }
        }
    }

    private fun store(file: RandomAccessFile, part: ByteArray, count: Int) {
        try {
            if (file.filePointer + count > limits.largest) {
                throw IOException("The file is too large")
            }
            file.write(part, 0, count)
        } catch (e: IOException) {
            isTooLarge = true
            throw e
        }
    }

    // Waiting for readers, and for what they read

    /** @return false once there is nothing left to load, or nobody to load it for */
    private fun awaitDemand(): Boolean = lock.withLock {
        while (!isComplete && (readers == 0 || arrived >= farthest + limits.ahead)) {
            if (isAbandoned()) {
                hasEnded = true
                return false
            }
            awaitReaders()
        }
        !isComplete
    }

    private fun awaitLastReader() = lock.withLock {
        while (!isAbandoned()) {
            awaitReaders()
        }
    }

    private fun isAbandoned() = readers == 0 && getPatienceLeft() <= 0

    private fun getPatienceLeft() = lastLeft + TimeUnit.MILLISECONDS.toNanos(limits.patience) - System.nanoTime()

    private fun awaitReaders() {
        if (readers > 0) change.await() else change.awaitNanos(getPatienceLeft())
    }

    /** @return how many bytes there are from this position on, which is none at the end of the file */
    private fun awaitBytes(position: Long, isWanted: () -> Boolean): Long = lock.withLock {
        if (position > farthest) {
            farthest = position
            change.signalAll()
        }
        while (arrived <= position && !isComplete) {
            failure?.let { throw IOException(it) }
            if (!isWanted()) {
                throw InterruptedIOException()
            }
            try {
                change.await(PAUSE, TimeUnit.MILLISECONDS)
            } catch (e: InterruptedException) {
                throw InterruptedIOException()
            }
        }
        maxOf(arrived - position, 0)
    }

    private inner class Reader(private val file: RandomAccessFile, private var position: Long, private val isWanted: () -> Boolean) : InputStream() {
        private var isOpen = true

        override fun read(): Int {
            val byte = ByteArray(1)
            return if (read(byte, 0, 1) < 0) -1 else byte[0].toInt() and 0xff
        }

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
            if (length == 0) {
                return 0
            }
            val available = awaitBytes(position, isWanted)
            if (available == 0L) {
                return -1
            }
            val count = file.read(buffer, offset, minOf(available, length.toLong()).toInt())
            position += count
            return count
        }

        override fun close() = lock.withLock {
            if (isOpen) {
                isOpen = false
                file.close()
                readers--
                lastLeft = System.nanoTime()
                change.signalAll()
            }
        }
    }
}
