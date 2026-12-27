package com.schedule.rachelding.data

import com.schedule.rachelding.data.local.ZfSession
import com.schedule.rachelding.data.model.CachedSchedule
import com.schedule.rachelding.data.model.CourseBlock
import com.schedule.rachelding.data.model.StudentInfo
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.TreeSet
import java.util.concurrent.TimeUnit

/**
 * 哈商大正方新版教务的只读客户端。
 *
 * 登录不在原生层做：WebView 已经完成 WebVPN + 学校统一身份认证 + 正方登录，
 * 调用方把 [ZfSession] 里的会话根地址和 Cookie 交给这里即可。
 *
 * 所有接口都是正方新版（/jwglxt）的标准页面接口：
 *   课表 /kbcx/xskbcx_cxXsKb.html?gnmkdm=N2151       POST xnm, xqm
 *   成绩 /cjcx/cjcx_cxDgXscj.html?doType=query&...    POST xnm, xqm, queryModel.*
 *   考场 /kwgl/kscx_cxXsksxxIndex.html?doType=query... POST xnm, xqm, queryModel.*
 *
 * 注意：请求不跟随重定向。会话失效时正方/WebVPN 通常直接 302 到登录页；
 * 跟随重定向既拿不到 JSON，也可能把 Cookie 带往不相关的主机。
 */
