package com.schedule.rachelding.ui.study

import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.schedule.rachelding.data.TermCalculator
import com.schedule.rachelding.data.ZfClient
import com.schedule.rachelding.data.ZfRepository
import com.schedule.rachelding.data.local.StudyNoteStore
import com.schedule.rachelding.data.local.StudySection
import com.schedule.rachelding.ui.login.WebVpnLoginActivity
import com.schedule.rachelding.ui.theme.BrandGreen
import com.schedule.rachelding.ui.theme.BrandGreenSoft
import com.schedule.rachelding.ui.theme.CardWhite
import com.schedule.rachelding.ui.theme.Hairline
import com.schedule.rachelding.ui.theme.InkDark
import com.schedule.rachelding.ui.theme.InkGray
import com.schedule.rachelding.ui.theme.InkMid
import com.schedule.rachelding.ui.theme.cds.CdsBorder
import com.schedule.rachelding.ui.theme.cds.CdsIcons
import com.schedule.rachelding.ui.theme.cds.CdsRadius
import com.schedule.rachelding.ui.theme.cds.CdsRole
import com.schedule.rachelding.ui.theme.cds.CdsSpace
import com.schedule.rachelding.ui.theme.cds.CdsType
import com.schedule.rachelding.ui.theme.cds.cdsTopHighlight
import kotlinx.coroutines.launch

/**
 * 哈商大正方成绩 / 考场。
 *
 * 和 URP、梧州的金智页面分开：正方没有图形验证码，登录在 WebVPN WebView 里完成，
 * 成绩接口直接复用同一份会话。这里只做当前学年（或指定学期）的只读查询，
 * 不挂后台轮询。
 */
