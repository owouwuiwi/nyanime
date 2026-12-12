// Copyright 2026 noire342. SPDX-License-Identifier: Apache-2.0
package it.noire342.beyondcode

import android.annotation.SuppressLint
import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Base64
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebMessage
import android.webkit.WebMessagePort
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import java.io.ByteArrayInputStream
import java.io.IOException
import java.io.InterruptedIOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Runs the shared optical and compression code locally. Only an in-memory
 * document supplied by this library runs. It is never attached to a window.
 * The decoder has no Java bridge and cannot request arbitrary resources.
 */
internal object LocalCodec {
    enum class Operation { PACK, READ, EXPAND }
    enum class ResultKind { PNG, FILE, ENVELOPE }
    data class Result(val kind: ResultKind, val bytes: ByteArray)

    private const val ORIGIN = "https://codec.beyond.invalid/"
    private const val CHUNK = 96 * 1024
    private val sources = listOf("core", "codec", "nested", "dp", "raster", "dense", "vision", "mobile")

    fun process(
        context: Context,
        operation: Operation,
        input: ByteArray,
        outputLimit: Int,
        subject: Int = 10,
        media: String = "image/png",
    ): Result {
        check(Looper.myLooper() != Looper.getMainLooper()) { "Run the codec on a worker thread" }
        valid(media in setOf("image/png", "image/jpeg", "image/webp"))
        val app = context.applicationContext
        val html = page(app, operation, input.size, outputLimit, subject, media)
        val session = Session(input, operation, outputLimit)
        return session.execute(app, html)
    }

    private fun page(
        context: Context,
        operation: Operation,
        size: Int,
        limit: Int,
        subject: Int,
        media: String,
    ): String {
        fun source(name: String) = context.assets.open("beyondcode/$name").bufferedReader().use { it.readText() }
        val wasm = context.assets.open("beyondcode/brotli_wasm_bg.wasm").use {
            Base64.encodeToString(it.readBytes(), Base64.NO_WRAP)
        }
        val lib = source("brotli_wasm.js")
            .replace("export default init;", "")
            .replace("export ", "")
            .replace("import.meta.url", "location.href")
            .replace("input = fetch(input);", "throw Error('Offline');")
        val scripts = sources.joinToString("\n") { source("$it.js") }
        val art = if (operation == Operation.PACK) {
            val encoded = context.resources.openRawResource(BeyondCode.artworkResource(subject)).use {
                Base64.encodeToString(it.readBytes(), Base64.NO_WRAP)
            }
            "<img hidden id=art alt='' src='data:image/png;base64,$encoded'>"
        } else {
            ""
        }
        return """
            <!doctype html><meta charset="UTF-8">
            <meta http-equiv="Content-Security-Policy" content="default-src 'none';
            script-src 'unsafe-inline' 'wasm-unsafe-eval'; connect-src 'none'; img-src data: blob:;
            base-uri 'none'; form-action 'none'; frame-src 'none'">
            $art
            <script>
            ${source("pako_deflate.min.js")}
            </script>
            <script>
            const inputSize=$size,mobileLimit=$limit,op='${operation.name.lowercase()}',subject=$subject,media='$media';
            const localBrotli=(()=>{
            $lib
            return {init,compress,DecompressStream};})();
            function brotliBytes(){return '$wasm'}
            $scripts
            </script>
        """.trimIndent()
    }

