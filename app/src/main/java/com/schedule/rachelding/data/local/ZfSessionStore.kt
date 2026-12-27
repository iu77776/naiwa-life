package com.schedule.rachelding.data.local

import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

/**
 * 哈商大正方教务的 WebVPN 会话。
 *
 * 登录（WebVPN + 统一身份认证 + 正方）由内置 WebView 完成；这里只保存之后
 * 原生请求需要的东西：
 *   · baseUrl：当前页面所在的网关/正方根地址（WebVPN 的 /http/webvpn<hex>/jwglxt 前缀会随会话变化）；
 *   · cookie：WebView 里当前的 Cookie 串；
 *   · csrf：可选，正方页面里拿到的 csrftoken。
 *
 * Cookie 和 csrf 用 Android Keystore 加密后落盘，和 URP 密码一样不进备份、
 * 不通过任何服务器中转。
 */
@Serializable
data class ZfSession(
    val baseUrl: String = "",
    val cookie: String = "",
    val csrf: String = "",
    val userAgent: String = "",
    val savedAt: Long = 0L,
)

class ZfSessionStore(context: Context) {

    private val file = File(context.applicationContext.filesDir, "zf_session.dat")
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    @Synchronized
    fun load(): ZfSession? {
        if (!file.exists()) return null
        return runCatching {
            val plain = Crypto.decryptOrNull(file.readText().trim()) ?: return null
            json.decodeFromString<ZfSession>(plain).takeIf { it.baseUrl.isNotBlank() && it.cookie.isNotBlank() }
        }.getOrNull()
    }

    @Synchronized
    fun save(session: ZfSession) {
        runCatching {
            val payload = session.copy(savedAt = System.currentTimeMillis())
            val cipher = Crypto.encrypt(json.encodeToString(payload))
            val tmp = File(file.parentFile, "${file.name}.tmp")
            tmp.writeText(cipher)
            if (!tmp.renameTo(file)) {
                file.writeText(cipher)
                tmp.delete()
            }
        }
    }

    @Synchronized
    fun clear() {
        runCatching { file.delete() }
    }
}
