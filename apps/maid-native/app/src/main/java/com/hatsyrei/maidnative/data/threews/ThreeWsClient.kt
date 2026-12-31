package com.hatsyrei.maidnative.data.threews

import com.hatsyrei.maidnative.data.remote.Http
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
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
    val rigged: Boolean = false,
    val jointCount: Int = 0,
    val creationId: String? = null,
)

data class ThreeWsAvailability(
    val state: String,
    val code: String,
    val headline: String,
    val advice: String,
    val acceptsText: Boolean,
    val acceptsPhotos: Boolean,
)

data class ThreeWsInspection(
    val valid: Boolean,
    val sizeBytes: Long,
    val vertices: Int,
    val triangles: Int,
    val textures: Int,
    val animations: Int,
    val skins: Int,
    val joints: Int,
    val errors: Int,
    val warnings: Int,
    val suggestions: List<String>,
)

class ThreeWsException(
    message: String,
    val statusCode: Int? = null,
    val retryAfterSeconds: Int? = null,
) : Exception(message)

/**
 * three.ws Forge client.
 *
 * POST /api/forge supports free Draft and Standard generation. Polling
 * GET /api/forge?job=... is keyless; the returned job id is the capability.
 * GLB inspection is also keyless at GET /api/3d/inspect.
 */
class ThreeWsClient {

    suspend fun availability(): ThreeWsAvailability = withContext(Dispatchers.IO) {
        val json = executeJson(Request.Builder().url("$BASE_URL/api/forge?status=1").get().build())
        ThreeWsAvailability(
            state = json.optString("state", "unknown"),
            code = json.optString("code", "unknown"),
            headline = json.optString("headline", "Estado de generación no disponible."),
            advice = json.optString("advice", ""),
            acceptsText = json.optJSONObject("accepts")?.optBoolean("text", false) ?: false,
            acceptsPhotos = json.optJSONObject("accepts")?.optBoolean("photo", false) ?: false,
        )
    }

    /**
     * Uploads one selected Android photo through three.ws' short-lived signed PUT.
     * The public URL is temporary and is only used as a reference for the model job.
     */
    suspend fun uploadPhoto(bytes: ByteArray, contentType: String, apiKey: String): String =
        withContext(Dispatchers.IO) {
            val accepted = setOf("image/jpeg", "image/png", "image/webp")
            if (contentType !in accepted) throw ThreeWsException("Usa una foto JPG, PNG o WebP.")
            if (bytes.isEmpty() || bytes.size > MAX_PHOTO_BYTES) {
                throw ThreeWsException("Cada foto debe pesar como máximo 8 MB.")
            }
            if (apiKey.isBlank()) throw ThreeWsException("Añade tu API Key de three.ws.")

            val requestBody = JSONObject()
                .put("content_type", contentType)
                .put("size_bytes", bytes.size)
                .toString()
                .toRequestBody(JSON_MEDIA_TYPE)
            val signRequest = Request.Builder()
                .url("$BASE_URL/api/forge-upload")
                .header("Authorization", "Bearer ${apiKey.trim()}")
                .post(requestBody)
                .build()
            val signedResponse = executeJson(signRequest)
            val signed = signedResponse.optJSONObject("data") ?: signedResponse
            val uploadUrl = signed.optString("upload_url").ifBlank { signed.optString("uploadUrl") }
            val publicUrl = signed.optString("public_url").ifBlank { signed.optString("publicUrl") }
            checkedHttpsUrl(uploadUrl)
            checkedHttpsUrl(publicUrl)
            val putRequest = Request.Builder()
                .url(uploadUrl)
                .put(bytes.toRequestBody(contentType.toMediaType()))
                .header("Content-Type", contentType)
                .build()
            Http.client.newCall(putRequest).execute().use { response ->
                if (!response.isSuccessful) {
                    throw ThreeWsException("No se pudo subir la foto (HTTP ${response.code}).", response.code)
                }
            }
            publicUrl
        }

