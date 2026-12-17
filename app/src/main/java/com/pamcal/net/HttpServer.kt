package com.pamcal.net

import android.util.Log
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketTimeoutException
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

/**
 * The phone page's server, on a plain ServerSocket. One request per connection, then it hangs up.
 *
 * - A request must arrive whole within [requestDeadlineMs]; a stalled or trickling client is cut off.
 * - Heads over 8 KiB and bodies over 8 KiB are refused (HttpParser).
 * - At most [workers] requests are answered at once and a few more wait; past that a new
 *   connection is closed at once. Nothing one request does can stop the accept loop.
 *
 * [onRequest] is told the client's address after each request is read, from a worker thread.
 * [stop] closes the listening socket, so a later connection is refused.
 */
class HttpServer(
    private val handler: (HttpRequest) -> HttpResponse,
    private val port: Int = PORT,
    private val bindAddress: InetAddress? = null,
    private val onRequest: (InetAddress) -> Unit = {},
    private val requestDeadlineMs: Long = 5_000,
    private val workers: Int = 4,
) {
    @Volatile private var socket: ServerSocket? = null
    private var pool: ThreadPoolExecutor? = null
    private var acceptThread: Thread? = null

    val isRunning: Boolean get() = socket?.isClosed == false

    /** The port actually bound, for tests that pass 0. */
    val boundPort: Int get() = socket?.localPort ?: -1

    /** Binds and starts accepting. Throws IOException if the port cannot be bound. */
    @Synchronized
    fun start() {
        if (isRunning) return
        val s = ServerSocket()
        s.reuseAddress = true
        s.bind(InetSocketAddress(bindAddress, port), 16)
        val p = ThreadPoolExecutor(workers, workers, 30, TimeUnit.SECONDS, LinkedBlockingQueue(16)) { r ->
            Thread(r, "pamcal-http").apply { isDaemon = true }
        }
        socket = s
        pool = p
        acceptThread = Thread({ acceptLoop(s, p) }, "pamcal-http-accept").apply {
            isDaemon = true
            start()
        }
    }

    @Synchronized
    fun stop() {
        try {
            socket?.close()
        } catch (_: IOException) {
        }
        socket = null
        pool?.shutdownNow()
        pool = null
        acceptThread = null
    }

    private fun acceptLoop(s: ServerSocket, p: ThreadPoolExecutor) {
        while (!s.isClosed) {
            val client = try {
                s.accept()
            } catch (e: IOException) {
                if (s.isClosed) return
                log("accept failed: $e")
                continue
            }
            try {
                p.execute { serve(client) }
            } catch (e: RejectedExecutionException) {
                closeQuietly(client)
            }
        }
    }

    private fun serve(client: Socket) {
        try {
            client.tcpNoDelay = true
            val deadline = System.currentTimeMillis() + requestDeadlineMs
            val input = BufferedInputStream(DeadlineInput(client, deadline), 4096)
            val out = BufferedOutputStream(client.getOutputStream(), 8192)
            val response: HttpResponse
            var head = false
            try {
                val req = HttpParser.read(input) ?: return
                head = req.method == "HEAD"
                try {
                    onRequest(client.inetAddress)
                } catch (e: Exception) {
                    log("onRequest failed: $e")
                }
                response = try {
                    handler(req)
                } catch (e: Exception) {
                    log("handler failed: $e")
                    HttpResponse.error(500, "server_error", "PamCal ran into a problem.")
                }
            } catch (p: HttpProblem) {
                p.response.writeTo(out)
                return
            } catch (e: SocketTimeoutException) {
                return
            }
            client.soTimeout = requestDeadlineMs.toInt()
            response.writeTo(out, headOnly = head)
        } catch (e: IOException) {
            // The client went away. Nothing to do.
        } catch (e: Throwable) {
            log("request failed: $e")
        } finally {
            closeQuietly(client)
        }
    }

    /** Reads from the socket, giving up once [deadline] passes however the bytes trickle in. */
    private class DeadlineInput(private val socket: Socket, private val deadline: Long) : InputStream() {
        private val inner = socket.getInputStream()

        private fun arm() {
            val left = deadline - System.currentTimeMillis()
            if (left <= 0) throw SocketTimeoutException("Request took too long")
            socket.soTimeout = left.toInt()
        }

        override fun read(): Int {
            arm()
            return inner.read()
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            arm()
            return inner.read(b, off, len)
        }
    }

    private fun closeQuietly(s: Socket) {
        try {
            s.close()
        } catch (_: IOException) {
        }
    }

    private fun log(msg: String) {
        try {
            Log.w(TAG, msg)
        } catch (_: Throwable) {
            // Desktop tests: android.util.Log is a stub.
        }
    }

    companion object {
        const val PORT = 8080
        private const val TAG = "PamCalHttp"
    }
}
