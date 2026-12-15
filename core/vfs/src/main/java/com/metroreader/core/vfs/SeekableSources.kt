package com.metroreader.core.vfs

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.File
import java.io.InputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.channels.FileChannel

class ByteArraySeekableSource(private val data: ByteArray) : SeekableSource {
    override val size: Long = data.size.toLong()

    override suspend fun read(position: Long, buffer: ByteArray, offset: Int, length: Int): Int {
        if (position < 0 || position >= data.size) return -1
        val posInt = position.toInt()
        val toRead = minOf(length, data.size - posInt)
        if (toRead <= 0) return 0
        System.arraycopy(data, posInt, buffer, offset, toRead)
        return toRead
    }

    override suspend fun openStream(): InputStream = ByteArrayInputStream(data)

    override fun close() {}
}

class FileSeekableSource(
    private val file: File,
    private val deleteOnClose: Boolean = false
) : SeekableSource {
    private val raf = RandomAccessFile(file, "r")
    private val channel: FileChannel = raf.channel
    override val size: Long = file.length()

    override suspend fun read(position: Long, buffer: ByteArray, offset: Int, length: Int): Int =
        withContext(Dispatchers.IO) {
            if (position < 0 || position >= size) return@withContext -1
            val bb = ByteBuffer.wrap(buffer, offset, length)
            var total = 0
            var curPos = position
            while (total < length) {
                val n = channel.read(bb, curPos)
                if (n <= 0) break
                total += n
                curPos += n
            }
            if (total == 0) -1 else total
        }

    override suspend fun openStream(): InputStream = withContext(Dispatchers.IO) {
        file.inputStream().buffered()
    }

    override fun close() {
        runCatching { channel.close() }
        runCatching { raf.close() }
        if (deleteOnClose) {
            runCatching { file.delete() }
        }
    }
}
