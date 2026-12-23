package com.freevibe.data.remote

import okhttp3.Interceptor
import okhttp3.MediaType
import okhttp3.Response
import okhttp3.ResponseBody
import okio.Buffer
import okio.BufferedSource
import okio.ForwardingSource
import okio.buffer
import java.io.IOException
import java.io.InterruptedIOException
import java.util.concurrent.Semaphore
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Keeps Aura to [MAX_WIKIMEDIA_REQUESTS] Wikimedia requests at a time, which is what Wikimedia asks of clients.
 *
 * One instance sits on the shared client, so the feed, the grid's pictures and downloads all count together. A
 * request is over once its body has been read or closed, not when its headers arrive.
 */
class WikimediaRequestLimiter(
    private val slots: Semaphore = Semaphore(MAX_WIKIMEDIA_REQUESTS, true),
) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val host = chain.request().url.host
        if (host != WIKIMEDIA_HOST && !host.endsWith(".$WIKIMEDIA_HOST")) return chain.proceed(chain.request())

        waitForSlot(chain)
        val freed = AtomicBoolean(false)
        val free = { if (freed.compareAndSet(false, true)) slots.release() }
        val response = try {
            chain.proceed(chain.request())
        } catch (t: Throwable) {
            free()
            throw t
        }
        return response.newBuilder().body(SlotBody(response.body, free)).build()
    }

    /** Waits in short steps, so a picture scrolled out of view gives up its place in line. */
    private fun waitForSlot(chain: Interceptor.Chain) {
        try {
            while (!slots.tryAcquire(SLOT_WAIT_STEP_MS, TimeUnit.MILLISECONDS)) {
                if (chain.call().isCanceled()) throw IOException("Canceled")
            }
        } catch (e: InterruptedException) {
            Thread.currentThread().interrupt()
            throw InterruptedIOException("interrupted").apply { initCause(e) }
        }
    }

    private class SlotBody(private val body: ResponseBody, private val free: () -> Unit) : ResponseBody() {
        private val source: BufferedSource = object : ForwardingSource(body.source()) {
            override fun read(sink: Buffer, byteCount: Long): Long =
                super.read(sink, byteCount).also { if (it == -1L) free() }

            override fun close() = try {
                super.close()
            } finally {
                free()
            }
        }.buffer()

        override fun contentType(): MediaType? = body.contentType()
        override fun contentLength(): Long = body.contentLength()
        override fun source(): BufferedSource = source
    }
}

const val MAX_WIKIMEDIA_REQUESTS = 3
private const val WIKIMEDIA_HOST = "wikimedia.org"
private const val SLOT_WAIT_STEP_MS = 100L