    suspend fun generate(
        prompt: String,
        apiKey: String,
        tier: String,
        imageUrls: List<String> = emptyList(),
        photoSubject: String? = null,
        rigOnGenerate: Boolean = false,
    ): ThreeWsModel = withContext(Dispatchers.IO) {
        val clean = prompt.trim()
        if (imageUrls.isEmpty() && clean.length !in 3..1000) {
            throw ThreeWsException("Describe un solo objeto con entre 3 y 1000 caracteres.")
        }
        if (imageUrls.isNotEmpty() && imageUrls.size !in 1..6) {
            throw ThreeWsException("Selecciona entre 1 y 6 fotos del mismo objeto.")
        }
        if (apiKey.isBlank()) throw ThreeWsException("Añade tu API Key de three.ws.")
        if (tier !in setOf("draft", "standard")) {
            throw ThreeWsException("Selecciona una calidad gratuita válida.")
        }
        if (imageUrls.isNotEmpty() && (photoSubject == null || photoSubject !in PHOTO_SUBJECTS)) {
            throw ThreeWsException("Selecciona qué muestran las fotos.")
        }
        val body = JSONObject()
            .put("tier", tier)
            .put("output_format", "glb")
        if (imageUrls.isEmpty()) {
            body.put("prompt", clean)
        } else {
            body.put("image_urls", JSONArray(imageUrls))
            body.put("photo_subject", photoSubject)
            if (clean.isNotBlank()) body.put("prompt", clean)
            // AniGen is an explicit, single-photo rig-on-generation lane. It may
            // be unavailable on a deployment, so it is opt-in rather than default.
            if (rigOnGenerate) {
                if (imageUrls.size != 1 || photoSubject != "character_design") {
                    throw ThreeWsException("El rig automático necesita una sola foto de diseño de personaje.")
                }
                body.put("backend", "anigen")
            }
        }
        val request = Request.Builder()
            .url("$BASE_URL/api/forge")
            .header("Authorization", "Bearer ${apiKey.trim()}")
            .header("Idempotency-Key", UUID.randomUUID().toString())
            .post(body.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()

        val initial = executeJson(request)
        when (initial.optString("status").lowercase()) {
            "done" -> modelFrom(initial, clean.ifBlank { "Modelo creado desde fotos" })
            "queued", "running", "pending" -> {
                val jobId = initial.optString("job_id").ifBlank { initial.optString("job") }
                if (jobId.isBlank()) throw ThreeWsException("three.ws no devolvió el identificador del trabajo.")
                poll(jobId, clean.ifBlank { "Modelo creado desde fotos" }, initial)
            }
            "failed", "error" -> throw ThreeWsException(errorMessage(initial, "La generación 3D falló."))
            else -> {
                if (initial.has("glb_url") || initial.has("glbUrl")) {
                    modelFrom(initial, clean.ifBlank { "Modelo creado desde fotos" })
                } else throw ThreeWsException("Respuesta de three.ws no reconocida.")
            }
        }
    }

    private suspend fun poll(jobId: String, prompt: String, initial: JSONObject): ThreeWsModel {
        val url = "$BASE_URL/api/forge?job=${URLEncoder.encode(jobId, Charsets.UTF_8.name())}"
        var response = initial
        repeat(MAX_POLLS) {
            val wait = response.optInt("retry_after",
                response.optInt("retryAfter", response.optInt("eta_remaining_seconds", 4)))
                .coerceIn(2, 30)
            delay(wait * 1000L)
            try {
                response = executeJson(Request.Builder().url(url).get().build())
            } catch (rate: ThreeWsException) {
                if (rate.statusCode != 429 && rate.statusCode != 503) throw rate
                delay((rate.retryAfterSeconds ?: 5).coerceIn(2, 60) * 1000L)
                return@repeat
            }
            when (response.optString("status").lowercase()) {
                "done" -> return modelFrom(response, prompt)
                "failed", "error" -> throw ThreeWsException(errorMessage(response, "El servidor no pudo generar el modelo."))
                "queued", "running", "pending" -> Unit
                else -> if (response.has("glb_url") || response.has("glbUrl")) return modelFrom(response, prompt)
                    else throw ThreeWsException("Respuesta de seguimiento 3D no reconocida.")
            }
        }
        throw ThreeWsException(
            "El trabajo sigue procesándose. Puedes volver a intentarlo más tarde; three.ws conserva la tarea.",
        )
    }

    suspend fun inspect(glbUrl: String): ThreeWsInspection = withContext(Dispatchers.IO) {
        val safe = checkedHttpsUrl(glbUrl)
        val encoded = URLEncoder.encode(safe, Charsets.UTF_8.name())
        val json = executeJson(Request.Builder().url("$BASE_URL/api/3d/inspect?url=$encoded").get().build())
        val stats = json.optJSONObject("stats") ?: JSONObject()
        val validation = json.optJSONObject("validation") ?: JSONObject()
        val recommendations = json.optJSONArray("recommendations")
        val suggestions = buildList {
            if (recommendations != null) {
                for (i in 0 until recommendations.length()) {
                    val item = recommendations.optJSONObject(i) ?: continue
                    val fix = item.optString("fix").ifBlank { item.optString("issue") }
                    if (fix.isNotBlank()) add(fix)
                }
            }
        }
        ThreeWsInspection(
            valid = json.optBoolean("valid", false),
            sizeBytes = json.optLong("sizeBytes", 0L),
            vertices = stats.optInt("vertices", 0),
            triangles = stats.optInt("triangles", 0),
            textures = stats.optInt("textures", 0),
            animations = stats.optInt("animations", 0),
            skins = stats.optInt("skins", 0),
            joints = stats.optInt("joints", 0),
            errors = validation.optInt("numErrors", 0),
            warnings = validation.optInt("numWarnings", 0),
            suggestions = suggestions,
        )
    }

    /**
     * Free 3D Studio for Teams actions. The MCP route gives the app the same
     * model pipeline without relying on the paid /api/mcp-3d server.
     */
    suspend fun makeGameReady(
        glbUrl: String,
        apiKey: String,
        engine: String = "godot",
        polyBudget: Int = 6000,
        lodCount: Int = 3,
        textureSize: Int = 1024,
    ): JSONObject = withContext(Dispatchers.IO) {
        checkedHttpsUrl(glbUrl)
        require(engine in setOf("unity", "unreal", "godot", "threejs"))
        require(polyBudget in 500..100000)
        require(lodCount in 1..3)
        require(textureSize in setOf(512, 1024, 2048))
        val args = JSONObject()
            .put("glb_url", glbUrl)
            .put("engine", engine)
            .put("poly_budget", polyBudget)
            .put("lod_count", lodCount)
            .put("texture_size", textureSize)
        callStudioTool("make_game_ready", args, apiKey)
    }

    suspend fun makeTurntable(
        glbUrl: String,
        apiKey: String,
        aspect: String = "landscape",
        seconds: Int = 5,
    ): JSONObject = withContext(Dispatchers.IO) {
        checkedHttpsUrl(glbUrl)
        require(aspect in setOf("square", "landscape", "portrait"))
        require(seconds in 3..8)
        val args = JSONObject()
            .put("glb_url", glbUrl)
            .put("aspect", aspect)
            .put("seconds", seconds)
        callStudioTool("make_turntable", args, apiKey)
    }

    /**
     * Ask the live MCP tool schema what rig_and_animate requires, then fill
     * only understood fields. This avoids guessing a provider-specific schema.
     */
    suspend fun rigAndAnimate(glbUrl: String, apiKey: String): JSONObject = withContext(Dispatchers.IO) {
        checkedHttpsUrl(glbUrl)
        val toolList = callStudioRpc("tools/list", JSONObject(), apiKey)
        val tools = toolList.optJSONArray("tools")
            ?: throw ThreeWsException("three.ws no devolvió la lista de herramientas.")
        var schema: JSONObject? = null
        for (index in 0 until tools.length()) {
            val item = tools.optJSONObject(index) ?: continue
            if (item.optString("name") == "rig_and_animate") {
                schema = item.optJSONObject("inputSchema")
                break
            }
        }
        val inputSchema = schema ?: throw ThreeWsException(
            "Tu servidor three.ws no ofrece la herramienta gratuita rig_and_animate."
        )
        val properties = inputSchema.optJSONObject("properties") ?: JSONObject()
        val required = inputSchema.optJSONArray("required") ?: JSONArray()
        val args = JSONObject()
        for (index in 0 until required.length()) {
            val name = required.optString(index)
            when (name) {
                "glb_url", "model_url" -> args.put(name, glbUrl)
                "animation", "motion", "preset", "clip", "animation_name", "motion_name", "motion_preset", "preset_name" -> {
                    val property = properties.optJSONObject(name)
                    val options = property?.optJSONArray("enum")
                    val selected = if (options != null && options.length() > 0) {
                        options.optString(0)
                    } else {
                        "idle"
                    }
                    args.put(name, selected)
                }
                "animations" -> args.put(name, JSONArray().put("idle"))
                else -> throw ThreeWsException(
                    "La herramienta rig_and_animate exige un parámetro que esta versión aún no reconoce: $name."
                )
            }
        }
        if (!args.has("glb_url") && properties.has("glb_url")) args.put("glb_url", glbUrl)
        if (!args.has("model_url") && properties.has("model_url")) args.put("model_url", glbUrl)
        callStudioTool("rig_and_animate", args, apiKey)
    }

    suspend fun getStudioJob(jobId: String, apiKey: String): JSONObject =
        withContext(Dispatchers.IO) {
            require(jobId.isNotBlank())
            callStudioTool("get_job", JSONObject().put("job_id", jobId), apiKey)
        }

    suspend fun waitForStudioJob(
        jobId: String,
        apiKey: String,
        onUpdate: (JSONObject) -> Unit = {},
    ): JSONObject = withContext(Dispatchers.IO) {
        require(jobId.isNotBlank())
        var latest = JSONObject().put("status", "pending").put("job_id", jobId)
        repeat(MAX_STUDIO_JOB_POLLS) {
            delay(STUDIO_JOB_POLL_MS)
            latest = callStudioTool("get_job", JSONObject().put("job_id", jobId), apiKey)
            onUpdate(latest)
            when (latest.optString("status").lowercase()) {
                "done", "failed", "error" -> return@withContext latest
            }
        }
        latest
    }

    private fun callStudioTool(name: String, args: JSONObject, apiKey: String): JSONObject {
        if (apiKey.isBlank()) throw ThreeWsException("Añade tu API Key de three.ws.")
        return callStudioRpc(
            method = "tools/call",
            params = JSONObject().put("name", name).put("arguments", args),
            apiKey = apiKey,
        )
    }

    private fun callStudioRpc(method: String, params: JSONObject, apiKey: String): JSONObject {
        val envelope = JSONObject()
            .put("jsonrpc", "2.0")
            .put("id", System.currentTimeMillis())
            .put("method", method)
            .put("params", params)
        val request = Request.Builder()
            .url("$BASE_URL/api/mcp-studio/teams")
            .header("Authorization", "Bearer ${apiKey.trim()}")
            .header("Accept", "application/json, text/event-stream")
            .post(envelope.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()
        return Http.client.newCall(request).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                val body = runCatching { JSONObject(raw) }.getOrElse { JSONObject() }
                throw ThreeWsException(
                    errorMessage(body, "Error HTTP ${response.code} al ejecutar la herramienta 3D."),
                    response.code,
                    response.header("Retry-After")?.toIntOrNull(),
                )
            }
            val payload = if (raw.trimStart().startsWith("data:") || raw.contains("\ndata:")) {
                raw.lineSequence()
                    .filter { it.trimStart().startsWith("data:") }
                    .map { it.substringAfter("data:").trim() }
                    .lastOrNull { it.isNotBlank() }
                    ?: throw ThreeWsException("El servidor MCP de three.ws devolvió un evento vacío.")
            } else {
                raw.trim()
            }
            val envelopeResponse = runCatching { JSONObject(payload) }.getOrElse {
                throw ThreeWsException("No se pudo interpretar la respuesta MCP de three.ws.")
            }
            envelopeResponse.optJSONObject("error")?.let { rpcError ->
                throw ThreeWsException(errorMessage(rpcError, "La herramienta 3D devolvió un error MCP."))
            }
            val result = envelopeResponse.optJSONObject("result")
                ?: throw ThreeWsException("La respuesta MCP no contiene result.")
            if (result.optBoolean("isError", false)) {
                throw ThreeWsException(mcpText(result).ifBlank { "La herramienta 3D falló." })
            }
            result.optJSONObject("structuredContent")?.let { return@use it }
            val textContent = mcpText(result)
            if (textContent.isNotBlank()) {
                runCatching { JSONObject(textContent) }.getOrElse {
                    JSONObject().put("message", textContent)
                }
            } else {
                result
            }
        }
    }