@Composable
fun ZfScoreSection(
    repo: ZfRepository?,
    exam: Boolean = false,
    notes: StudyNoteStore? = null,
    haptic: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val initialTerm = remember { TermCalculator.autoTerm() }
    var year by rememberSaveable { mutableStateOf(initialTerm.xnm) }
    // 默认查“当前学期”。“本学年”口径并非所有正方学校都支持，先给最稳妥的当前学期。
    var termMode by rememberSaveable {
        mutableStateOf(if (initialTerm.term == 2) 2 else 1)
    }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var loadedOnce by remember { mutableStateOf(false) }
    var grades by remember { mutableStateOf<List<ZfClient.ZfGrade>>(emptyList()) }
    var exams by remember { mutableStateOf<List<ZfClient.ZfExam>>(emptyList()) }
    var fetchedAt by remember { mutableStateOf(0L) }
    var historyGrades by remember { mutableStateOf<List<ZfClient.ZfGrade>>(emptyList()) }
    var historyLoading by remember { mutableStateOf(false) }
    var historyLoaded by remember { mutableStateOf(false) }
    var historyError by remember { mutableStateOf<String?>(null) }
    var historyExpanded by rememberSaveable { mutableStateOf(false) }
    var sessionTick by remember { mutableStateOf(0) }
    val hasSession = remember(repo, sessionTick) { repo?.hasSession() == true }

    val webVpnLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val data = result.data ?: return@rememberLauncherForActivityResult
            val baseUrl = data.getStringExtra(WebVpnLoginActivity.EXTRA_BASE_URL).orEmpty()
            val cookie = data.getStringExtra(WebVpnLoginActivity.EXTRA_COOKIE).orEmpty()
            if (baseUrl.isNotBlank() && cookie.isNotBlank()) {
                repo?.saveSession(
                    baseUrl = baseUrl,
                    cookie = cookie,
                    csrf = data.getStringExtra(WebVpnLoginActivity.EXTRA_CSRF).orEmpty(),
                    userAgent = data.getStringExtra(WebVpnLoginActivity.EXTRA_USER_AGENT).orEmpty(),
                )
                error = null
                sessionTick++
            }
        }
    }
    val startWebVpn = {
        webVpnLauncher.launch(WebVpnLoginActivity.createIntent(ctx))
    }

    fun load() {
        if (loading || repo == null) return
        loading = true
        error = null
        loadedOnce = false
        grades = emptyList()
        exams = emptyList()
        fetchedAt = 0L
        scope.launch {
            if (exam) {
                repo.fetchExams(year, termMode).onSuccess {
                    exams = it
                    loadedOnce = true
                    fetchedAt = System.currentTimeMillis()
                }.onFailure {
                    error = it.message ?: it.javaClass.simpleName
                }
            } else {
                repo.fetchScores(year, termMode).onSuccess {
                    grades = it
                    loadedOnce = true
                    fetchedAt = System.currentTimeMillis()
                }.onFailure {
                    error = it.message ?: it.javaClass.simpleName
                }
            }
            loading = false
        }
    }

    fun loadHistory(force: Boolean = false) {
        if (exam || historyLoading || repo == null || !hasSession) return
        historyLoading = true
        historyError = null
        scope.launch {
            repo.fetchAllScores(initialTerm.xnm, force = force).onSuccess {
                historyGrades = it
                historyLoaded = true
            }.onFailure {
                historyError = it.message ?: it.javaClass.simpleName
            }
            historyLoading = false
        }
    }

    LaunchedEffect(hasSession, sessionTick, year, termMode) {
        if (hasSession) {
            load()
        }
    }
    LaunchedEffect(hasSession, sessionTick) {
        if (hasSession && !exam) loadHistory()
    }

    val itemCount = if (exam) exams.size else grades.size
    val zfSummary = remember(historyGrades, historyLoaded) {
        if (historyLoaded) summarizeZfGrades(historyGrades) else null
    }
    val zfHistoryRecords = remember(historyGrades, historyExpanded) {
        if (!historyExpanded) emptyList() else historyGrades.mapNotNull { g ->
            zfAttemptLabel(g)?.let { kind -> g to kind }
        }.distinctBy { (g, kind) ->
            listOf(g.courseId, g.course, g.academicYear, g.termName, g.score, kind).joinToString("|")
        }.sortedWith(
            compareByDescending<Pair<ZfClient.ZfGrade, String>> { it.first.academicYear }
                .thenByDescending { it.first.termName }
                .thenBy { it.first.course }
        )
    }

    Column(modifier.padding(horizontal = 20.dp)) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(CdsRadius.xxl))
                .background(CardWhite)
                .cdsTopHighlight()
                .border(0.5.dp, CdsBorder.hairline, RoundedCornerShape(CdsRadius.xxl))
                .padding(CdsSpace.lg),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CardSectionTitle(
                    icon = if (exam) CdsIcons.School else CdsIcons.EmojiEvents,
                    title = if (exam) "考试安排" else "成绩",
                    trailing = if (itemCount > 0) "$itemCount ${if (exam) "场" else "门"}" else "",
                )
                Spacer(Modifier.weight(1f))
                TextButton(
                    onClick = {
                        haptic()
                        load()
                        if (!exam) loadHistory(force = true)
                    },
                    enabled = hasSession && !loading && !(historyLoading && !exam),
                ) {
                    Text("刷新", fontSize = CdsType.bodySm, color = BrandGreen)
                }
            }

            if (!hasSession) {
                HintBlock(
                    title = if (exam) "登录 WebVPN 查看考场" else "登录 WebVPN 查看成绩",
                    desc = "哈商大教务在校外只能通过 WebVPN 访问。先在内置浏览器登录学校统一身份认证和正方教务，再回来读取。",
                    action = "打开 WebVPN 登录",
                    onAction = {
                        haptic()
                        startWebVpn()
                    },
                )
            } else {
                if (!exam) {
                    Spacer(Modifier.height(CdsSpace.sm))
                    ZfTotalsStrip(
                        summary = zfSummary,
                        loading = historyLoading,
                        error = historyError,
                    )
                }
                Spacer(Modifier.height(CdsSpace.sm))
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    TextButton(
                        onClick = { year-- },
                        enabled = year > 2018 && !loading,
                    ) {
                        Text("‹ 上一学年", fontSize = CdsType.caption, color = InkMid)
                    }
                    Text(
                        "$year-${year + 1}学年",
                        fontSize = CdsType.body,
                        fontWeight = FontWeight.SemiBold,
                        color = InkDark,
                    )
                    TextButton(
                        onClick = { year++ },
                        enabled = year < initialTerm.xnm && !loading,
                    ) {
                        Text("下一学年 ›", fontSize = CdsType.caption, color = InkMid)
                    }
                }

                Row(
                    Modifier.fillMaxWidth().padding(top = CdsSpace.xs),
                    horizontalArrangement = Arrangement.spacedBy(CdsSpace.sm),
                ) {
                    ZfModeChip("本学年", termMode == 0, enabled = !loading) { termMode = 0 }
                    ZfModeChip("第一学期", termMode == 1, enabled = !loading) { termMode = 1 }
                    ZfModeChip("第二学期", termMode == 2, enabled = !loading) { termMode = 2 }
                }

                when {
                    loading && itemCount == 0 -> Box(
                        Modifier.fillMaxWidth().padding(top = 36.dp, bottom = 36.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp),
                            strokeWidth = 2.dp,
                            color = InkMid,
                        )
                    }

                    error != null -> {
                        Spacer(Modifier.height(CdsSpace.md))
                        Text(
                            error ?: "读取失败",
                            fontSize = CdsType.bodySm,
                            lineHeight = 19.sp,
                            color = CdsRole.danger,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(CdsSpace.sm)) {
                            TextButton(onClick = { load() }, enabled = !loading) {
                                Text("重新读取", fontSize = CdsType.bodySm, color = BrandGreen)
                            }
                            TextButton(onClick = { startWebVpn() }, enabled = !loading) {
                                Text("WebVPN 重新登录", fontSize = CdsType.bodySm, color = BrandGreen)
                            }
                        }
                    }

                    itemCount == 0 -> if (loadedOnce) {
                        Text(
                            if (exam) "这段时间没有考试安排" else "这段时间没有成绩",
                            fontSize = CdsType.bodySm,
                            color = InkGray,
                            modifier = Modifier.padding(top = CdsSpace.lg, bottom = CdsSpace.lg),
                        )
                        TextButton(onClick = { haptic(); load() }, enabled = !loading) {
                            Text("重新读取", fontSize = CdsType.bodySm, color = BrandGreen)
                        }
                    } else {
                        HintBlock(
                            title = if (exam) "读取考场" else "读取成绩",
                            desc = if (exam) "点一下会去正方教务取一次本学年/本学期考试安排。"
                            else "点一下会去正方教务取一次本学年/本学期成绩。",
                            action = if (exam) "读取考场" else "读取成绩",
                            onAction = {
                                haptic()
                                load()
                            },
                        )
                    }

                    else -> {
                        if (!exam && grades.isNotEmpty()) {
                            val periodLabel = when (termMode) {
                                0 -> "本学年"
                                1 -> "第一学期"
                                else -> "第二学期"
                            }
                            Text(
                                "${periodLabel}所选学分之和 ${
                                    formatCredits(selectedCreditsOf(grades).toFloat())
                                }",
                                fontSize = CdsType.caption,
                                color = InkGray,
                                modifier = Modifier.padding(top = CdsSpace.sm),
                            )
                        }
                        Spacer(Modifier.height(CdsSpace.xs))
                        if (exam) {
                            exams.forEachIndexed { i, row ->
                                ZfExamRow(row)
                                if (i != exams.lastIndex) DividerLine()
                            }
                        } else {
                            grades.forEachIndexed { i, row ->
                                ZfGradeRow(row)
                                if (i != grades.lastIndex) DividerLine()
                            }
                        }
                        if (fetchedAt > 0L) {
                            Text(
                                "更新于 " + java.time.Instant.ofEpochMilli(fetchedAt)
                                    .atZone(java.time.ZoneId.systemDefault())
                                    .format(java.time.format.DateTimeFormatter.ofPattern("M月d日 HH:mm")),
                                fontSize = CdsType.caption,
                                color = InkGray,
                                modifier = Modifier.padding(top = CdsSpace.sm),
                            )
                        }
                    }
                }

                if (!exam) {
                    Spacer(Modifier.height(CdsSpace.lg))
                    DividerLine()
                    Spacer(Modifier.height(CdsSpace.md))
                    ZfHistorySection(
                        records = zfHistoryRecords,
                        loading = historyLoading,
                        loaded = historyLoaded,
                        error = historyError,
                        expanded = historyExpanded,
                        onToggle = {
                            haptic()
                            historyExpanded = !historyExpanded
                        },
                        onRetry = { loadHistory(force = true) },
                    )
                }
            }
        }

        if (exam) {
            Spacer(Modifier.height(20.dp))
            StickyNoteWall(
                section = StudySection.EXAM,
                notes = notes,
                haptic = haptic,
                title = "考试便签",
                hint = "复习重点、要带的证件、找辅导员问的事…",
            )
        }
    }
}

