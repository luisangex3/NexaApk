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
 * The application talks to the free 3D Studio for Teams MCP server over
 * JSON-RPC Streamable HTTP. Generation, photo uploads and job polling use its
 * documented tools; GLB inspection uses the dedicated inspection endpoint.
 */
class ThreeWsClient {

    suspend fun availability(): ThreeWsAvailability = withContext(Dispatchers.IO) {
        val json = callStudioRpc("tools/list", JSONObject(), apiKey = "")
        val tools = json.optJSONArray("tools")
        var createModel: JSONObject? = null
        if (tools != null) {
            for (index in 0 until tools.length()) {
                val tool = tools.optJSONObject(index) ?: continue
                if (tool.optString("name") == "create_model") {
                    createModel = tool
                    break
                }
            }
        }
        val properties = createModel?.optJSONObject("inputSchema")
            ?.optJSONObject("properties")
        val supportsText = properties?.has("prompt") == true
        val supportsPhotos = properties?.has("photo_urls") == true
        val reachable = createModel != null
        ThreeWsAvailability(
            state = if (reachable) "healthy" else "degraded",
            code = if (reachable) "mcp_ready" else "model_tool_missing",
            headline = if (reachable) {
                "Servidor MCP conectado. Los motores se validan al generar."
            } else {
                "El servidor responde, pero no anuncia create_model."
            },
            advice = if (reachable) {
                "Texto: ${if (supportsText) "sí" else "no"} · Fotos: ${if (supportsPhotos) "sí" else "no"}. Si un motor está temporalmente caído, three.ws devolverá el motivo."
            } else {
                "Comprueba la cuenta y la clave API de three.ws."
            },
            acceptsText = supportsText,
            acceptsPhotos = supportsPhotos,
        )
    }

