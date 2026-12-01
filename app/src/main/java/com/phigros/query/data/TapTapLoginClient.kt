package com.phigros.query.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import java.util.UUID
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * TapTap device-code login, ported from catrong/phi-plugin and PhigrosLibrary.
 *
 * Flow:
 *  device/code -> show qrcode_url -> poll device/token -> account/profile
 *  -> LeanCloud authData login -> 25-char sessionToken.
 *
 * Only the resulting sessionToken is stored; no TapTap password is ever handled.
 */
class TapTapLoginClient {

    data class QrSession(
        val qrCodeUrl: String,
        val deviceCode: String,
        val deviceId: String,
        val expiresInSeconds: Int,
        val intervalSeconds: Int,
        val userCode: String,
        val verificationUrl: String,
    )

    sealed interface PollResult {
        data class Pending(val scanned: Boolean, val slowDown: Boolean = false) : PollResult
        data class Success(val sessionToken: String) : PollResult
        data class Failure(val message: String) : PollResult
    }

    /** A definitive authorization/data error; retrying the same device code will not help. */
    class TapTapAuthException(message: String) : IOException(message)

    suspend fun createSession(global: Boolean): QrSession = withContext(Dispatchers.IO) {
        val endpoint = if (global) GLOBAL else CN
        val deviceId = UUID.randomUUID().toString().replace("-", "")
        val info = JSONObject().put("device_id", deviceId).toString()
        val body = postMultipart(
            url = "${endpoint.authBase}/oauth2/v1/device/code",
            fields = listOf(
                "client_id" to endpoint.oauthClientId,
                "response_type" to "device_code",
                "scope" to "public_profile",
                "version" to "2.1",
                "platform" to "unity",
                "info" to info,
            ),
        )
        val root = parse(body)
        if (!root.optBoolean("success", true)) {
            throw IOException(errorMessage(root).ifBlank { "TapTap 二维码获取失败" })
        }
        val data = root.optJSONObject("data") ?: root
        val qrUrl = data.optString("qrcode_url")
        val deviceCode = data.optString("device_code")
        if (qrUrl.isBlank() || deviceCode.isBlank()) {
            throw IOException("TapTap 返回的二维码数据不完整")
        }
        QrSession(
            qrCodeUrl = qrUrl,
            deviceCode = deviceCode,
            deviceId = deviceId,
            expiresInSeconds = data.optInt("expires_in", 300).coerceAtLeast(30),
            intervalSeconds = data.optInt("interval", 2).coerceIn(1, 5),
            userCode = data.optString("user_code"),
            verificationUrl = data.optString("verification_url")
                .ifBlank { "https://accounts.taptap.cn/device" },
        )
    }

    suspend fun poll(global: Boolean, session: QrSession): PollResult = withContext(Dispatchers.IO) {
        val endpoint = if (global) GLOBAL else CN
        val info = JSONObject().put("device_id", session.deviceId).toString()
        val body = postMultipart(
            url = "${endpoint.authBase}/oauth2/v1/token",
            fields = listOf(
                "grant_type" to "device_token",
                "client_id" to endpoint.oauthClientId,
                "secret_type" to "hmac-sha-1",
                "code" to session.deviceCode,
                "version" to "1.0",
                "platform" to "unity",
                "info" to info,
            ),
        )
        val root = parse(body)

        if (root.optBoolean("success", false)) {
            val tokenData = root.optJSONObject("data") ?: root
            val profile = fetchProfile(endpoint, tokenData)
            return@withContext PollResult.Success(loginToLeanCloud(endpoint, profile, tokenData))
        }

        val data = root.optJSONObject("data")
        when (val error = data?.optString("error").orEmpty()) {
            "authorization_pending" -> PollResult.Pending(scanned = false)
            "authorization_waiting" -> PollResult.Pending(scanned = true)
            "slow_down" -> PollResult.Pending(scanned = false, slowDown = true)
            "expired_token" -> PollResult.Failure("二维码已过期，请刷新")
            "access_denied" -> PollResult.Failure("已取消 TapTap 授权")
            else -> {
                val message = errorMessage(root)
                PollResult.Failure(
                    message.ifBlank {
                        if (error.isBlank()) "TapTap 授权失败" else "TapTap 授权失败（$error）"
                    },
                )
            }
        }
    }

    private fun fetchProfile(endpoint: Endpoint, tokenData: JSONObject): JSONObject {
        val kid = tokenData.optString("kid")
        val macKey = tokenData.optString("mac_key")
        if (kid.isBlank() || macKey.isBlank()) {
            throw TapTapAuthException("TapTap 授权信息缺少签名参数")
        }
        val url = "${endpoint.apiBase}/account/profile/v1?client_id=${endpoint.oauthClientId}"
        val body = http(
            url = url,
            method = "GET",
            headers = mapOf("Authorization" to macAuthorization(url, "GET", kid, macKey)),
        )
        val root = parse(body)
        if (!root.optBoolean("success", true)) {
            throw TapTapAuthException(errorMessage(root).ifBlank { "TapTap 用户信息获取失败" })
        }
        return root.optJSONObject("data")
            ?: throw TapTapAuthException("TapTap 用户信息为空")
    }

