package com.hatsyrei.maidnative.data.threews

import com.hatsyrei.maidnative.data.remote.Http
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.net.URI
import java.net.URLEncoder
import java.util.UUID

data class ThreeWsModel(
    val prompt: String,
    val glbUrl: String,
    val downloadUrl: String,
    val viewerUrl: String?,
    val arUrl: String?,
    val tier: String,
)

class ThreeWsException(message: String, val statusCode: Int? = null) : Exception(message)

/** Client for three.ws' free text-to-GLB draft endpoint. */
class ThreeWsClient {
    suspend fun generate(prompt: String, apiKey: String): ThreeWsModel = withContext(Dispatchers.IO) {
        val clean = prompt.trim()
        if (clean.length !in 3..1000) throw ThreeWsException("Describe un único objeto con entre 3 y 1000 caracteres.")
        if (apiKey.isBlank()) throw ThreeWsException("Añade tu API Key de three.ws.")

        val body = JSONObject().put("prompt", clean).put("format", "glb")
            .toString().toRequestBody("application/json; charset=utf-8".toMediaType())
        val request = Request.Builder()
            .url(BASE_URL + "/api/3d/generate")
            .header("Authorization", "Bearer " + apiKey.trim())
            .header("Idempotency-Key", UUID.randomUUID().toString())
            .post(body)
            .build()

        val result = executeJson(request)
        when (result.optString("status").lowercase()) {
            "done" -> toModel(result, clean)
            "pending" -> poll(result, clean)
            "error" -> throw ThreeWsException(errorMessage(result, "La generación 3D falló."))
            else -> throw ThreeWsException("Respuesta de three.ws no reconocida.")
        }
    }

    private suspend fun poll(initial: JSONObject, prompt: String): ThreeWsModel {
        var response = initial
        var url = pollUrl(response)
        repeat(MAX_POLLS) {
            delay(response.optInt("retryAfter", 5).coerceIn(2, 30) * 1000L)
            response = executeJson(Request.Builder().url(url).get().build())
            when (response.optString("status").lowercase()) {
                "done" -> return toModel(response, prompt)
                "error" -> throw ThreeWsException(errorMessage(response, "La generación 3D falló."))
                "pending" -> url = pollUrl(response, url)
                else -> throw ThreeWsException("Respuesta de seguimiento 3D no reconocida.")
            }
        }
        throw ThreeWsException("La generación sigue en cola. Puedes volver a intentarlo más tarde.")
    }

    private fun pollUrl(json: JSONObject, previous: String? = null): String {
        val supplied = json.optString("poll")
        val parsed = runCatching { URI(supplied) }.getOrNull()
        if (parsed?.scheme == "https" && parsed.host == "three.ws" &&
            parsed.path == "/api/3d/generate" && parsed.userInfo == null
        ) return supplied
        if (supplied.startsWith("/api/3d/generate?")) return BASE_URL + supplied
        val job = json.optString("job")
        if (job.isNotBlank()) return BASE_URL + "/api/3d/generate?job=" +
            URLEncoder.encode(job, Charsets.UTF_8.name())
        return previous ?: throw ThreeWsException("three.ws no devolvió el identificador del trabajo.")
    }

    private fun toModel(json: JSONObject, prompt: String): ThreeWsModel {
        val source = json.optString("glbUrl").ifBlank { json.optString("glb_url") }
        val uri = runCatching { URI(source) }.getOrNull()
        if (uri == null || uri.scheme != "https" || uri.rawPath.isNullOrBlank() || uri.userInfo != null) {
            throw ThreeWsException("three.ws no devolvió una dirección GLB HTTPS válida.")
        }
        val preview = if (uri.rawPath.startsWith("/forge/")) BASE_URL + "/cdn" + uri.rawPath else source
        val viewer = json.optString("viewerUrl").takeIf { it.startsWith("https://") }
            ?: BASE_URL + "/viewer?src=" + URLEncoder.encode(preview, Charsets.UTF_8.name())
        return ThreeWsModel(
            prompt = prompt,
            glbUrl = source,
            downloadUrl = preview,
            viewerUrl = viewer,
            arUrl = json.optString("arUrl").takeIf { it.startsWith("https://") },
            tier = json.optString("tier", "draft"),
        )
    }

    private fun executeJson(request: Request): JSONObject {
        return Http.client.newCall(request).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            val json = runCatching { JSONObject(raw) }.getOrElse { JSONObject() }
            if (!response.isSuccessful) {
                throw ThreeWsException(errorMessage(json, "Error HTTP " + response.code + " en three.ws."), response.code)
            }
            if (raw.isBlank()) throw ThreeWsException("three.ws devolvió una respuesta vacía.")
            json
        }
    }

    private fun errorMessage(json: JSONObject, fallback: String): String =
        json.optString("message").ifBlank { json.optString("error").ifBlank { fallback } }

    companion object {
        const val BASE_URL = "https://three.ws"
        private const val MAX_POLLS = 180
    }
}