@Composable
private fun ZfModeChip(label: String, selected: Boolean, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(if (selected) BrandGreen else CardWhite)
            .border(0.5.dp, if (selected) BrandGreen else CdsBorder.hairline, RoundedCornerShape(50))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = CdsSpace.md, vertical = CdsSpace.xs),
    ) {
        Text(
            label,
            fontSize = CdsType.caption,
            color = if (selected) Color.White else InkMid,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
        )
    }
}

@Composable
private fun ZfGradeRow(row: ZfClient.ZfGrade) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = CdsSpace.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                row.course.ifBlank { "—" },
                fontSize = CdsType.body,
                fontWeight = FontWeight.Medium,
                color = InkDark,
            )
            val sub = listOfNotNull(
                row.teacher.takeIf { it.isNotBlank() },
                row.courseType.takeIf { it.isNotBlank() },
                row.className.takeIf { it.isNotBlank() },
            ).joinToString(" · ")
            if (sub.isNotBlank()) {
                Spacer(Modifier.height(CdsSpace.xs))
                Text(sub, fontSize = CdsType.caption, color = InkGray)
            }
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(
                row.score.ifBlank { "—" },
                fontSize = CdsType.titleLg,
                fontWeight = FontWeight.Bold,
                color = zfScoreColor(row.score),
            )
            val detail = listOfNotNull(
                row.credit.takeIf { it.isNotBlank() }?.let { "$it 学分" },
                row.gpa.takeIf { it.isNotBlank() }?.let { "绩点 $it" },
            ).joinToString(" · ")
            if (detail.isNotBlank()) {
                Text(detail, fontSize = CdsType.caption, color = InkGray)
            }
        }
    }
}