class ZfClient(
    session: ZfSession,
    private val client: OkHttpClient = defaultHttpClient(),
) {
    private val baseUrl: String = session.baseUrl.trimEnd('/')
    private val cookie: String = session.cookie
    private val ua: String = session.userAgent.ifBlank { DESKTOP_UA }

    class SessionExpiredException(message: String = "WebVPN 会话已失效，请重新登录") : IOException(message)

    data class ZfScheduleResult(
        val schedule: CachedSchedule,
        val termStart: String = "",
    )

    data class ZfGrade(
        val course: String,
        val score: String,
        val credit: String,
        val gpa: String,
        val teacher: String,
        val courseType: String,
        val examType: String,
        val courseId: String,
        val className: String,
        val department: String,
        val studentName: String,
        val studentId: String,
        val academicYear: String = "",
        val termName: String = "",
        val courseMark: String = "",
    )

    data class ZfExam(
        val course: String,
        val examName: String,
        val time: String,
        val place: String,
        val seat: String,
        val teacher: String,
        val courseId: String,
        val session: String,
        val studentName: String,
        val studentId: String,
    )

    fun fetchSchedule(term: TermSpec, wantTermStart: Boolean = false): ZfScheduleResult {
        val xqm = termCode(term.term)
        val url = "$baseUrl/kbcx/xskbcx_cxXsKb.html?gnmkdm=N2151"
        val form = FormBody.Builder()
            .add("xnm", term.xnm.toString())
            .add("xqm", xqm)
            .add("kzlx", "ck")
            .build()
        val raw = postJson(url, form)
        val schedule = parseSchedule(JSONObject(raw), term)
        val termStart = if (wantTermStart) runCatching { fetchTermStart(term) }.getOrDefault("") else ""
        return ZfScheduleResult(schedule, termStart)
    }

    fun fetchScores(year: Int, term: Int): List<ZfGrade> {
        val url = "$baseUrl/cjcx/cjcx_cxDgXscj.html?doType=query&gnmkdm=N305005"
        val form = queryForm(year, term)
        val raw = postJson(url, form)
        val items = JSONObject(raw).optJSONArray("items") ?: return emptyList()
        val out = ArrayList<ZfGrade>(items.length())
        for (i in 0 until items.length()) {
            val o = items.optJSONObject(i) ?: continue
            out.add(
                ZfGrade(
                    course = text(o, "kcmc"),
                    score = text(o, "cj"),
                    credit = text(o, "xf"),
                    gpa = text(o, "jd"),
                    teacher = text(o, "jsxm"),
                    courseType = text(o, "kcxzmc").ifBlank { text(o, "kcxz") },
                    examType = text(o, "ksxz"),
                    courseId = text(o, "kch_id").ifBlank { text(o, "kch") },
                    className = text(o, "jxbmc"),
                    department = text(o, "kkbmmc"),
                    studentName = text(o, "xm"),
                    studentId = text(o, "xh"),
                    academicYear = text(o, "xnmc").ifBlank { text(o, "xnm") }.ifBlank { year.toString() },
                    termName = text(o, "xqmmc").ifBlank {
                        when (term) {
                            1 -> "第一学期"
                            2 -> "第二学期"
                            else -> ""
                        }
                    },
                    courseMark = text(o, "kcbj"),
                )
            )
        }
        return out
    }

    fun fetchExams(year: Int, term: Int): List<ZfExam> {
        val url = "$baseUrl/kwgl/kscx_cxXsksxxIndex.html?doType=query&gnmkdm=N358105"
        val form = queryForm(year, term)
        val raw = postJson(url, form)
        val items = JSONObject(raw).optJSONArray("items") ?: return emptyList()
        val out = ArrayList<ZfExam>(items.length())
        for (i in 0 until items.length()) {
            val o = items.optJSONObject(i) ?: continue
            out.add(
                ZfExam(
                    course = text(o, "kcmc"),
                    examName = expandExamSemester(text(o, "ksmc")),
                    time = text(o, "kssj"),
                    place = text(o, "cdmc"),
                    seat = text(o, "zwh"),
                    teacher = normalizeExamTeacher(text(o, "jsxx")),
                    courseId = text(o, "kch"),
                    session = text(o, "kssj"),
                    studentName = text(o, "xm"),
                    studentId = text(o, "xh"),
                )
            )
        }
        return out
    }

    private fun queryForm(year: Int, term: Int): FormBody {
        val form = FormBody.Builder()
            .add("xnm", year.toString())
            .add("xqm", termCode(term))
            .add("_search", "false")
            .add("nd", System.currentTimeMillis().toString())
            .add("queryModel.showCount", "1000")
            .add("queryModel.currentPage", "1")
            .add("queryModel.sortName", "")
            .add("queryModel.sortOrder", "asc")
            .add("time", "0")
        return form.build()
    }

    private fun postJson(url: String, form: FormBody): String {
        val request = Request.Builder()
            .url(url)
            .header("Cookie", cookie)
            .header("User-Agent", ua)
            .header("Referer", "$baseUrl/")
            .header("X-Requested-With", "XMLHttpRequest")
            .header("Accept", "application/json, text/javascript, */*; q=0.01")
            .post(form)
            .build()
        val response = try {
            client.newCall(request).execute()
        } catch (e: IOException) {
            throw IOException("网络请求失败：${e.message ?: e.javaClass.simpleName}")
        }
        response.use { r ->
            if (r.code in 300..399) throw SessionExpiredException()
            if (!r.isSuccessful) throw IOException("教务系统请求失败（HTTP ${r.code}）")
            val body = r.body?.string().orEmpty()
            val trimmed = body.trim()
            if (trimmed.isEmpty() || !trimmed.startsWith("{")) {
                val loginHint = body.contains("login_slogin", true) ||
                    body.contains("统一身份认证", true) ||
                    body.contains("<html", true)
                throw SessionExpiredException(if (loginHint) "WebVPN 会话已失效，请重新登录" else "教务系统返回了无法识别的数据")
            }
            return trimmed
        }
    }

    private fun fetchTermStart(term: TermSpec): String {
        for (path in CALENDAR_PATHS) {
            val request = Request.Builder()
                .url("$baseUrl$path")
                .header("Cookie", cookie)
                .header("User-Agent", ua)
                .header("Referer", "$baseUrl/")
                .get()
                .build()
            val body = runCatching {
                client.newCall(request).execute().use { r ->
                    if (!r.isSuccessful) return@use ""
                    r.body?.string().orEmpty()
                }
            }.getOrDefault("")
            val m = CAL_RE.find(body) ?: continue
            val year = m.groupValues[1].toIntOrNull() ?: continue
            val termNum = m.groupValues[3].toIntOrNull() ?: continue
            if (year == term.xnm && termNum == term.term) return m.groupValues[4]
        }
        return ""
    }

    private fun parseSchedule(root: JSONObject, term: TermSpec): CachedSchedule {
        val xsxx = root.optJSONObject("xsxx")
        val kbItems = ArrayList<JSONObject>()
        flattenKb(root.optJSONArray("kbList"), kbItems)
        // 正方把带固定星期/节次的实践课放在 sjkList；只读 kbList 会漏课。
        // 没有星期/节次的军训、集中实践仍会在下面的解析中自动跳过。
        flattenKb(root.optJSONArray("sjkList"), kbItems)
        val merged = LinkedHashMap<String, CourseBlock>(kbItems.size.coerceAtLeast(8))

        for (course in kbItems) {
            val name = text(course, "kcmc").ifBlank { text(course, "kcname") }
            if (name.isEmpty()) continue
            val day = parseWeekday(course) ?: continue
            val weeksText = text(course, "zcd")
                .ifBlank { text(course, "zcmc") }
                .ifBlank { text(course, "qsjsz") }
            val weeks = parseWeeks(weeksText)
            if (weeks.isEmpty()) continue
            val rawSection = text(course, "jcs")
                .ifBlank { text(course, "jc") }
                .ifBlank { text(course, "jcd") }
            val sections = parseRawSections(rawSection)
            if (sections.isEmpty()) continue

            val place = text(course, "cdmc")
                .ifBlank { text(course, "jxdd") }
                .ifBlank { text(course, "cdbh") }
            val campus = text(course, "xqmc")
            val teacher = text(course, "xm").ifBlank { text(course, "jsxm") }
            val className = text(course, "jxbmc")
            for ((start, end) in sections) {
                val block = CourseBlock(
                    name = name,
                    place = place,
                    teacher = teacher,
                    campus = campus,
                    dayOfWeek = day,
                    startPeriod = start,
                    endPeriod = end,
                    weeks = weeks,
                    weeksText = weeksText,
                    className = className,
                )
                val key = "$name|$day|$start|$end|$place|$teacher|$className"
                val prev = merged[key]
                merged[key] = if (prev == null) {
                    block
                } else {
                    prev.copy(
                        weeks = (prev.weeks + block.weeks).distinct().sorted(),
                        weeksText = if (prev.weeksText.isBlank()) block.weeksText
                        else if (block.weeksText.isBlank() || prev.weeksText == block.weeksText) prev.weeksText
                        else "${prev.weeksText} ${block.weeksText}",
                    )
                }
            }
        }

        val courses = merged.values.sortedWith(
            compareBy({ it.dayOfWeek }, { it.startPeriod }, { it.endPeriod }, { it.name })
        )
        val student = StudentInfo(
            name = textOrNull(xsxx, "XM").ifBlank { textOrNull(xsxx, "xm") },
            studentId = textOrNull(xsxx, "XH").ifBlank { textOrNull(xsxx, "xh") },
            className = textOrNull(xsxx, "BJMC").ifBlank { textOrNull(xsxx, "bjmc") },
        )
        return CachedSchedule(
            xnm = term.xnm,
            term = term.term,
            fetchedAt = System.currentTimeMillis(),
            student = student,
            courses = courses,
        )
    }

    private fun flattenKb(array: JSONArray?, out: MutableList<JSONObject>) {
        if (array == null) return
        for (i in 0 until array.length()) {
            when (val item = array.opt(i)) {
                is JSONObject -> out.add(item)
                is JSONArray -> flattenKb(item, out)
            }
        }
    }

    private fun parseWeekday(course: JSONObject): Int? {
        for (key in arrayOf("xqj", "week_day", "xqjmc", "weekday")) {
            val text = text(course, key).trim()
            if (text.isEmpty()) continue
            WEEKDAY_NUM_RE.find(text)?.value?.toIntOrNull()?.let { if (it in 1..7) return it }
            for ((ch, num) in WEEKDAY_CN) if (ch in text) return num
        }
        return null
    }

    private fun parseWeeks(weekText: String?): List<Int> {
        val text = weekText?.trim().orEmpty()
        if (text.isEmpty()) return emptyList()
        val weeks = TreeSet<Int>()
        for (rawPart in WEEK_SPLIT_RE.split(text)) {
            val part = rawPart.trim()
            if (part.isEmpty()) continue
            val odd = "单" in part
            val even = "双" in part
            val cleaned = ODD_EVEN_BRACKET_RE.replace(part, "")
            val nums = DIGITS_RE.findAll(cleaned).mapNotNull { it.value.toIntOrNull() }.toList()
            if (nums.isEmpty()) continue
            val start = if (nums.size == 1) nums[0] else minOf(nums[0], nums[1])
            val end = if (nums.size == 1) nums[0] else maxOf(nums[0], nums[1])
            for (w in start..end) {
                if (w <= 0) continue
                if (odd && w % 2 == 0) continue
                if (even && w % 2 == 1) continue
                weeks.add(w)
            }
        }
        return weeks.toList()
    }

    private fun parseRawSections(raw: String?): List<Pair<Int, Int>> {
        val text = raw?.trim().orEmpty()
        if (text.isEmpty()) return emptyList()
        val out = ArrayList<Pair<Int, Int>>(2)
        for (part in text.split(',', '，', ';', '；', '、')) {
            val nums = DIGITS_RE.findAll(part).mapNotNull { it.value.toIntOrNull() }.filter { it > 0 }.toList()
            if (nums.isEmpty()) continue
            out.add(nums.min() to nums.max())
        }
        return out
    }

    private fun termCode(term: Int): String = when (term) {
        0 -> ""
        1 -> "3"
        2 -> "12"
        3 -> "16"
        else -> "3"
    }

    private fun text(o: JSONObject, key: String): String =
        if (o.isNull(key)) "" else o.optString(key).trim()

    /**
     * 正方考场接口里的 ksmc 会把学年压成 4 位：2627-1-24级-2。
     * 统一展开成 2026-2027-1-24级-2，避免看起来像 2627 年。
     * 已经是 2026-2027-... 的字符串原样返回。
     */
    private fun expandExamSemester(raw: String): String {
        val value = raw.trim()
        if (value.isEmpty() || Regex("""^\d{4}-\d{4}""").containsMatchIn(value)) return value
        val match = Regex("""^(\d{2})(\d{2})-(\d+)(.*)$""").matchEntire(value) ?: return value
        return "20${match.groupValues[1]}-20${match.groupValues[2]}-${match.groupValues[3]}${match.groupValues[4]}"
    }

    /** 考场接口的 jsxx 形如“101763/卜迟武”，去掉前面的工号。 */
    private fun normalizeExamTeacher(raw: String): String =
        raw.trim().replace(Regex("""\d+\s*/\s*"""), "")

    private fun textOrNull(o: JSONObject?, key: String): String =
        if (o == null || o.isNull(key)) "" else o.optString(key).trim()

    companion object {
        private const val DESKTOP_UA =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/122.0.0.0 Safari/537.36"
        private val CALENDAR_PATHS = listOf(
            "/xtgl/index_cxAreaFive.html",
            "/xtgl/index_cxAreaFive.html?localeKey=zh_CN",
        )
        private val CAL_RE = Regex("""(\d{4})-(\d{4})学年\s*(\d+)\s*学期\s*[（(]\s*(\d{4}-\d{1,2}-\d{1,2})\s*至""")
        private val WEEK_SPLIT_RE = Regex("""[,，;；、\s]+""")
        private val ODD_EVEN_BRACKET_RE = Regex("""[（(]\s*[单双]\s*[)）]""")
        private val DIGITS_RE = Regex("""\d+""")
        private val WEEKDAY_NUM_RE = Regex("""[1-7]""")
        private val WEEKDAY_CN = mapOf('一' to 1, '二' to 2, '三' to 3, '四' to 4, '五' to 5, '六' to 6, '日' to 7, '天' to 7)

        fun defaultHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .protocols(listOf(Protocol.HTTP_1_1))
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .followRedirects(false)
            .followSslRedirects(false)
            .build()
    }
}