    private fun loginToLeanCloud(
        endpoint: Endpoint,
        profile: JSONObject,
        tokenData: JSONObject,
    ): String {
        val merged = JSONObject()
        profile.keys().forEach { key -> merged.put(key, profile.get(key)) }
        tokenData.keys().forEach { key -> merged.put(key, tokenData.get(key)) }
        val payload = JSONObject()
            .put("authData", JSONObject().put("taptap", merged))
            .toString()

        val timestamp = System.currentTimeMillis() / 1000
        val sign = md5Hex("$timestamp${endpoint.lcAppKey}") + ",$timestamp"
        val body = http(
            url = "${endpoint.lcBase}/users",
            method = "POST",
            contentType = "application/json",
            body = payload.toByteArray(Charsets.UTF_8),
            headers = mapOf(
                "X-LC-Id" to endpoint.lcAppId,
                "X-LC-Sign" to sign,
            ),
        )
        val root = parse(body)
        val token = root.optString("sessionToken")
        if (token.isBlank()) {
            throw TapTapAuthException(
                errorMessage(root).ifBlank { "TapTap 登录成功，但未返回 Session Token" },
            )
        }
        return token
    }

    private fun errorMessage(root: JSONObject): String {
        val data = root.optJSONObject("data")
        return data?.optString("error_description").orEmpty()
            .ifBlank { data?.optString("msg").orEmpty() }
            .ifBlank { root.optString("error_description") }
            .ifBlank { root.optString("message") }
            .ifBlank { root.optString("error") }
            .ifBlank { root.optString("msg") }
    }

    private fun parse(text: String): JSONObject {
        if (text.isBlank()) throw IOException("TapTap 返回了空响应")
        return try {
            JSONObject(text)
        } catch (e: Exception) {
            throw IOException("TapTap 返回了无法解析的数据", e)
        }
    }

    private fun postMultipart(url: String, fields: List<Pair<String, String>>): String {
        val boundary = "----PhigrosQuery${UUID.randomUUID().toString().replace("-", "")}"
        val buffer = ByteArrayOutputStream()
        fields.forEach { (name, value) ->
            buffer.write("--$boundary\r\n".toByteArray(Charsets.UTF_8))
            buffer.write(
                "Content-Disposition: form-data; name=\"$name\"\r\n\r\n".toByteArray(Charsets.UTF_8),
            )
            buffer.write(value.toByteArray(Charsets.UTF_8))
            buffer.write("\r\n".toByteArray(Charsets.UTF_8))
        }
        buffer.write("--$boundary--\r\n".toByteArray(Charsets.UTF_8))
        return http(
            url = url,
            method = "POST",
            contentType = "multipart/form-data; boundary=$boundary",
            body = buffer.toByteArray(),
        )
    }

    private fun http(
        url: String,
        method: String,
        contentType: String? = null,
        body: ByteArray? = null,
        headers: Map<String, String> = emptyMap(),
    ): String {
        val connection = URL(url).openConnection() as HttpURLConnection
        return try {
            connection.connectTimeout = 15_000
            connection.readTimeout = 20_000
            connection.requestMethod = method
            connection.setRequestProperty("Accept", "application/json")
            connection.setRequestProperty("User-Agent", "LeanCloud-CSharp-SDK/1.0.3")
            headers.forEach { (key, value) -> connection.setRequestProperty(key, value) }
            if (body != null) {
                connection.doOutput = true
                if (contentType != null) connection.setRequestProperty("Content-Type", contentType)
                connection.outputStream.use { it.write(body) }
            }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            stream?.bufferedReader()?.use { it.readText() }.orEmpty()
        } finally {
            connection.disconnect()
        }
    }

    private data class Endpoint(
        val authBase: String,
        val apiBase: String,
        val oauthClientId: String,
        val lcBase: String,
        val lcAppId: String,
        val lcAppKey: String,
    )

    private companion object {
        val CN = Endpoint(
            authBase = "https://accounts.tapapis.cn",
            apiBase = "https://open.tapapis.cn",
            oauthClientId = "rAK3FfdieFob2Nn8Am",
            lcBase = "https://rak3ffdi.cloud.tds1.tapapis.cn/1.1",
            lcAppId = "rAK3FfdieFob2Nn8Am",
            lcAppKey = "Qr9AEqtuoSVS3zeD6iVbM4ZC0AtkJcQ89tywVyi0",
        )
        val GLOBAL = Endpoint(
            authBase = "https://accounts.tapapis.com",
            apiBase = "https://open.tapapis.com",
            oauthClientId = "kviehleldgxsagpozb",
            lcBase = "https://kviehlel.cloud.ap-sg.tapapis.com/1.1",
            lcAppId = "kviehleldgxsagpozb",
            lcAppKey = "tG9CTm0LDD736k9HMM9lBZrbeBGRmUkjSfNLDNib",
        )

        fun md5Hex(input: String): String =
            MessageDigest.getInstance("MD5")
                .digest(input.toByteArray(Charsets.UTF_8))
                .joinToString("") { "%02x".format(it) }
    }
}

/** Builds the TapTap MAC authorization header; kept internal for testability. */
internal fun macAuthorization(
    url: String,
    method: String,
    keyId: String,
    macKey: String,
    time: String,
    nonce: String,
): String {
    val parsed = URL(url)
    val port = if (parsed.port != -1) parsed.port.toString() else if (parsed.protocol == "https") "443" else "80"
    val uri = parsed.file
    val payload = "$time\n$nonce\n$method\n$uri\n${parsed.host}\n$port\n\n"
    val mac = Mac.getInstance("HmacSHA1")
    mac.init(SecretKeySpec(macKey.toByteArray(Charsets.UTF_8), "HmacSHA1"))
    val signature = Base64.getEncoder()
        .encodeToString(mac.doFinal(payload.toByteArray(Charsets.UTF_8)))
    return """MAC id="$keyId", ts="$time", nonce="$nonce", mac="$signature""""
}

private fun macAuthorization(url: String, method: String, keyId: String, macKey: String): String {
    val time = (System.currentTimeMillis() / 1000).toString().padStart(10, '0')
    val nonce = ByteArray(16)
        .also { SecureRandom().nextBytes(it) }
        .let { Base64.getEncoder().encodeToString(it) }
    return macAuthorization(url, method, keyId, macKey, time, nonce)
}