@Composable
private fun ZfExamRow(row: ZfClient.ZfExam) {
    Column(Modifier.fillMaxWidth().padding(vertical = CdsSpace.md)) {
        Text(
            row.course.ifBlank { "—" },
            fontSize = CdsType.body,
            fontWeight = FontWeight.Medium,
            color = InkDark,
        )
        if (row.examName.isNotBlank()) {
            Text(row.examName, fontSize = CdsType.caption, color = InkMid)
        }
        Spacer(Modifier.height(CdsSpace.xs))
        Text(
            "时间：${row.time.ifBlank { "待定" }}",
            fontSize = CdsType.caption,
            color = InkMid,
        )
        Text(
            "地点：${row.place.ifBlank { "待定" }}" +
                if (row.seat.isNotBlank()) " · 座位：${row.seat}" else "",
            fontSize = CdsType.caption,
            color = InkMid,
        )
        if (row.teacher.isNotBlank()) {
            Text("教师：${row.teacher}", fontSize = CdsType.caption, color = InkGray)
        }
    }
}

@Composable
private fun DividerLine() {
    Box(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = CdsSpace.xs)
            .height(1.dp)
            .background(Hairline),
    )
}

private fun zfScoreColor(score: String): Color {
    val n = score.toFloatOrNull() ?: return InkDark
    return when {
        n < 60f -> CdsRole.danger
        n >= 90f -> BrandGreen
        else -> InkDark
    }
}

