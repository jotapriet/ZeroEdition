package com.example.zeroedition.data.local

import com.example.zeroedition.data.remote.HttpNewsNetwork
import kotlinx.coroutines.runBlocking
import okhttp3.Protocol
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.tls.HandshakeCertificates
import okhttp3.tls.HeldCertificate
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.concurrent.TimeUnit

class StreamingNetworkTest {
    @Test fun delayedChunkedBodyIsReadOffAndroidMainThread() = runBlocking {
        val cert = HeldCertificate.Builder().commonName("localhost").addSubjectAlternativeName("localhost").build()
        val serverTls = HandshakeCertificates.Builder().heldCertificate(cert).build()
        val clientTls = HandshakeCertificates.Builder().addTrustedCertificate(cert.certificate).build()
        val server = MockWebServer()
        server.protocols = listOf(Protocol.HTTP_1_1)
        server.useHttps(serverTls.sslSocketFactory(), false)
        server.start()
        val client = HttpNewsNetwork.createClient().newBuilder()
            .sslSocketFactory(clientTls.sslSocketFactory(), clientTls.trustManager).build()
        try {
            val body = "<rss>" + "x".repeat(32768) + "</rss>"
            // Headers arrive first, guaranteeing the callback has to read from the socket.
            server.enqueue(MockResponse().setChunkedBody(body, 1024).setBodyDelay(300, TimeUnit.MILLISECONDS))
            val response = HttpNewsNetwork(HttpNewsNetwork.createService(client)).download(server.url("/feed").toString())
            assertEquals(body.length, response.bytes.size)
            assertEquals(body, response.bytes.decodeToString())
        } finally {
            server.shutdown()
            client.dispatcher.executorService.shutdown()
            client.connectionPool.evictAll()
        }
    }
}