    private fun mcpText(result: JSONObject): String {
        val content = result.optJSONArray("content") ?: return ""
        val parts = buildList {
            for (index in 0 until content.length()) {
                val item = content.optJSONObject(index) ?: continue
                val text = item.optString("text")
                if (text.isNotBlank()) add(text)
            }
        }
        return parts.joinToString("\n")
    }

    private fun modelFrom(json: JSONObject, prompt: String): ThreeWsModel {
        val source = json.optString("glb_url").ifBlank { json.optString("glbUrl") }
        val uri = checkedHttpsUri(source)
        val preview = if (uri.host == "three.ws" && uri.rawPath.orEmpty().startsWith("/forge/")) {
            "$BASE_URL/cdn${uri.rawPath}"
        } else source
        val viewer = json.optString("viewer_url").ifBlank { json.optString("viewerUrl") }
            .takeIf { it.startsWith("https://") }
            ?: "$BASE_URL/viewer?src=${URLEncoder.encode(preview, Charsets.UTF_8.name())}"
        val ar = json.optString("ar_url").ifBlank { json.optString("arUrl") }
            .takeIf { it.startsWith("https://") }
        val creation = json.optString("creation_id").ifBlank { json.optString("creationId") }
        return ThreeWsModel(
            prompt = prompt,
            glbUrl = source,
            downloadUrl = preview,
            viewerUrl = viewer,
            arUrl = ar,
            tier = json.optString("tier", "draft"),
            rigged = json.optBoolean("rigged", false),
            jointCount = json.optInt("joint_count", json.optInt("jointCount", 0)),
            creationId = creation.takeIf { it.isNotBlank() },
        )
    }