/**
 * 只统计数值型成绩（“优秀/良好”等不计），学分作权重。
 */
private fun weightedAverage(items: List<ZfClient.ZfGrade>): Float? {
    var sum = 0.0
    var credits = 0.0
    for (item in items) {
        val score = item.score.toFloatOrNull() ?: continue
        val credit = item.credit.toFloatOrNull() ?: continue
        if (credit <= 0f) continue
        sum += score * credit
        credits += credit
    }
    return if (credits > 0.0) (sum / credits).toFloat() else null
}

private data class ZfTotals(
    val credits: Float,
    /** 已选课程学分（含挂科、补考/重修未通过）；按课程去重 */
    val selectedCredits: Float,
    /** 补考未及格（含重修过/重修没过/理应重修）课程 + 正常考试缺考课程学分，每门只算一次 */
    val retakeCredits: Float,
    val gpa: Float?,
    val passedCourses: Int,
    val courseCount: Int,
)

/** 哈商大成绩绩点最高为 4.0。 */
private const val HRBCU_GPA_MAX = 4.0
private val RETAKE_BLUE = Color(0xFF1D4ED8)
private val RETAKE_YELLOW = Color(0xFFD18A00)

@Composable
private fun ZfTotalsStrip(
    summary: ZfTotals?,
    loading: Boolean,
    error: String?,
) {
    val creditValue = when {
        summary != null -> formatCredits(summary.credits)
        loading -> "…"
        else -> "—"
    }
    val gpaValue = when {
        summary?.gpa != null -> "%.2f".format(summary.gpa)
        summary != null -> "—"
        loading -> "…"
        else -> "—"
    }
    val creditCaption = when {
        summary != null -> "已通过 ${summary.passedCourses} 门"
        error != null -> "累计读取失败"
        else -> "全部学年"
    }
    val retakeValue = when {
        summary != null -> formatCredits(summary.retakeCredits)
        loading -> "…"
        else -> "—"
    }
    val retakeColor = when {
        summary == null -> BrandGreen
        summary.retakeCredits <= 10f -> RETAKE_BLUE
        summary.retakeCredits < 20f -> RETAKE_YELLOW
        else -> CdsRole.danger
    }
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(CdsRadius.xl))
            .background(BrandGreenSoft)
            .padding(vertical = CdsSpace.md),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ZfTotalsMetric(
                label = "已修 / 已选学分",
                value = creditValue,
                caption = creditCaption,
                denominator = summary?.let { formatCredits(it.selectedCredits) },
                modifier = Modifier.weight(1f),
            )
            Box(Modifier.size(1.dp, 44.dp).background(CdsBorder.hairline))
            ZfTotalsMetric(
                label = "平均绩点",
                value = gpaValue,
                caption = "全部学年 · 加权",
                denominator = "%.1f".format(HRBCU_GPA_MAX),
                modifier = Modifier.weight(1f),
            )
        }
        Spacer(Modifier.height(CdsSpace.sm))
        Box(
            Modifier
                .padding(horizontal = 18.dp)
                .fillMaxWidth()
                .height(1.dp)
                .background(CdsBorder.hairline),
        )
        Spacer(Modifier.height(CdsSpace.sm))
        Row(Modifier.fillMaxWidth()) {
            ZfTotalsMetric(
                label = "理应重修学分",
                value = retakeValue,
                caption = "补考未及格 / 正常缺考",
                denominator = "20",
                valueColor = retakeColor,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun ZfTotalsMetric(
    label: String,
    value: String,
    caption: String,
    denominator: String? = null,
    valueColor: Color = BrandGreen,
    modifier: Modifier = Modifier,
) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, fontSize = CdsType.caption, color = InkMid)
        Spacer(Modifier.height(CdsSpace.hairline))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(value, fontSize = CdsType.numLg, fontWeight = FontWeight.Bold, color = valueColor)
            if (denominator != null) {
                Text(
                    "/$denominator",
                    modifier = Modifier.padding(start = 1.dp, bottom = 2.dp),
                    fontSize = CdsType.bodySm,
                    fontWeight = FontWeight.SemiBold,
                    color = valueColor,
                )
            }
        }
        Spacer(Modifier.height(CdsSpace.hairline))
        Text(caption, fontSize = CdsType.caption, color = InkGray)
    }
}