    private class Session(
        private val input: ByteArray,
        private val operation: Operation,
        private val limit: Int,
    ) {
        private val main = Handler(Looper.getMainLooper())
        private val completed = CountDownLatch(1)
        private val closed = AtomicBoolean()
        private var browser: WebView? = null
        private var channel: WebMessagePort? = null
        private var inputAt = 0
        private var outputAt = 0
        private var result: Result? = null
        private var success = false

        fun execute(context: Context, html: String): Result {
            main.post {
                if (!closed.get()) {
                    try {
                        launch(context, html)
                    } catch (_: Exception) {
                        finish(false)
                    } catch (_: LinkageError) {
                        finish(false)
                    }
                }
            }
            try {
                if (!completed.await(180, TimeUnit.SECONDS) || !success) {
                    throw IOException("Beyond Code could not process this image")
                }
                return checkNotNull(result)
            } catch (_: InterruptedException) {
                Thread.currentThread().interrupt()
                throw InterruptedIOException()
            } finally {
                main.post { finish(false) }
            }
        }

        @SuppressLint("SetJavaScriptEnabled")
        private fun launch(context: Context, html: String) {
            val view = WebView(context)
            browser = view
            view.settings.apply {
                allowFileAccess = false
                allowContentAccess = false
                blockNetworkLoads = true
                cacheMode = WebSettings.LOAD_NO_CACHE
                domStorageEnabled = false
                javaScriptCanOpenWindowsAutomatically = false
                javaScriptEnabled = true
            }
            view.webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) = true

                override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest) =
                    WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))

                override fun onPageFinished(view: WebView, url: String) {
                    if (closed.get() || channel != null) return
                    if (url != ORIGIN) return finish(false)
                    try {
                        val ports = view.createWebMessageChannel()
                        channel = ports[0]
                        ports[0].setWebMessageCallback(object : WebMessagePort.WebMessageCallback() {
                            override fun onMessage(port: WebMessagePort, message: WebMessage) {
                                if (closed.get()) return
                                try {
                                    receive(port, message.data.orEmpty())
                                } catch (_: Exception) {
                                    finish(false)
                                }
                            }
                        })
                        view.postWebMessage(WebMessage("BC1", arrayOf(ports[1])), Uri.parse(ORIGIN))
                    } catch (_: Exception) {
                        finish(false)
                    }
                }

                override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                    finish(false)
                    return true
                }
            }
            view.loadDataWithBaseURL(ORIGIN, html, "text/html", "utf-8", null)
        }

        private fun receive(port: WebMessagePort, message: String) {
            when {
                message == "pull" -> {
                    val size = minOf(CHUNK, input.size - inputAt)
                    valid(size > 0 && result == null)
                    val block = Base64.encodeToString(input, inputAt, size, Base64.NO_WRAP)
                    inputAt += size
                    port.postMessage(WebMessage(block))
                }
                message == "done" -> finish(outputAt > 0 && outputAt == result?.bytes?.size)
                message == "error" -> finish(false)
                message.startsWith("data:") -> {
                    valid(message.length <= 5 + CHUNK * 4 / 3)
                    val block = Base64.decode(message.substring(5), Base64.NO_WRAP)
                    val bytes = checkNotNull(result).bytes
                    valid(block.isNotEmpty() && outputAt + block.size <= bytes.size)
                    block.copyInto(bytes, outputAt)
                    outputAt += block.size
                    port.postMessage(WebMessage("next"))
                }
                else -> {
                    valid(inputAt == input.size && result == null)
                    val kind = ResultKind.valueOf(message.substringBefore(':').uppercase())
                    val size = message.substringAfter(':').toInt()
                    val bound = when (kind) {
                        ResultKind.FILE -> if (operation != Operation.PACK) limit else 0
                        ResultKind.ENVELOPE -> if (operation == Operation.PACK) input.size + EXTRA else 0
                        ResultKind.PNG -> if (operation == Operation.PACK) 24 * MIB else 0
                    }
                    valid(size in 1..bound)
                    result = Result(kind, ByteArray(size))
                    port.postMessage(WebMessage("next"))
                }
            }
        }

        private fun finish(ok: Boolean) {
            if (!closed.compareAndSet(false, true)) return
            success = ok
            runCatching { channel?.close() }
            runCatching { browser?.destroy() }
            browser = null
            channel = null
            completed.countDown()
        }
    }
}