    private fun checkedHttpsUrl(value: String): String {
        checkedHttpsUri(value)
        return value
    }

    private fun checkedHttpsUri(value: String): URI {
        val uri = runCatching { URI(value) }.getOrNull()
        if (uri == null || uri.scheme != "https" || uri.host.isNullOrBlank() || uri.userInfo != null) {
            throw ThreeWsException("three.ws devolvió una URL HTTPS no válida.")
        }
        return uri
    }

    private fun executeJson(request: Request): JSONObject {
        return Http.client.newCall(request).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            val json = runCatching { JSONObject(raw) }.getOrElse { JSONObject() }
            if (!response.isSuccessful) {
                val retryAfter = response.header("Retry-After")?.toIntOrNull()
                    ?: json.optInt("retry_after", -1).takeIf { it > 0 }
                throw ThreeWsException(
                    message = errorMessage(json, "Error HTTP ${response.code} al conectar con three.ws."),
                    statusCode = response.code,
                    retryAfterSeconds = retryAfter,
                )
            }
            if (raw.isBlank()) throw ThreeWsException("three.ws devolvió una respuesta vacía.")
            json
        }
    }

    private fun errorMessage(json: JSONObject, fallback: String): String =
        json.optString("message")
            .ifBlank { json.optString("error_description") }
            .ifBlank { json.optString("error") }
            .ifBlank { fallback }

    companion object {
        const val BASE_URL = "https://three.ws"
        private const val MAX_POLLS = 180
        private const val MAX_STUDIO_JOB_POLLS = 90
        private const val STUDIO_JOB_POLL_MS = 4_000L
        private const val MAX_PHOTO_BYTES = 8 * 1024 * 1024
        private val PHOTO_SUBJECTS = setOf("product", "object", "artwork", "character_design", "place_or_scene")
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    }
}