@Composable
private fun ZfHistorySection(
    records: List<Pair<ZfClient.ZfGrade, String>>,
    loading: Boolean,
    loaded: Boolean,
    error: String?,
    expanded: Boolean,
    onToggle: () -> Unit,
    onRetry: () -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable(onClick = onToggle)
                .padding(vertical = CdsSpace.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "历史补考 / 重修",
                fontSize = CdsType.body,
                fontWeight = FontWeight.SemiBold,
                color = BrandGreen,
            )
            Spacer(Modifier.weight(1f))
            if (expanded && records.isNotEmpty()) {
                Text("${records.size} 条", fontSize = CdsType.caption, color = InkGray)
            }
            Spacer(Modifier.width(CdsSpace.xs))
            Icon(
                CdsIcons.ExpandMore,
                contentDescription = if (expanded) "收起" else "展开",
                tint = BrandGreen,
                modifier = Modifier.size(20.dp).rotate(if (expanded) 180f else 0f),
            )
        }

        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically(),
            exit = shrinkVertically(),
        ) {
            Column(Modifier.fillMaxWidth()) {
                if (loading && records.isEmpty()) {
                    Box(
                        Modifier.fillMaxWidth().padding(vertical = 20.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp,
                            color = InkMid,
                        )
                    }
                }

                if (error != null) {
                    Spacer(Modifier.height(CdsSpace.sm))
                    Text(
                        "历史成绩读取失败：$error",
                        fontSize = CdsType.bodySm,
                        lineHeight = 19.sp,
                        color = CdsRole.danger,
                    )
                    TextButton(onClick = onRetry, enabled = !loading) {
                        Text("重新读取", fontSize = CdsType.bodySm, color = BrandGreen)
                    }
                }

                if (records.isEmpty() && !loading && loaded && error == null) {
                    Text(
                        "暂无历史补考 / 重修记录",
                        fontSize = CdsType.bodySm,
                        color = InkGray,
                        modifier = Modifier.padding(top = CdsSpace.md, bottom = CdsSpace.sm),
                    )
                }

                if (records.isNotEmpty()) {
                    Spacer(Modifier.height(CdsSpace.sm))
                    Text(
                        "按考试性质中的补考 / 重修记录列出",
                        fontSize = CdsType.caption,
                        color = InkGray,
                    )
                    Spacer(Modifier.height(CdsSpace.xs))
                    records.forEachIndexed { i, (row, kind) ->
                        ZfHistoryRow(row, kind)
                        if (i != records.lastIndex) DividerLine()
                    }
                }
            }
        }
    }
}

