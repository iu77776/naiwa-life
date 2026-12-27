package com.schedule.rachelding.ui.homework

import android.util.Base64
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.math.BigInteger
import java.security.KeyFactory
import java.security.interfaces.RSAPublicKey
import java.security.spec.X509EncodedKeySpec
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

/**
 * 智慧树/知到 只读客户端。
 *
 * 登录态来自 App 内 WebView（用户只需登录一次），这里不保存账号密码。
 * 接口不是官方公开 API：先读共享课列表，再按课程拉「作业/章节测试」和「期末考试」。
 * 只做展示，不调用保存答案、提交、重做等写接口。
 */
class ZhidaoApi(private val cookies: Map<String, String>) {

    data class Course(
        val courseId: String,
        val recruitId: String,
        val name: String,
    )

    data class Item(
        val key: String,
        val course: String,
        val title: String,
        val kind: String,
        val state: Int,
        val done: Boolean,
        val expired: Boolean,
        val endAt: Long?,
        val endText: String?,
        val answered: Int,
        val problemNum: Int,
        val score: String?,
    )

    private val http = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .writeTimeout(12, TimeUnit.SECONDS)
        .callTimeout(15, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private var examCKey: String? = null

    private val userAgent =
        "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) " +
            "Chrome/120.0.0.0 Mobile Safari/537.36"

    /** 一次拉取所有课程、作业/章节测试和期末考试，按来源、状态整理。 */
    suspend fun fetchAll(): List<Item> {
        val courses = fetchCourses()
        if (courses.isEmpty()) return emptyList()
        val map = LinkedHashMap<String, Item>()
        val lastHomeworkError = AtomicReference<Throwable?>(null)
        coroutineScope {
            val semaphore = Semaphore(6)
            val jobs = courses.flatMap { course ->
                listOf(
                    async {
                        semaphore.withPermit {
                            Triple(
                                course,
                                runCatching { fetchHomeworks(course, 1) }
                                    .onFailure { lastHomeworkError.set(it) }
                                    .getOrElse { emptyList() },
                                0,
                            )
                        }
                    },
                    async {
                        semaphore.withPermit {
                            Triple(
                                course,
                                runCatching { fetchHomeworks(course, 2) }
                                    .onFailure { lastHomeworkError.set(it) }
                                    .getOrElse { emptyList() },
                                1,
                            )
                        }
                    },
                    async {
                        semaphore.withPermit {
                            Triple(
                                course,
                                runCatching { fetchFinalExams(course) }.getOrElse { emptyList() },
                                2,
                            )
                        }
                    },
                )
            }
            for ((course, list, kind) in jobs.awaitAll()) {
                for (o in list) {
                    val item = toItem(
                        course = course,
                        o = o,
                        flag = if (kind == 0) 1 else 2,
                        isExam = kind == 2,
                    )
                    if (item != null) merge(map, item)
                }
            }
        }
        if (map.isEmpty() && lastHomeworkError.get() != null) {
            throw lastHomeworkError.get() as Throwable
        }
        return map.values.sortedWith(
            compareBy<Item>(
                { if (it.done) 2 else if (it.expired) 1 else 0 },
                { it.endAt ?: Long.MAX_VALUE },
                { it.course },
                { it.title },
            )
        )
    }

    private fun merge(map: MutableMap<String, Item>, item: Item) {
        val old = map[item.key]
        if (old == null) {
            map[item.key] = item
        } else {
            map[item.key] = old.copy(
                state = maxOf(old.state, item.state),
                done = old.done || item.done,
                answered = maxOf(old.answered, item.answered),
                problemNum = maxOf(old.problemNum, item.problemNum),
                score = item.score ?: old.score,
            )
        }
    }

    // ---------------- 课程 ----------------

    private suspend fun fetchCourses(): List<Course> = coroutineScope {
        val old0 = async { runCatching { fetchShareCourses(0) } }
        val old1 = async { runCatching { fetchShareCourses(1) } }
        val newest = async { runCatching { fetchNewCourses() } }
        val results = listOf(old0.await(), old1.await(), newest.await())
        val out = LinkedHashMap<String, Course>()
        for (result in results) {
            result.getOrElse { emptyList() }.forEach { c ->
                if (c.recruitId.isNotBlank()) out[c.courseId.ifBlank { c.recruitId }] = c
            }
        }
        if (out.isNotEmpty()) return@coroutineScope out.values.toList()
        val error = results.mapNotNull { it.exceptionOrNull() }.firstOrNull()
        if (error != null) throw error
        throw IllegalStateException("智慧树课程为空；可能是登录已失效，或该账号没有课程")
    }

    /** 共享课目录：老接口，secretStr 使用固定 HOME_KEY；进行中和已结束都拉。 */
    private fun fetchShareCourses(status: Int): List<Course> {
        val date = System.currentTimeMillis()
        val data = JSONObject()
            .put("status", status)
            .put("pageNo", 1)
            .put("pageSize", 50)
            .put("dateFormate", date)
        val form = FormBody.Builder()
            .add("secretStr", aesEncrypt(data.toString(), HOME_KEY))
            .add("dateFormate", date.toString())
            .build()
        val body = postForm(
            "https://onlineservice-api.zhihuishu.com/gateway/t/v1/student/course/share/queryShareCourseInfo",
            "onlineservice-api.zhihuishu.com",
            form,
            origin = "https://onlineweb.zhihuishu.com",
        )
        val root = JSONObject(body)
        val result = root.optJSONObject("result")
            ?: root.optJSONObject("data")
            ?: root
        val arr = result.optJSONArray("courseOpenDtos")
            ?: result.optJSONArray("courseList")
            ?: JSONArray()
        val out = ArrayList<Course>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val courseId = o.optString("courseId").trim()
            val recruitId = o.optString("recruitId").trim()
            val name = o.optString("courseName").trim()
            if (name.isBlank()) continue
            out.add(Course(courseId, recruitId, name))
        }
        return out
    }

