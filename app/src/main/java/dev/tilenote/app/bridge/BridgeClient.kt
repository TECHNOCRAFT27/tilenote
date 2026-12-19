package dev.tilenote.app.bridge

import android.content.Context
import android.os.Build
import dev.tilenote.core.document.codec.LibraryCodec
import dev.tilenote.core.document.model.ElementKind
import dev.tilenote.core.document.model.Library
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.net.URLEncoder
import java.util.UUID

/**
 * Blocking HTTP client for the TileNote Bridge (bridge/server.py). Callers run it off the
 * main thread. It only ever talks to the bridge URL the user typed into Settings; nothing
 * is uploaded until they press Push or Pull.
 *
 * Push sends referenced media first, then `library.json`, so a laptop pulling the library
 * can immediately resolve images and audio. Pull downloads missing media referenced by
 * the incoming library into app-private `files/media/` and rewrites element targets to
 * those local paths, keeping the renderer's "absolute file path" contract intact.
 */
class BridgeClient(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences("bridge", Context.MODE_PRIVATE)

    data class PushResult(
        val mediaUploaded: Int,
        val mediaDeduped: Int,
        val libraryCreated: Boolean,
        val bytes: Long,
    )

    fun pushLibrary(rawUrl: String, library: Library): PushResult {
        val base = normalizeUrl(rawUrl) ?: throw IOException(INVALID_URL)
        val deviceId = ensureDevice(base)
        val seen = HashSet<String>()
        var uploaded = 0
        var deduped = 0
        for (notebook in library.notebooks) {
            for (page in notebook.pages) {
                for (element in page.elements) {
                    val kind = when (element.kind) {
                        ElementKind.IMAGE -> "image"
                        ElementKind.AUDIO -> "audio"
                        else -> null
                    } ?: continue
                    val file = File(element.target)
                    if (!file.isFile) continue
                    if (!seen.add(file.absolutePath)) continue
                    val result = upload(
                        base = base,
                        name = file.name,
                        kind = kind,
                        contentType = contentTypeFor(file.name, kind),
                        data = file.readBytes(),
                        deviceId = deviceId,
                    )
                    if (result.second) uploaded++ else deduped++
                }
            }
        }
        val encoded = LibraryCodec.encode(library).toByteArray(Charsets.UTF_8)
        val libraryResult = upload(
            base = base,
            name = "library.json",
            kind = "library",
            contentType = "application/json",
            data = encoded,
            deviceId = deviceId,
        )
        return PushResult(
            mediaUploaded = uploaded,
            mediaDeduped = deduped,
            libraryCreated = libraryResult.second,
            bytes = encoded.size.toLong(),
        )
    }

    fun pullLibrary(rawUrl: String, mediaDir: File): Library {
        val base = normalizeUrl(rawUrl) ?: throw IOException(INVALID_URL)
        val files = listFiles(base)
        val latest = files.firstOrNull { it.optString("kind") == "library" }
            ?: throw IOException("No library on the bridge yet. Push one from this tablet or from the desktop companion first.")
        val raw = download(base, latest.optString("url"))
        val pulled = try {
            LibraryCodec.decode(String(raw, Charsets.UTF_8))
        } catch (error: Exception) {
            throw IOException("That bridge library could not be read: ${error.message ?: "invalid file"}")
        }
        val mediaById = files.associateBy { it.optString("id") }
        val mediaByName = files
            .filter { it.optString("kind") == "image" || it.optString("kind") == "audio" }
            .groupBy { it.optString("name").lowercase() }
        mediaDir.mkdirs()
        val resolved = pulled.copy(
            notebooks = pulled.notebooks.map { notebook ->
                notebook.copy(
                    pages = notebook.pages.map { page ->
                        page.copy(
                            elements = page.elements.map { element ->
                                if (element.kind != ElementKind.IMAGE && element.kind != ElementKind.AUDIO) {
                                    return@map element
                                }
                                val rawTarget = element.target.trim()
                                if (rawTarget.isNotBlank() && !rawTarget.startsWith("/api/files/") && File(rawTarget).isFile) {
                                    return@map element
                                }
                                val apiId = Regex("/api/files/([A-Za-z0-9_-]+)").find(rawTarget)?.groupValues?.getOrNull(1)
                                    ?: rawTarget.takeIf { mediaById.containsKey(it) }
                                val byId = apiId?.let { mediaById[it] }
                                val name = fileNameOf(rawTarget).ifBlank { fileNameOf(element.label) }
                                val byName = mediaByName[name.lowercase()]?.firstOrNull()
                                val match = byId ?: byName ?: return@map element
                                val resolvedName = match.optString("name").ifBlank { name }
                                val destination = File(mediaDir, safeName(resolvedName))
                                if (!destination.isFile) {
                                    try {
                                        val data = download(base, match.optString("url"))
                                        if (data.isEmpty()) return@map element
                                        // Write to a sibling temp file first so an interrupted
                                        // download never leaves a half-written image/audio cached.
                                        val temp = File(mediaDir, destination.name + ".part")
                                        temp.writeBytes(data)
                                        if (!temp.renameTo(destination)) {
                                            temp.copyTo(destination, overwrite = true)
                                            temp.delete()
                                        }
                                    } catch (_: IOException) {
                                        return@map element
                                    }
                                }
                                element.copy(
                                    target = destination.absolutePath,
                                    label = element.label.ifBlank { resolvedName },
                                )
                            },
                        )
                    },
                )
            },
        )
        return resolved
    }

    private fun ensureDevice(base: String): String {
        // One stable install id, advertised to every bridge so the device list never grows
        // just because the user switched addresses or restarted the bridge.
        val deviceId = prefs.getString(KEY_DEVICE, null)?.takeIf { it.isNotBlank() }
            ?: "android-${UUID.randomUUID().toString().take(8)}"
        val cachedFor = prefs.getString(KEY_DEVICE_URL, null)
        val cached = prefs.getString(KEY_REGISTERED_ID, null)
        if (cachedFor == base && cached == deviceId) return deviceId
        val model = Build.MODEL?.takeIf { it.isNotBlank() } ?: "Android tablet"
        val body = JSONObject()
            .put("name", "TileNote on $model")
            .put("kind", "tablet")
            .put("deviceId", deviceId)
            .toString()
            .toByteArray(Charsets.UTF_8)
        val (code, response) = request("POST", "$base/api/devices/register", body, "application/json")
        if (code !in 200..299) throw IOException(httpError(response) ?: "The bridge refused this device (HTTP $code).")
        val id = JSONObject(String(response, Charsets.UTF_8))
            .optJSONObject("device")?.optString("id").orEmpty()
            .ifBlank { deviceId }
        prefs.edit()
            .putString(KEY_DEVICE, id)
            .putString(KEY_REGISTERED_ID, id)
            .putString(KEY_DEVICE_URL, base)
            .apply()
        return id
    }

    private fun listFiles(base: String): List<JSONObject> {
        val (code, body) = request("GET", "$base/api/files?limit=500", null, null)
        if (code !in 200..299) throw IOException(httpError(body) ?: "Could not read bridge files (HTTP $code).")
        val array = JSONObject(String(body, Charsets.UTF_8)).optJSONArray("files") ?: JSONArray()
        return (0 until array.length()).map { array.getJSONObject(it) }
    }

    private fun upload(
        base: String,
        name: String,
        kind: String,
        contentType: String,
        data: ByteArray,
        deviceId: String,
    ): Pair<JSONObject, Boolean> {
        val query = "name=${encode(name)}&kind=${encode(kind)}&deviceId=${encode(deviceId)}"
        val (code, body) = request("POST", "$base/api/files?$query", data, contentType)
        if (code !in 200..299) throw IOException(httpError(body) ?: "Uploading $name failed (HTTP $code).")
        val json = JSONObject(String(body, Charsets.UTF_8))
        return (json.optJSONObject("file") ?: JSONObject()) to json.optBoolean("created", false)
    }

    private fun download(base: String, path: String): ByteArray {
        if (path.isBlank()) throw IOException("The bridge returned a file without a download path.")
        val (code, body) = request("GET", base + if (path.startsWith("/")) path else "/$path", null, null)
        if (code !in 200..299) throw IOException(httpError(body) ?: "Download failed (HTTP $code).")
        return body
    }

    private fun request(method: String, url: String, body: ByteArray?, contentType: String?): Pair<Int, ByteArray> {
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = method
            connection.connectTimeout = 5000
            connection.readTimeout = 20000
            connection.instanceFollowRedirects = false
            connection.setRequestProperty("Accept", "application/json, */*")
            if (body != null) {
                connection.doOutput = true
                if (contentType != null) connection.setRequestProperty("Content-Type", contentType)
                connection.setFixedLengthStreamingMode(body.size)
                connection.outputStream.use { it.write(body) }
            }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val bytes = stream?.use { it.readBytes() } ?: ByteArray(0)
            return code to bytes
        } finally {
            connection.disconnect()
        }
    }

    private fun httpError(body: ByteArray): String? {
        if (body.isEmpty()) return null
        return try {
            JSONObject(String(body, Charsets.UTF_8)).optString("error").takeIf { it.isNotBlank() }
        } catch (_: Exception) {
            null
        }
    }

    companion object {
        const val INVALID_URL = "Enter a bridge URL like http://192.168.1.20:8787"

        /** Accepts "host:port" too; returns null when there is no host to talk to. */
        fun normalizeUrl(raw: String): String? {
            val trimmed = raw.trim().trimEnd('/')
            if (trimmed.isEmpty()) return null
            val withScheme = when {
                trimmed.startsWith("http://", true) || trimmed.startsWith("https://", true) -> trimmed
                trimmed.contains("://") -> return null // reject file:, ftp:, ws: and other schemes
                else -> "http://$trimmed"
            }
            return try {
                val uri = URI(withScheme)
                if (uri.host.isNullOrBlank()) null else withScheme
            } catch (_: Exception) {
                null
            }
        }

        private fun encode(value: String): String =
            URLEncoder.encode(value, "UTF-8").replace("+", "%20")

        private fun contentTypeFor(name: String, kind: String): String {
            val lower = name.lowercase()
            return when {
                lower.endsWith(".png") -> "image/png"
                lower.endsWith(".jpg") || lower.endsWith(".jpeg") -> "image/jpeg"
                lower.endsWith(".webp") -> "image/webp"
                lower.endsWith(".gif") -> "image/gif"
                lower.endsWith(".m4a") -> "audio/mp4"
                lower.endsWith(".mp3") -> "audio/mpeg"
                lower.endsWith(".wav") -> "audio/wav"
                lower.endsWith(".ogg") -> "audio/ogg"
                kind == "audio" -> "audio/mp4"
                else -> "application/octet-stream"
            }
        }

        private fun safeName(name: String): String =
            name.replace('/', '_').replace('\\', '_').trim().take(120).ifBlank { "media-${System.currentTimeMillis()}" }

        private fun fileNameOf(path: String): String {
            if (path.isBlank()) return ""
            return path.substringAfterLast('/').substringAfterLast('\\')
        }

        private const val KEY_DEVICE = "device_id"
        private const val KEY_REGISTERED_ID = "device_registered_id"
        private const val KEY_DEVICE_URL = "device_url"
    }
}