    /**
     * Uploads one selected Android photo through three.ws' short-lived signed PUT.
     * The public URL is temporary and is only used as a reference for the model job.
     */
    /**
     * Uses three.ws' documented get_photo_upload_url MCP tool, then PUTs the
     * selected bytes to its short-lived signed URL.
     */
    suspend fun uploadPhoto(bytes: ByteArray, contentType: String, apiKey: String): String =
        withContext(Dispatchers.IO) {
            val accepted = setOf("image/jpeg", "image/png", "image/webp")
            if (contentType !in accepted) throw ThreeWsException("Usa una foto JPG, PNG o WebP.")
            if (bytes.isEmpty() || bytes.size > MAX_PHOTO_BYTES) {
                throw ThreeWsException("Cada foto debe pesar como máximo 8 MB.")
            }
            if (apiKey.isBlank()) throw ThreeWsException("Añade tu API Key de three.ws.")

            val args = JSONObject()
                .put("content_type", contentType)
                .put("size_bytes", bytes.size)
            val signed = callStudioTool("get_photo_upload_url", args, apiKey)
            val uploadUrl = findString(signed, "upload_url", "uploadUrl")
                ?: throw ThreeWsException("three.ws no devolvió el enlace temporal de subida.")
            val publicUrl = findString(signed, "public_url", "publicUrl")
                ?: throw ThreeWsException("three.ws no devolvió la URL pública de la foto.")
            checkedHttpsUrl(uploadUrl)
            checkedHttpsUrl(publicUrl)

            val request = Request.Builder()
                .url(uploadUrl)
                .put(bytes.toRequestBody(contentType.toMediaType()))
                .header("Content-Type", contentType)
                .build()
            Http.client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw ThreeWsException("No se pudo subir la foto (HTTP \${response.code}).", response.code)
                }
            }
            publicUrl
        }

    /**
     * Uses the official free 3D Studio for Teams create_model MCP tool.
     * The live schema uses quality, photo_urls and photo_subject.
     */
    suspend fun generate(
        prompt: String,
        apiKey: String,
        tier: String,
        photoUrls: List<String> = emptyList(),
        photoSubject: String? = null,
    ): ThreeWsModel = withContext(Dispatchers.IO) {
        val clean = prompt.trim()
        if (photoUrls.isEmpty() && clean.length !in 3..1000) {
            throw ThreeWsException("Describe un solo objeto con entre 3 y 1000 caracteres.")
        }
        if (photoUrls.isNotEmpty() && photoUrls.size !in 1..6) {
            throw ThreeWsException("Selecciona entre 1 y 6 fotos del mismo objeto.")
        }
        if (apiKey.isBlank()) throw ThreeWsException("Añade tu API Key de three.ws.")
        if (tier !in setOf("draft", "standard")) {
            throw ThreeWsException("Selecciona Draft o Standard. High puede consumir créditos.")
        }
        if (photoUrls.isNotEmpty() && (photoSubject == null || photoSubject !in PHOTO_SUBJECTS)) {
            throw ThreeWsException("Selecciona qué muestran las fotos.")
        }
        photoUrls.forEach(::checkedHttpsUrl)

        val args = JSONObject()
            .put("idempotency_key", UUID.randomUUID().toString())
        if (photoUrls.isEmpty()) {
            args.put("prompt", clean)
            args.put("quality", tier)
        } else {
            args.put("photo_urls", JSONArray(photoUrls))
            args.put("photo_subject", photoSubject)
            if (clean.isNotBlank()) args.put("prompt", clean)
        }

        var initial = callStudioTool("create_model", args, apiKey)
        var retries = 0
        while (initial.optString("status").equals("busy", ignoreCase = true) && retries < MAX_BUSY_RETRIES) {
            val retryAfter = initial.optInt("retry_after", 5).coerceIn(2, 60)
            delay(retryAfter * 1000L)
            initial = callStudioTool("create_model", args, apiKey)
            retries += 1
        }

        if (initial.optString("status").equals("busy", ignoreCase = true)) {
            throw toolFailure(initial, "El generador está ocupado. Inténtalo de nuevo más tarde.")
        }
        if (initial.optString("status").equals("failed", ignoreCase = true) ||
            initial.optString("status").equals("error", ignoreCase = true)
        ) {
            throw toolFailure(initial, "La generación 3D falló.")
        }

        val finished = when (initial.optString("status").lowercase()) {
            "pending", "queued", "running" -> {
                val jobId = findString(initial, "job_id", "jobId")
                    ?: throw ThreeWsException("three.ws no devolvió el identificador del trabajo.")
                waitForStudioJob(jobId, apiKey)
            }
            else -> initial
        }

        if (finished.optString("status").equals("failed", ignoreCase = true) ||
            finished.optString("status").equals("error", ignoreCase = true)
        ) {
            throw toolFailure(finished, "El servidor no pudo generar el modelo.")
        }
        modelFrom(finished, clean.ifBlank { "Modelo creado desde fotos" })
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
    /** Read the account's latest finished models. */
    suspend fun listMyModels(apiKey: String, limit: Int = 12): JSONObject =
        withContext(Dispatchers.IO) {
            require(limit in 1..48)
            callStudioTool("list_my_models", JSONObject().put("limit", limit), apiKey)
        }

    /** Create a new model version by describing a change in plain language. */
    suspend fun editModel(
        glbUrl: String,
        instruction: String,
        apiKey: String,
        previousPrompt: String? = null,
    ): JSONObject = withContext(Dispatchers.IO) {
        checkedHttpsUrl(glbUrl)
        val clean = instruction.trim()
        require(clean.length in 2..500) { "Describe el cambio en un máximo de 500 caracteres." }
        val args = JSONObject()
            .put("glb_url", glbUrl)
            .put("instruction", clean)
            .put("idempotency_key", UUID.randomUUID().toString())
        previousPrompt?.trim()?.takeIf { it.isNotBlank() }?.let {
            args.put("previous_prompt", it.take(1000))
        }
        runModelTool("edit_model", args, apiKey)
    }

    /** Create a new styled version; the original model remains unchanged. */
    suspend fun restyleModel(
        glbUrl: String,
        style: String,
        apiKey: String,
        customStyle: String? = null,
        previousPrompt: String? = null,
    ): JSONObject = withContext(Dispatchers.IO) {
        checkedHttpsUrl(glbUrl)
        require(style in RESTYLE_STYLES) { "Selecciona un estilo compatible." }
        if (style == "custom" && customStyle.isNullOrBlank()) {
            throw ThreeWsException("Describe el estilo personalizado.")
        }
        val args = JSONObject()
            .put("glb_url", glbUrl)
            .put("style", style)
            .put("idempotency_key", UUID.randomUUID().toString())
        customStyle?.trim()?.takeIf { style == "custom" && it.isNotBlank() }?.let {
            args.put("custom_style", it.take(200))
        }
        previousPrompt?.trim()?.takeIf { it.isNotBlank() }?.let {
            args.put("previous_prompt", it.take(1000))
        }
        runModelTool("restyle_model", args, apiKey)
    }

    /** Return an AR-capable link for Android Scene Viewer and iOS Quick Look. */
    suspend fun createArLink(glbUrl: String, apiKey: String): JSONObject =
        withContext(Dispatchers.IO) {
            checkedHttpsUrl(glbUrl)
            callStudioTool("ar_link", JSONObject().put("glb_url", glbUrl), apiKey)
        }

    private suspend fun runModelTool(
        name: String,
        args: JSONObject,
        apiKey: String,
    ): JSONObject {
        var result = callStudioTool(name, args, apiKey)
        var retries = 0
        while (result.optString("status").equals("busy", ignoreCase = true) &&
            retries < MAX_BUSY_RETRIES
        ) {
            delay(result.optInt("retry_after", 5).coerceIn(2, 60) * 1000L)
            result = callStudioTool(name, args, apiKey)
            retries++
        }
        if (result.optString("status").equals("busy", ignoreCase = true) ||
            result.optString("status").equals("failed", ignoreCase = true) ||
            result.optString("status").equals("error", ignoreCase = true)
        ) {
            throw toolFailure(result, "No se pudo completar la operación 3D.")
        }
        val jobId = findString(result, "job_id", "jobId")
        if (jobId != null && result.optString("status").lowercase() in setOf("pending", "queued", "running")) {
            val final = waitForStudioJob(jobId, apiKey)
            if (final.optString("status").equals("failed", ignoreCase = true) ||
                final.optString("status").equals("error", ignoreCase = true)
            ) {
                throw toolFailure(final, "El trabajo 3D falló.")
            }
            return final
        }
        return result
    }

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
        val requestBuilder = Request.Builder()
            .url("$BASE_URL/api/mcp-studio/teams")
            .header("Accept", "application/json, text/event-stream")
        if (apiKey.isNotBlank()) {
            requestBuilder.header("Authorization", "Bearer ${apiKey.trim()}")
        }
        val request = requestBuilder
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
        val source = findString(json, "glb_url", "glbUrl", "model_url", "modelUrl")
            ?: throw ThreeWsException(errorMessage(json, "three.ws terminó el trabajo pero no devolvió el enlace GLB."))
        val uri = checkedHttpsUri(source)
        val preview = if (uri.host == "three.ws" && uri.rawPath.orEmpty().startsWith("/forge/")) {
            "$BASE_URL/cdn\${uri.rawPath}"
        } else source
        val viewer = findString(json, "viewer_url", "viewerUrl")
            ?.takeIf { it.startsWith("https://") }
            ?: "$BASE_URL/viewer?src=\${URLEncoder.encode(preview, Charsets.UTF_8.name())}"
        val ar = findString(json, "ar_url", "arUrl")?.takeIf { it.startsWith("https://") }
        val creation = findString(json, "creation_id", "creationId", "id")
        val quality = findString(json, "quality", "tier") ?: "standard"
        val jointCount = findString(json, "joint_count", "jointCount")?.toIntOrNull() ?: 0
        val rigged = json.optBoolean("rigged", false) ||
            json.optBoolean("has_skeleton", false) || jointCount > 0
        return ThreeWsModel(
            prompt = prompt,
            glbUrl = source,
            downloadUrl = preview,
            viewerUrl = viewer,
            arUrl = ar,
            tier = quality,
            rigged = rigged,
            jointCount = jointCount,
            creationId = creation,
        )
    }

    private fun findString(json: JSONObject, vararg keys: String): String? {
        for (key in keys) {
            when (val value = json.opt(key)) {
                is String -> if (value.isNotBlank()) return value
                is Number -> return value.toString()
            }
        }
        val iterator = json.keys()
        while (iterator.hasNext()) {
            when (val value = json.opt(iterator.next())) {
                is JSONObject -> findString(value, *keys)?.let { return it }
                is JSONArray -> {
                    for (index in 0 until value.length()) {
                        val item = value.optJSONObject(index) ?: continue
                        findString(item, *keys)?.let { return it }
                    }
                }
            }
        }
        return null
    }

    private fun toolFailure(json: JSONObject, fallback: String): ThreeWsException {
        val reason = findString(json, "reason", "message", "error") ?: fallback
        val remedy = findString(json, "remedy")
        val retryAfter = findString(json, "retry_after", "retryAfter")?.toIntOrNull()
        return ThreeWsException(
            if (!remedy.isNullOrBlank()) "$reason $remedy" else reason,
            retryAfterSeconds = retryAfter,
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
        private const val MAX_STUDIO_JOB_POLLS = 90
        private const val MAX_BUSY_RETRIES = 3
        private const val STUDIO_JOB_POLL_MS = 4_000L
        private const val MAX_PHOTO_BYTES = 8 * 1024 * 1024
        private val PHOTO_SUBJECTS = setOf("product", "object", "artwork", "character_design", "place_or_scene")
        private val RESTYLE_STYLES = setOf(
            "low_poly", "voxel", "brick", "voronoi", "clay", "toon", "plush",
            "metallic", "wood", "marble", "glass", "gold", "custom",
        )
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    }
}
