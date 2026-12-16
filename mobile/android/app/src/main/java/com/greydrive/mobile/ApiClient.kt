package com.greydrive.mobile

import android.content.ContentResolver
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

class ApiException(message: String) : IOException(message)

data class LoginState(val accessToken: String, val refreshToken: String?)

data class FileEntry(
    val id: Long,
    val name: String,
    val size: Long,
    val folder: Boolean,
    val mimeType: String?,
    val updatedAt: String?,
)

class ApiClient(server: String) {

    @Volatile
    var token: String? = null

    @Volatile
    var refreshToken: String? = null

    @Volatile
    var baseUrl: String = normalize(server)

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .build()

    private val jsonType = "application/json; charset=utf-8".toMediaType()
    private val binType = "application/octet-stream".toMediaType()

    fun updateServer(server: String) {
        baseUrl = normalize(server)
    }

    suspend fun login(username: String, password: String): LoginState = withContext(Dispatchers.IO) {
        val data = request(
            "POST", "/auth/login",
            JSONObject().put("username", username).put("password", password).toString(),
        )
        if (data.optBoolean("mfaRequired") || data.optBoolean("mfaSetupRequired")) {
            throw ApiException("该账号需要二次验证，请先在桌面端完成 MFA 绑定")
        }
        val access = data.optString("accessToken")
        if (access.isBlank()) throw ApiException("登录失败：未返回 accessToken")
        token = access
        refreshToken = if (data.isNull("refreshToken")) null
        else data.optString("refreshToken").takeIf { it.isNotBlank() }
        LoginState(access, refreshToken)
    }

    suspend fun list(folderId: Long): List<FileEntry> = withContext(Dispatchers.IO) {
        val folders = request(
            "GET",
            "/folders?parentId=$folderId&page=1&size=200",
            null,
        ).optJSONArray("items") ?: org.json.JSONArray()

        val files = request(
            "GET",
            "/files?folderId=$folderId&page=1&size=200&sort=updatedAt,desc",
            null,
        ).optJSONArray("items") ?: org.json.JSONArray()

        val result = ArrayList<FileEntry>()
        for (i in 0 until folders.length()) {
            val item = folders.getJSONObject(i)
            result += FileEntry(
                id = item.optLong("id"),
                name = item.optString("name"),
                size = 0,
                folder = true,
                mimeType = null,
                updatedAt = item.optString("updatedAt").takeIf { it.isNotBlank() },
            )
        }
        for (i in 0 until files.length()) {
            val item = files.getJSONObject(i)
            result += FileEntry(
                id = item.optLong("id"),
                name = item.optString("name"),
                size = item.optLong("size"),
                folder = false,
                mimeType = item.optString("mimeType").takeIf { it.isNotBlank() },
                updatedAt = item.optString("updatedAt").takeIf { it.isNotBlank() },
            )
        }
        result
    }

    suspend fun upload(uri: Uri, resolver: ContentResolver, fallbackName: String): String =
        withContext(Dispatchers.IO) {
            val (name, size) = queryFile(uri, resolver, fallbackName)
            if (size < 0) throw ApiException("无法读取文件大小")

            val init = request(
                "POST", "/uploads",
                JSONObject().put("fileName", name).put("size", size).toString(),
            )
            val uploadId = init.optString("uploadId")
            val chunkSize = init.optInt("chunkSize", 8 * 1024 * 1024)
            val total = init.optInt("totalChunks")
            if (uploadId.isBlank() || total <= 0) throw ApiException("初始化上传失败")

            resolver.openInputStream(uri)?.use { input ->
                val buffer = ByteArray(chunkSize)
                for (index in 0 until total) {
                    var read = 0
                    while (read < chunkSize) {
                        val n = input.read(buffer, read, chunkSize - read)
                        if (n <= 0) break
                        read += n
                    }
                    if (read <= 0) break
                    val body = if (read == chunkSize) buffer else buffer.copyOf(read)
                    request(
                        "PUT",
                        "/uploads/$uploadId/chunks/$index",
                        body,
                        "application/octet-stream",
                    )
                }
            } ?: throw ApiException("无法读取文件")

            request("POST", "/uploads/$uploadId/complete", "{}")
            name
        }

    private fun queryFile(uri: Uri, resolver: ContentResolver, fallbackName: String): Pair<String, Long> {
        var name = fallbackName
        var size = -1L
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIndex >= 0) name = cursor.getString(nameIndex) ?: name
                    if (sizeIndex >= 0 && !cursor.isNull(sizeIndex)) size = cursor.getLong(sizeIndex)
                }
            }
        return name to size
    }

    private fun request(
        method: String,
        path: String,
        body: String?,
        contentType: String = "application/json",
    ): JSONObject {
        val payload = body?.toByteArray(Charsets.UTF_8)
        return request(method, path, payload, contentType)
    }

    private fun request(
        method: String,
        path: String,
        body: ByteArray?,
        contentType: String,
    ): JSONObject {
        val builder = Request.Builder().url(baseUrl + path)
        token?.let { builder.header("Authorization", "Bearer $it") }
        val requestBody = when {
            body == null -> null
            contentType.startsWith("application/json") -> body.toRequestBody(jsonType)
            else -> body.toRequestBody(binType)
        }
        builder.method(method, requestBody)
        client.newCall(builder.build()).execute().use { response ->
            val text = response.body?.string().orEmpty()
            val root = try {
                if (text.isBlank()) JSONObject() else JSONObject(text)
            } catch (e: Exception) {
                throw ApiException("服务返回异常（HTTP ${response.code}）")
            }
            val code = root.optInt("code", -1)
            if (!response.isSuccessful || code != 0) {
                val message = root.optString("message").takeIf { it.isNotBlank() }
                    ?: "HTTP ${response.code}"
                throw ApiException(message)
            }
            return root.optJSONObject("data") ?: JSONObject()
        }
    }

    companion object {
        fun normalize(server: String): String {
            var value = server.trim().trimEnd('/')
            if (value.isEmpty()) value = "http://10.0.2.2:20020"
            if (!value.startsWith("http://") && !value.startsWith("https://")) {
                value = "http://$value"
            }
            if (!value.endsWith("/api/v1")) value += "/api/v1"
            return value
        }
    }
}
