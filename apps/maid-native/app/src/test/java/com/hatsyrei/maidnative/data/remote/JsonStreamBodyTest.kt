package com.hatsyrei.maidnative.data.remote

import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Test

class JsonStreamBodyTest {

    @Test
    fun `large JSON text is written byte-for-byte across bounded chunks`() {
        val value = buildString {
            repeat(16_383) { append('a') }
            append(String(Character.toChars(0x1F680)))
            repeat(20_000) { append('z') }
        }
        val body = JsonStreamBody.Builder().json(value).build()
        val sink = Buffer()
        body.writeTo(sink)

        assertEquals(value, sink.readUtf8())
        assertEquals(value.toByteArray(Charsets.UTF_8).size.toLong(), body.contentLength())
    }
}