    /** 新平台选修课目录。 */
    private fun fetchNewCourses(): List<Course> {
        val data = examPost(
            "/studentExam/gateway/t/v1/exam/listAllRecruits",
            JSONObject(),
        )
        val arr = when (val rt = data.opt("rt")) {
            is JSONArray -> rt
            is JSONObject -> rt.optJSONArray("list")
                ?: rt.optJSONArray("recruitList")
                ?: rt.optJSONArray("recruitListVos")
                ?: rt.optJSONArray("data")
                ?: JSONArray()
            else -> JSONArray()
        }
        val out = ArrayList<Course>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val courseId = o.optString("courseId").ifBlank { o.optString("courseID") }
            val recruitId = o.optString("recruitId").ifBlank {
                o.optString("recruitID").ifBlank { o.optString("id") }
            }
            val name = o.optString("courseName").ifBlank { o.optString("name") }
            if (name.isBlank() || recruitId.isBlank()) continue
            out.add(Course(courseId, recruitId, name))
        }
        return out
    }

    // ---------------- 作业/考试 ----------------

    private fun fetchHomeworks(course: Course, flag: Int): List<JSONObject> {
        val body = JSONObject()
            .put("recruitId", course.recruitId)
            .put("courseId", jsonValue(course.courseId))
            .put("flag", flag)
            .put("pageSize", 100)
            .put("pageNum", 0)
        val root = examPost("/studentExam/gateway/t/v1/student/getStudentHomework", body)
        val rt = root.optJSONObject("rt") ?: return emptyList()
        val arr = rt.optJSONArray("studentHomeworkList") ?: return emptyList()
        val out = ArrayList<JSONObject>()
        for (i in 0 until arr.length()) arr.optJSONObject(i)?.let { out.add(it) }
        return out
    }

    private fun fetchFinalExams(course: Course): List<JSONObject> {
        val body = JSONObject()
            .put("recruitId", course.recruitId)
            .put("courseId", jsonValue(course.courseId))
            .put("pageSize", 100)
            .put("pageNum", 0)
        val root = examPost("/studentExam/gateway/t/v1/student/getStudentFinalExam", body)
        val arr = when (val rt = root.opt("rt")) {
            is JSONArray -> rt
            is JSONObject -> rt.optJSONArray("studentFinalExamList")
                ?: rt.optJSONArray("finalExamList")
                ?: rt.optJSONArray("studentExamList")
                ?: rt.optJSONArray("list")
                ?: rt.optJSONArray("data")
            else -> null
        } ?: return emptyList()
        val out = ArrayList<JSONObject>()
        for (i in 0 until arr.length()) arr.optJSONObject(i)?.let { out.add(it) }
        return out
    }

    private fun toItem(course: Course, o: JSONObject, flag: Int, isExam: Boolean): Item? {
        val title = o.optString("examName").ifBlank {
            o.optString("name").ifBlank { o.optString("title") }
        }.trim()
        if (title.isBlank()) return null
        val state = o.optInt("state", o.optInt("status", 0))
        val endText = o.optString("endDate").ifBlank {
            o.optString("endTime").ifBlank { o.optString("examEndTime") }
        }.ifBlank { null }
        val endAt = parseDate(endText)
        // 作业的 flag=2 是「已完成/历史」；期末考试没有这个约定，只按 state 判断。
        val done = if (isExam) {
            state == 1 || state == 2 || state == 3
        } else {
            flag == 2 || state == 1 || state == 2 || state == 3
        }
        val expired = !done && endAt != null && endAt < System.currentTimeMillis()
        val key = if (isExam) {
            "exam:" + course.courseId + ":" + course.recruitId + ":" +
                o.optString("examId").ifBlank { o.optString("id") }.ifBlank { title }
        } else {
            "hw:" + course.courseId + ":" + course.recruitId + ":" +
                o.optString("id").ifBlank { o.optString("examId") }.ifBlank { title }
        }
        val score = when {
            o.has("achieve") && !o.isNull("achieve") -> o.optString("achieve")
            o.has("score") && !o.isNull("score") -> o.optString("score")
            else -> null
        }
        return Item(
            key = key,
            course = course.name,
            title = title,
            kind = if (isExam) "考试" else "作业",
            state = state,
            done = done,
            expired = expired,
            endAt = endAt,
            endText = endText,
            answered = o.optInt("achieveCount", -1),
            problemNum = o.optInt("problemNum", 0),
            score = score,
        )
    }

    // ---------------- 新平台加密请求 ----------------

    private fun examPost(path: String, payload: JSONObject): JSONObject {
        val prepared = prepareExamBody(payload)
        // 失败直接报错；之前每个请求失败都重新换 cKey 再试一次，多门课会一直转圈。
        val body = postExam(path, prepared)
        val json = JSONObject(body)
        val rt = json.opt("rt")
        if (rt == null || rt == JSONObject.NULL) {
            val msg = json.optString("msg").ifBlank { json.optString("message") }
            throw IllegalStateException(msg.ifBlank { "智慧树接口返回异常（登录可能已失效）" })
        }
        return json
    }

    @Synchronized
    private fun prepareExamBody(payload: JSONObject): String {
        val ckey = examCKey ?: getExamCKey().also { examCKey = it }
        return aesEncrypt(payload.toString(), ckey)
    }

    private fun postExam(path: String, secret: String): String {
        val form = FormBody.Builder().add("secretStr", secret).build()
        return postForm(
            "https://studentexam-api.zhihuishu.com$path",
            "studentexam-api.zhihuishu.com",
            form,
            origin = "https://onlineexamh5new.zhihuishu.com",
            extraHeaders = mapOf("X-Requested-With" to "mark.via", "Accept" to "*/*"),
        )
    }

    @Synchronized
    private fun getExamCKey(): String {
        val rsa = Cipher.getInstance("RSA/ECB/PKCS1Padding")
        val pub = KeyFactory.getInstance("RSA")
            .generatePublic(X509EncodedKeySpec(Base64.decode(EXAM_PUBLIC_KEY, Base64.DEFAULT))) as RSAPublicKey
        rsa.init(Cipher.ENCRYPT_MODE, pub)
        val uid = Base64.encodeToString(
            rsa.doFinal("""{"module":3}""".toByteArray(Charsets.UTF_8)),
            Base64.NO_WRAP,
        )
        val body = get(
            "https://appcomm-user.zhihuishu.com/app-commserv-user/c/has?uid=" +
                java.net.URLEncoder.encode(uid, "UTF-8"),
            "appcomm-user.zhihuishu.com",
            origin = "https://hike-teaching-center.polymas.com",
        )
        val sl = JSONObject(body).optJSONObject("rt")?.optString("sl").orEmpty()
        if (sl.isBlank()) throw IllegalStateException("没有拿到智慧树会话密钥")
        val raw = BigInteger(1, Base64.decode(sl, Base64.DEFAULT))
        val clear = raw.modPow(pub.publicExponent, pub.modulus).toByteArray()
        val start = clear.indexOf('{'.code.toByte()).let { if (it < 0) 0 else it }
        val text = String(clear, start, clear.size - start, Charsets.UTF_8)
        return JSONObject(text).optString("cKey").also {
            if (it.isBlank()) throw IllegalStateException("智慧树会话密钥无效")
        }
    }

    // ---------------- HTTP 基础 ----------------

    private fun get(url: String, host: String, origin: String): String {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", userAgent)
            .header("Accept", "application/json, text/plain, */*")
            .header("Accept-Language", "zh-CN,zh;q=0.9")
            .header("Cookie", cookie(host))
            .header("Origin", origin)
            .header("Referer", "$origin/")
            .build()
        http.newCall(req).execute().use { resp ->
            val text = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) throw IllegalStateException("智慧树接口 HTTP ${resp.code}")
            return text
        }
    }

    private fun postForm(
        url: String,
        host: String,
        form: FormBody,
        origin: String,
        extraHeaders: Map<String, String> = emptyMap(),
    ): String {
        val builder = Request.Builder()
            .url(url)
            .header("User-Agent", userAgent)
            .header("Accept", "application/json, text/plain, */*")
            .header("Accept-Language", "zh-CN,zh;q=0.9")
            .header("Cookie", cookie(host))
            .header("Origin", origin)
            .header("Referer", "$origin/")
        extraHeaders.forEach { (k, v) -> builder.header(k, v) }
        builder.post(form)
        http.newCall(builder.build()).execute().use { resp ->
            val text = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) throw IllegalStateException("智慧树接口 HTTP ${resp.code}")
            return text
        }
    }

    private fun cookie(host: String): String {
        // 子域名可能只有 acw_tc，真正登录态在 .zhihuishu.com 上；
        // 合并主域和 passport 的 Cookie，避免请求 studentexam-api 时把 CASLOGC 漏掉。
        val merged = LinkedHashMap<String, String>()
        listOf(
            cookies[host],
            cookies["www.zhihuishu.com"],
            cookies["passport.zhihuishu.com"],
        ).filterNot { it.isNullOrBlank() }.forEach { raw ->
            raw!!.split(';').forEach { seg ->
                val text = seg.trim()
                val eq = text.indexOf('=')
                if (eq > 0) {
                    val name = text.substring(0, eq).trim()
                    if (name.isNotEmpty() && !merged.containsKey(name)) {
                        merged[name] = text.substring(eq + 1).trim()
                    }
                }
            }
        }
        return merged.entries.joinToString("; ") { "${it.key}=${it.value}" }
    }

    private fun jsonValue(value: String): Any =
        if (value.toLongOrNull() != null) value.toLong() else value

    private fun aesEncrypt(text: String, key: String): String {
        val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
        cipher.init(
            Cipher.ENCRYPT_MODE,
            SecretKeySpec(key.toByteArray(Charsets.UTF_8), "AES"),
            IvParameterSpec(AES_IV),
        )
        return Base64.encodeToString(cipher.doFinal(text.toByteArray(Charsets.UTF_8)), Base64.NO_WRAP)
    }

    private fun parseDate(text: String?): Long? {
        if (text.isNullOrBlank() || text == "null") return null
        text.toLongOrNull()?.let { return if (it < 100_000_000_000L) it * 1000 else it }
        val formats = listOf("yyyy-MM-dd HH:mm:ss", "yyyy-MM-dd HH:mm", "yyyy-MM-dd")
        for (pattern in formats) {
            try {
                SimpleDateFormat(pattern, Locale.CHINA).parse(text)?.let { return it.time }
            } catch (_: Exception) {
            }
        }
        return try {
            java.time.OffsetDateTime.parse(text).toInstant().toEpochMilli()
        } catch (_: Exception) {
            null
        }
    }

    companion object {
        private const val HOME_KEY = "7q9oko0vqb3la20r"
        private val AES_IV = "1g3qqdh4jvbskb9x".toByteArray(Charsets.UTF_8)
        // 与智慧树前端 genKeyPair() 使用的公钥一致（用于 cKey 握手，不用于登录密码）。
        private const val EXAM_PUBLIC_KEY =
            "MIGfMA0GCSqGSIb3DQEBAQUAA4GNADCBiQKBgQCgfZmpLpPEpEFRKBe+ZjWJUjPe+" +
                "7qg7pGqcfN3j2egJ8H2mrKwaEqZEnPnpi2O3hN8HRyaFozDOp8gwZiYfiIZjWy0" +
                "Jr/FNAiiKYh5bq0GsEn+ieMmRyJg/+i1rqizhvCXvFdrdGhFTw5EBwTpsGdwe1ut" +
                "dlrvIJUAFWj9Yh4qbQIDAQAB"
    }
}
