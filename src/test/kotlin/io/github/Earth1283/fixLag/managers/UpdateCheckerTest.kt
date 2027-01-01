package io.github.Earth1283.fixLag.managers

import com.sun.net.httpserver.HttpServer
import io.github.Earth1283.fixLag.TestFixture
import org.junit.jupiter.api.Test
import java.net.InetSocketAddress
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import kotlin.test.*

class UpdateCheckerTest : TestFixture() {
    @Test
    fun `sends User-Agent header and skips duplicate immediate checks on reload`() {
        val requestCount = AtomicInteger(0)
        val userAgent = AtomicReference<String?>()
        val firstRequest = CountDownLatch(1)

        val http = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        http.createContext("/versions") { exchange ->
            requestCount.incrementAndGet()
            userAgent.set(exchange.requestHeaders.getFirst("User-Agent"))
            val body = "[]".toByteArray()
            exchange.responseHeaders.add("Content-Type", "application/json")
            exchange.sendResponseHeaders(200, body.size.toLong())
            exchange.responseBody.use { it.write(body) }
            firstRequest.countDown()
        }
        http.start()

        try {
            val url = "http://127.0.0.1:${http.address.port}/versions"
            configure("update-url", url)
            configure("update-check-interval-seconds", 3600)

            val checker = UpdateChecker(plugin, config, messages)
            checker.startUpdateCheckTask()
            server.scheduler.performOneTick()
            assertTrue(firstRequest.await(5, TimeUnit.SECONDS), "expected initial HTTP check")
            val ua = userAgent.get()
            assertNotNull(ua)
            assertTrue(ua.startsWith("FixLag/"), "unexpected User-Agent: $ua")

            // Reloading right after a check must defer the next request instead of re-checking immediately.
            checker.startUpdateCheckTask()
            server.scheduler.performOneTick()
            Thread.sleep(250)
            assertEquals(1, requestCount.get())
            checker.stop()
        } finally {
            http.stop(0)
        }
    }
}
