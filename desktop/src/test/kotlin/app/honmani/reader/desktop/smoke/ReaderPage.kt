package app.honmani.reader.desktop.smoke

import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.net.http.WebSocket
import java.util.concurrent.CompletableFuture
import java.util.concurrent.CompletionStage
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.double
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

/** The reader's web page inside the running app, over the browser's debugging protocol. */
internal class ReaderPage private constructor(url: String) : WebSocket.Listener {
    private val replies = ConcurrentHashMap<Int, CompletableFuture<JsonObject>>()
    private val ids = AtomicInteger()
    private val text = StringBuilder()
    private val socket: WebSocket = client.newWebSocketBuilder().buildAsync(URI(url), this).get(10, TimeUnit.SECONDS)

    override fun onText(webSocket: WebSocket, data: CharSequence, last: Boolean): CompletionStage<*>? {
        text.append(data)
        if (last) {
            val message = Json.parseToJsonElement(text.toString()).jsonObject
            text.clear()
            message["id"]?.jsonPrimitive?.int?.let { replies.remove(it)?.complete(message) }
        }
        webSocket.request(1)
        return null
    }

    fun path(): String = evaluate("location.pathname").jsonPrimitive.content

    /** Whether the page marks a looked-up word. */
    fun isMarked(): Boolean = evaluate("CSS.highlights.has('honmani-lookup')").jsonPrimitive.boolean

    /** Whether the page shows a saved highlight, of whatever colour. */
    fun isHighlighted(): Boolean = evaluate(
        "[...CSS.highlights].some(([name, ranges]) => /^honmani-hl-\\d+$/.test(name) && ranges.size > 0)",
    ).jsonPrimitive.boolean

    /** The reading place on the screen: how far the text's start has moved out of the window. */
    fun position(): Int = evaluate(
        "(() => { const el = document.querySelector('.book-content-container') || document.querySelector('.book-content');" +
            " if (!el) return 0; const r = el.getBoundingClientRect(), s = document.querySelector('.book-content');" +
            " return Math.round(Math.abs(s.scrollLeft) + Math.abs(s.scrollTop) + Math.abs(window.scrollX) + Math.abs(window.scrollY)); })()",
    ).jsonPrimitive.double.toInt()

    /** The middle of the first [word] in view, in page pixels; null while there is none. */
    fun rectOf(word: String): Pair<Double, Double>? {
        val found = evaluate(
            """
            (() => {
              const root = document.querySelector('.book-content');
              if (!root) return null;
              const walker = document.createTreeWalker(root, NodeFilter.SHOW_TEXT);
              for (let node; (node = walker.nextNode()); ) {
                const at = node.data.indexOf('$word');
                if (at < 0) continue;
                const range = document.createRange();
                range.setStart(node, at);
                range.setEnd(node, at + ${word.length});
                const r = range.getBoundingClientRect();
                const x = r.x + r.width / 2, y = r.y + r.height / 2;
                if (r.width && x > 20 && y > 20 && x < innerWidth - 20 && y < innerHeight - 20) return [x, y];
              }
              return null;
            })()
            """.trimIndent(),
        )
        val point = (found as? kotlinx.serialization.json.JsonArray)?.jsonArray ?: return null
        return point[0].jsonPrimitive.double to point[1].jsonPrimitive.double
    }

    fun click(point: Pair<Double, Double>) {
        for (type in listOf("mouseMoved", "mousePressed", "mouseReleased")) {
            call(
                "Input.dispatchMouseEvent",
                buildJsonObject {
                    put("type", type)
                    put("x", point.first)
                    put("y", point.second)
                    if (type != "mouseMoved") {
                        put("button", "left")
                        put("clickCount", 1)
                    }
                },
            )
        }
    }

    /** Selects the text between two points as with the mouse. */
    fun drag(from: Pair<Double, Double>, to: Pair<Double, Double>) {
        fun mouse(type: String, x: Double, y: Double, held: Boolean) = call(
            "Input.dispatchMouseEvent",
            buildJsonObject {
                put("type", type)
                put("x", x)
                put("y", y)
                put("button", if (held) "left" else "none")
                put("buttons", if (held && type != "mouseReleased") 1 else 0)
                if (type != "mouseMoved") put("clickCount", 1)
            },
        )
        mouse("mouseMoved", from.first, from.second, held = false)
        mouse("mousePressed", from.first, from.second, held = true)
        for (i in 1..8) {
            mouse("mouseMoved", from.first + (to.first - from.first) * i / 8, from.second + (to.second - from.second) * i / 8, held = true)
            Thread.sleep(40)
        }
        mouse("mouseReleased", to.first, to.second, held = true)
    }

    /** The middle of the book's picture, in page pixels; null while it is not on screen. */
    fun picture(): Pair<Double, Double>? {
        val point = evaluate(
            "(() => { const i = document.querySelector('.book-content img, .book-content image'); if (!i) return null;" +
                " const r = i.getBoundingClientRect(); const x = r.x + r.width / 2, y = r.y + r.height / 2;" +
                " return r.width && x > 0 && y > 0 && x < innerWidth && y < innerHeight ? [x, y] : null; })()",
        ) as? kotlinx.serialization.json.JsonArray ?: return null
        return point[0].jsonPrimitive.double to point[1].jsonPrimitive.double
    }

    fun close() {
        socket.abort()
    }

    private fun evaluate(script: String): JsonElement {
        val result = call(
            "Runtime.evaluate",
            buildJsonObject {
                put("expression", script)
                put("returnByValue", true)
            },
        )
        val thrown = result["exceptionDetails"]
        // While a page loads there may be nothing to ask yet; the caller asks again.
        if (thrown != null) println("  page: ${thrown.jsonObject["text"]?.jsonPrimitive?.contentOrNull} $thrown".take(300))
        return result["result"]?.jsonObject?.get("value") ?: JsonPrimitive("")
    }

    private fun call(method: String, params: JsonObject): JsonObject {
        val id = ids.incrementAndGet()
        val reply = CompletableFuture<JsonObject>()
        replies[id] = reply
        socket.sendText(
            buildJsonObject {
                put("id", id)
                put("method", method)
                put("params", params)
            }.toString(),
            true,
        ).get(10, TimeUnit.SECONDS)
        val message = reply.get(15, TimeUnit.SECONDS)
        return message["result"]?.jsonObject ?: error("$method: ${message["error"]}")
    }

    companion object {
        private val client: HttpClient = HttpClient.newHttpClient()

        /** What the browser has open, for the log. */
        fun openPages(port: Int): String = runCatching {
            client.send(HttpRequest.newBuilder(URI("http://127.0.0.1:$port/json/list")).build(), HttpResponse.BodyHandlers.ofString()).body()
        }.getOrElse { "$it" }

        /** The app's page, once WebView2 is up; null until then. */
        fun find(port: Int): ReaderPage? = runCatching {
            val body = client.send(
                HttpRequest.newBuilder(URI("http://127.0.0.1:$port/json/list")).build(),
                HttpResponse.BodyHandlers.ofString(),
            ).body()
            val target = Json.parseToJsonElement(body).jsonArray.map { it.jsonObject }.firstOrNull {
                it["type"]?.jsonPrimitive?.content == "page" &&
                    it["url"]?.jsonPrimitive?.content.orEmpty().startsWith("https://appassets.androidplatform.net/")
            }
            target?.get("webSocketDebuggerUrl")?.jsonPrimitive?.content?.let(::ReaderPage)
        }.getOrNull()
    }
}
