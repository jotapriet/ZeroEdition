package com.example.zeroedition

import com.example.zeroedition.data.remote.HttpNewsNetwork
import kotlinx.coroutines.*
import okhttp3.mockwebserver.*
import okhttp3.tls.HandshakeCertificates
import okhttp3.tls.HeldCertificate
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.io.IOException
import java.util.concurrent.TimeUnit

class HttpNewsNetworkTest {
    private lateinit var server: MockWebServer
    private lateinit var network: HttpNewsNetwork
    @Before fun start() {
        val cert = HeldCertificate.Builder().commonName("localhost")
            .addSubjectAlternativeName("localhost").addSubjectAlternativeName("127.0.0.1")
            .addSubjectAlternativeName("::1").build()
        val serverTls = HandshakeCertificates.Builder().heldCertificate(cert).build()
        val clientTls = HandshakeCertificates.Builder().addTrustedCertificate(cert.certificate).build()
        server = MockWebServer()
        server.useHttps(serverTls.sslSocketFactory(), false)
        server.start()
        val client = HttpNewsNetwork.createClient().newBuilder()
            .sslSocketFactory(clientTls.sslSocketFactory(), clientTls.trustManager).build()
        network = HttpNewsNetwork(HttpNewsNetwork.createService(client))
    }
    @After fun stop() { server.shutdown() }
    @Test fun downloadsAndSendsConditionalHeaders() = runBlocking {
        server.enqueue(MockResponse().setBody("<rss/>").setHeader("ETag", "tag2"))
        val result = network.download(server.url("/feed").toString(), "tag1", "date")
        assertEquals("<rss/>", result.bytes.decodeToString())
        assertEquals("tag2", result.etag)
        val request = server.takeRequest(2, TimeUnit.SECONDS)!!
        assertEquals("tag1", request.getHeader("If-None-Match"))
        assertEquals("date", request.getHeader("If-Modified-Since"))
    }
    @Test fun handles304WithoutBody() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(304))
        assertTrue(network.download(server.url("/").toString(), "tag", null).notModified)
    }
    @Test fun rejectsOversizedChunkedResponse() = runBlocking {
        server.enqueue(MockResponse().setChunkedBody("x".repeat(HttpNewsNetwork.MAX_BYTES + 1), 8192))
        try { network.download(server.url("/").toString()); fail("Expected size limit") }
        catch (error: IOException) { assertTrue(error.message!!.contains("grande")) }
    }
    @Test fun reportsHttpError() = runBlocking {
        // Even a compressed/unreadable error body must produce the HTTP status, not a decoder failure.
        server.enqueue(MockResponse().setResponseCode(503).setHeader("Content-Encoding", "gzip").setBody("Service unavailable"))
        try { network.download(server.url("/").toString()); fail("Expected HTTP error") }
        catch (error: IOException) { assertEquals("HTTP 503", error.message) }
    }
    @Test fun cancellationDuringBodyReadCompletesPromptly() = runBlocking {
        server.enqueue(MockResponse().setBody("body").setBodyDelay(2, TimeUnit.SECONDS))
        val job = launch { network.download(server.url("/").toString()) }
        withContext(Dispatchers.IO) { assertNotNull(server.takeRequest(2, TimeUnit.SECONDS)) }
        withTimeout(2000) { job.cancelAndJoin() }
        assertTrue(job.isCancelled)
    }
    @Test fun rejectsCleartextAndCredentialsBeforeRequest() = runBlocking {
        listOf("http://localhost/feed", "https://user:pass@localhost/feed", "javascript:alert(1)").forEach { url ->
            try { network.download(url); fail("Expected invalid URL") }
            catch (_: IllegalArgumentException) { }
        }
        assertEquals(0, server.requestCount)
    }
}