@Composable
private fun ZfHistoryRow(row: ZfClient.ZfGrade, kind: String) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = CdsSpace.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                row.course.ifBlank { "—" },
                fontSize = CdsType.body,
                fontWeight = FontWeight.Medium,
                color = InkDark,
            )
            Spacer(Modifier.height(CdsSpace.xs))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .clip(RoundedCornerShape(50))
                        .background(CdsRole.danger.copy(alpha = 0.10f))
                        .padding(horizontal = CdsSpace.xs, vertical = 1.dp),
                ) {
                    Text(kind, fontSize = CdsType.caption, color = CdsRole.danger, fontWeight = FontWeight.SemiBold)
                }
                Spacer(Modifier.width(CdsSpace.xs))
                Text(
                    listOf(row.academicYear, row.termName).filter { it.isNotBlank() }.joinToString(" · "),
                    fontSize = CdsType.caption,
                    color = InkGray,
                )
            }
            val sub = listOfNotNull(
                row.teacher.takeIf { it.isNotBlank() },
                row.courseType.takeIf { it.isNotBlank() },
            ).joinToString(" · ")
            if (sub.isNotBlank()) {
                Spacer(Modifier.height(CdsSpace.xs))
                Text(sub, fontSize = CdsType.caption, color = InkGray)
            }
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(
                row.score.ifBlank { "—" },
                fontSize = CdsType.titleLg,
                fontWeight = FontWeight.Bold,
                color = zfScoreColor(row.score),
            )
            val detail = listOfNotNull(
                row.credit.takeIf { it.isNotBlank() }?.let { "$it 学分" },
                row.gpa.takeIf { it.isNotBlank() }?.let { "绩点 $it" },
            ).joinToString(" · ")
            if (detail.isNotBlank()) {
                Text(detail, fontSize = CdsType.caption, color = InkGray)
            }
        }
    }
}

private fun summarizeZfGrades(items: List<ZfClient.ZfGrade>): ZfTotals {
    val groups = LinkedHashMap<String, MutableList<ZfClient.ZfGrade>>()
    for (g in items) {
        // 本学期已选、但成绩还没出的记录没有分数/绩点，不算进“已修/已选”和重修学分；
        // 否则会把还没出分的课程误当成“未通过”，拉大两个学分之间的差额。
        if (!zfHasGrade(g)) continue
        // 同一门课的正常考试、补考、重修记录，正方返回的 kch_id 可能不同。
        // 只按 courseId 分组会把“已通过课程的失败旧记录”也当成一门未通过课程，
        // 导致“已选学分”比“已修学分”多出好几个学分。先按稳定的课程名称合并。
        val key = zfCourseKey(g)
        if (key.isBlank()) continue
        groups.getOrPut(key) { mutableListOf() }.add(g)
    }

    var credits = 0.0
    var selectedCredits = 0.0
    var gpaWeighted = 0.0
    var gpaCredits = 0.0
    var passed = 0
    var retakeCredits = 0.0
    for (group in groups.values) {
        val best = group.maxWithOrNull(
            compareBy<ZfClient.ZfGrade> { zfScoreRank(it) }
                .thenBy { it.gpa.toFloatOrNull() ?: 0f }
        ) ?: continue
        val cr = best.credit.toFloatOrNull() ?: 0f
        if (cr > 0f) selectedCredits += cr
        val failedMakeup = group.any {
            zfAttemptLabel(it) == "补考" && !zfPassed(it)
        }
        val normalAbsent = group.any {
            zfAttemptLabel(it) == null &&
                (it.score.contains("缺考") || it.score.contains("旷考"))
        }
        if (cr > 0f && (failedMakeup || normalAbsent)) {
            retakeCredits += cr
        }
        if (zfPassed(best)) {
            passed++
            if (cr > 0f) credits += cr
        }
        // 平均绩点同样按课程名去重：每门课只取绩点最高的一次（补考/重修不重复叠加）。
        val gpaBest = group.maxWithOrNull(
            compareBy<ZfClient.ZfGrade> { it.gpa.toFloatOrNull() ?: -1f }
                .thenBy { zfScoreRank(it) }
        )
        val jd = gpaBest?.gpa?.toFloatOrNull()
        val gpaCr = gpaBest?.credit?.toFloatOrNull() ?: 0f
        if (jd != null && gpaCr > 0f) {
            gpaWeighted += jd * gpaCr
            gpaCredits += gpaCr
        }
    }
    return ZfTotals(
        credits = credits.toFloat(),
        selectedCredits = selectedCredits.toFloat(),
        retakeCredits = retakeCredits.toFloat(),
        gpa = if (gpaCredits > 0.0) (gpaWeighted / gpaCredits).toFloat() else null,
        passedCourses = passed,
        courseCount = groups.size,
    )
}

