package app.honmani.reader.data.manga

import app.honmani.reader.diagnostics.NetworkLog
import com.sun.net.httpserver.HttpServer
import java.io.IOException
import java.net.InetSocketAddress
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class AniListTrackerTest {
    private val asked = mutableListOf<Pair<String?, String>>()
    private var status = 200
    private var answer = ""

    private val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
        createContext("/") { exchange ->
            asked += exchange.requestHeaders.getFirst("Authorization") to exchange.requestBody.readBytes().decodeToString()
            val bytes = answer.toByteArray()
            if (status == 429) exchange.responseHeaders.add("Retry-After", "7")
            exchange.sendResponseHeaders(status, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
        start()
    }
    private val tracker = AniListTracker(NetworkLog(), "http://127.0.0.1:${server.address.port}/")

    @After
    fun stop() = server.stop(0)

    @Test
    fun aSearchHoldsTheTitleAndNoToken() = runBlocking {
        answer = """{"data":{"Page":{"media":[
            {"id":1,"title":{"romaji":"Yotsuba to!","english":null,"native":"よつばと！"},"synonyms":[null,"Yotsuba&!"],"isAdult":false,"chapters":null,"startDate":{"year":2003}},
            {"id":2,"title":{"romaji":"X","native":"X"},"isAdult":true}]}}}"""
        val found = tracker.search("よつばと")
        assertEquals(listOf(TrackerManga(1, "Yotsuba to!", "よつばと！", 2003, null, listOf("Yotsuba&!"))), found)
        assertNull(asked.single().first)
        assertTrue(asked.single().second, """{"search":"よつばと"}""" in asked.single().second)
    }

    @Test
    fun theEntryIsReadAndSavedWithTheToken() = runBlocking {
        answer = """{"data":{"Media":{"chapters":12,"volumes":null,"mediaListEntry":{"status":"CURRENT","progress":3,"progressVolumes":0}}}}"""
        assertEquals(TrackerEntry("CURRENT", MangaMark(3), 12, null), tracker.entry("t", 5))
        answer = """{"data":{"Media":{"chapters":null,"volumes":null,"mediaListEntry":null}}}"""
        assertEquals(TrackerEntry(null, MangaMark(), null, null), tracker.entry("t", 5))
        answer = """{"data":{"SaveMediaListEntry":{"id":9}}}"""
        tracker.save("t", 5, MangaMark(chapter = 4), "CURRENT")
        assertEquals(setOf("Bearer t"), asked.map { it.first }.toSet())
        // The volumes are not named, so AniList leaves them.
        assertTrue(asked.last().second, """"variables":{"id":5,"status":"CURRENT","chapter":4}""" in asked.last().second)
    }

    @Test
    fun aRefusedTokenABreakAndTroubleAreToldApart() {
        status = 400
        answer = """{"errors":[{"message":"Invalid token","status":400}],"data":null}"""
        assertThrows(SignInEndedException::class.java) { runBlocking { tracker.name("t") } }
        status = 429
        assertEquals(7L, assertThrows(ServerBusyException::class.java) { runBlocking { tracker.name("t") } }.seconds)
        status = 403
        val off = assertThrows(IOException::class.java) { runBlocking { tracker.name("t") } }
        assertTrue(off !is SignInEndedException)
        status = 200
        answer = "<html>"
        assertThrows(IOException::class.java) { runBlocking { tracker.name("t") } }
    }

    @Test
    fun onlyOneEntryOfTheVeryTitleMatches() {
        val yotsuba = TrackerManga(1, "Yotsuba to!", "よつばと！", synonyms = listOf("Monster"))
        val monster = TrackerManga(2, "MONSTER", "モンスター")
        assertEquals(yotsuba, AniListTracker.matching(listOf(monster, yotsuba), listOf("[Group] よつばと!")))
        assertEquals(monster, AniListTracker.matching(listOf(yotsuba, monster), listOf("Monster")))
        assertNull(AniListTracker.matching(listOf(monster, monster.copy(id = 3)), listOf("Monster")))
        assertNull(AniListTracker.matching(listOf(yotsuba), listOf("よつば", "!?")))
    }
}
