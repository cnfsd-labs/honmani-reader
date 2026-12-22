package app.honmani.reader.data

import java.io.OutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket

/** Answers each request on this computer with [respond], which gets the path and the value of the `Range` header. */
class RangeHttpServer(private val respond: (path: String, range: String?, out: OutputStream) -> Unit) {
    private val socket = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
    val base = "http://127.0.0.1:${socket.localPort}"

    init {
        Thread {
            while (!socket.isClosed) {
                val client = try {
                    socket.accept()
                } catch (_: Exception) {
                    break
                }
                // A client that hangs up half way is part of what is tested.
                runCatching { handle(client) }
            }
        }.apply { isDaemon = true }.start()
    }

    private fun handle(client: Socket): Unit = client.use {
        val reader = it.getInputStream().bufferedReader(Charsets.ISO_8859_1)
        val path = reader.readLine()?.split(' ')?.getOrNull(1) ?: return
        val headers = generateSequence { reader.readLine()?.takeIf(String::isNotEmpty) }.toList()
        val range = headers.firstOrNull { line -> line.startsWith("Range:", ignoreCase = true) }?.substringAfter(':')?.trim()
        val out = it.getOutputStream().buffered()
        respond(path, range, out)
        out.flush()
    }

    fun stop() = socket.close()
}
