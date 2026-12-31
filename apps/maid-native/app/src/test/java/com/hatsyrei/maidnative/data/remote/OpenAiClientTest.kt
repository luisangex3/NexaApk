package com.hatsyrei.maidnative.data.remote

import okhttp3.Request
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OpenAiClientTest {

    @Test
    fun `empty API key does not send a synthetic authorization header`() {
        val request = Request.Builder()
            .url("https://local.example/v1/models")
            .applyBearerToken("")
            .build()

        assertNull(request.header("Authorization"))
    }

    @Test
    fun `bearer token is trimmed and sent when supplied`() {
        val request = Request.Builder()
            .url("https://api.example/v1/models")
            .applyBearerToken("  test-token  ")
            .build()

        assertEquals("Bearer test-token", request.header("Authorization"))
    }

    @Test
    fun `unsupported stream usage errors are recognized narrowly`() {
        assertTrue(OpenAiClient.rejectsStreamOptions("Unsupported parameter: stream_options"))
        assertTrue(OpenAiClient.rejectsStreamOptions("Unknown field stream_options"))
        assertFalse(OpenAiClient.rejectsStreamOptions("Invalid API key"))
        assertFalse(OpenAiClient.rejectsStreamOptions("Unsupported parameter: reasoning_effort"))
        assertFalse(OpenAiClient.rejectsStreamOptions(null))
    }
}