private fun normalizeZfCourseName(raw: String): String =
    raw.uppercase()
        .replace(Regex("[\\s\\u00A0\\u3000()（）\\[\\]【】\\-—_·.]"), "")
        .replace("正常考试", "")
        .replace("初修", "")
        .replace("补考班", "")
        .replace("重修班", "")
        .replace("补考", "")
        .replace("重考", "")
        .replace("重修", "")

private fun zfCourseKey(g: ZfClient.ZfGrade): String {
    val name = normalizeZfCourseName(g.course)
    if (name.isNotBlank()) return "name:$name"
    val fallback = g.courseId.ifBlank { g.className }
    return if (fallback.isNotBlank()) "id:$fallback" else ""
}

/** 一个学年/学期里“所选课程学分之和”：按课程名称合并，同一门课只算一次。 */
private fun selectedCreditsOf(items: List<ZfClient.ZfGrade>): Double {
    val bestByCourse = LinkedHashMap<String, ZfClient.ZfGrade>()
    for (g in items) {
        if (!zfHasGrade(g)) continue
        val key = zfCourseKey(g)
        if (key.isBlank()) continue
        val old = bestByCourse[key]
        if (old == null || zfScoreRank(g) > zfScoreRank(old)) {
            bestByCourse[key] = g
        }
    }
    return bestByCourse.values.sumOf { it.credit.toFloatOrNull()?.toDouble() ?: 0.0 }
}

private fun zfHasGrade(g: ZfClient.ZfGrade): Boolean {
    if (g.score.trim().isNotBlank()) return true
    return (g.gpa.toFloatOrNull() ?: 0f) > 0f
}

private fun zfPassed(g: ZfClient.ZfGrade): Boolean {
    val s = g.score.trim()
    if (s.isNotEmpty()) {
        s.toFloatOrNull()?.let { return it >= 60f }
        if (listOf("不合格", "不及格", "未通过", "不通过", "缺考", "缓考", "作弊", "违纪").any { s.contains(it) }) {
            return false
        }
        if (listOf("优秀", "良好", "中等", "合格", "及格", "通过", "优", "良", "中").any { s.contains(it) }) {
            return true
        }
        return false
    }
    val jd = g.gpa.toFloatOrNull()
    return jd != null && jd > 0f
}

private fun zfScoreRank(g: ZfClient.ZfGrade): Float {
    val s = g.score.trim()
    s.toFloatOrNull()?.let { return it }
    if (listOf("不合格", "不及格", "未通过", "不通过", "缺考", "缓考", "作弊", "违纪").any { s.contains(it) }) {
        return 0f
    }
    return when {
        s.contains("优秀") || s == "优" -> 95f
        s.contains("良好") || s == "良" -> 85f
        s.contains("中等") || s == "中" -> 75f
        s.contains("合格") || s.contains("及格") || s.contains("通过") -> 65f
        else -> g.gpa.toFloatOrNull() ?: 0f
    }
}

private fun zfAttemptLabel(g: ZfClient.ZfGrade): String? {
    val text = listOf(g.course, g.examType, g.courseMark, g.courseType, g.className)
        .joinToString(" ")
    return when {
        text.contains("重修") || text.contains("重考") -> "重修"
        text.contains("补考") -> "补考"
        else -> null
    }
}

private fun formatCredits(value: Float): String =
    if (kotlin.math.abs(value - value.toInt()) < 0.05f) "%.0f".format(value) else "%.1f".format(value)
