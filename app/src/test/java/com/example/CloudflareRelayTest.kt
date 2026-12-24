package com.example

import com.example.network.RecapApiClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class CloudflareRelayTest {

    @Test
    fun normalizeProxyBaseUrl_acceptsHttpsAndStripsTrailingSlash() {
        assertEquals(
            "https://nt-recap-relay.example.workers.dev",
            RecapApiClient.normalizeProxyBaseUrl("  https://nt-recap-relay.example.workers.dev///  ")
        )
    }

    @Test
    fun normalizeProxyBaseUrl_rejectsInsecureOrPrivateHosts() {
        val badUrls = listOf(
            "http://nt-recap-relay.example.workers.dev",
            "https://localhost",
            "https://127.0.0.1",
            "https://10.0.0.5",
            "https://192.168.1.10",
            "https://172.16.0.1",
            "https://nt-recap-relay.example.workers.dev?foo=bar",
            "https://user:pass@nt-recap-relay.example.workers.dev"
        )
        for (url in badUrls) {
            assertThrows("Expected rejection for $url", IllegalArgumentException::class.java) {
                RecapApiClient.normalizeProxyBaseUrl(url)
            }
        }
    }

    @Test
    fun rewriteUrlWithProxy_routesOnlyAllowlistedProviders() {
        val proxy = "https://nt-recap-relay.example.workers.dev"
        assertEquals(
            "$proxy/gemini/v1beta/models/gemini-3.8-flash:generateContent",
            RecapApiClient.rewriteUrlWithProxy(
                "https://generativelanguage.googleapis.com/v1beta/models/gemini-3.8-flash:generateContent",
                proxy
            )
        )
        assertEquals(
            "$proxy/groq/openai/v1/chat/completions",
            RecapApiClient.rewriteUrlWithProxy(
                "https://api.groq.com/openai/v1/chat/completions",
                proxy
            )
        )
        assertEquals(
            "$proxy/assemblyai/v2/upload",
            RecapApiClient.rewriteUrlWithProxy(
                "https://api.assemblyai.com/v2/upload",
                proxy
            )
        )
        // Non-allowlisted providers remain direct
        assertEquals(
            "https://ethanaung1-nara-tts.hf.space/gradio_api/info",
            RecapApiClient.rewriteUrlWithProxy(
                "https://ethanaung1-nara-tts.hf.space/gradio_api/info",
                proxy
            )
        )
        // Empty proxy preserves direct URL
        assertEquals(
            "https://api.groq.com/openai/v1/models",
            RecapApiClient.rewriteUrlWithProxy("https://api.groq.com/openai/v1/models", "")
        )
    }
}
