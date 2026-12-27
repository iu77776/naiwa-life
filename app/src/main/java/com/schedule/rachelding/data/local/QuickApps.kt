package com.schedule.rachelding.data.local

import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

/**
 * 首页「常用应用」。
 *
 * ── 为什么值得做 ──────────────────────────────────────────────
 * 五个 tab 里真正每天点的就那么两三个，其余的要点进去再点一次。
 * 常用应用把「跨 tab 的两跳」压成一次点击：成绩、考试、U净
 * 都能从首屏直达，而且是用户自己排的。
 *
 * ── 只存 id ─────────────────────────────────────────────────
 * 和底栏配置同一套思路：id 稳定，动作由 MainScaffold 解释。
 * 存的是 id 列表，不存页面对象，升级加新入口不会破坏旧配置。
 *
 * 默认全部固定入口；用户仍可在编辑态增减、拖动排序或隐藏。
 */
@Serializable
data class QuickAppsConfig(
    val ids: List<String> = DEFAULT_IDS,
    /** 用于一次性迁移旧配置；老文件没有这个字段时按 1 处理。 */
    val version: Int = 1,
) {
    companion object {
        const val CURRENT_VERSION = 3

        val DEFAULT_IDS = listOf(
            QuickAppId.TIMETABLE,
            QuickAppId.GRADES,
            QuickAppId.EXAMS,
            QuickAppId.INSIGHTS,
            QuickAppId.HOMEWORK,
            QuickAppId.UJING,
            QuickAppId.POWER,
            QuickAppId.SEAT,
            QuickAppId.FRIENDS,
            QuickAppId.EXPRESS,
        )

        /** 清洗：丢掉未知 id、去重；空则回落到默认 */
        fun sanitize(ids: List<String>): List<String> {
            val seen = LinkedHashSet<String>()
            for (id in ids) {
                // 固定入口 + 好友快捷入口（friend:<id>）都算合法
                if (id in QuickAppId.ALL || QuickAppId.isFriendEntry(id)) seen += id
            }
            return if (seen.isEmpty()) DEFAULT_IDS else seen.toList()
        }
    }
}

/** 常用应用的稳定标识。加新入口时同步补 [label] 与 MainScaffold 的动作分支。 */
object QuickAppId {
    /**
     * 好友快捷入口：`friend:<好友 id>`。
     *
     * 好友是动态数据，不能写进 [ALL] 当固定候选，
     * 所以只约定前缀，昵称与头像由好友列表提供。
     */
    const val FRIEND_PREFIX = "friend:"

    fun friendEntry(friendId: String): String = FRIEND_PREFIX + friendId

    fun isFriendEntry(id: String): Boolean = id.startsWith(FRIEND_PREFIX)

    const val TIMETABLE = "timetable"   // 课程表
    const val GRADES = "grades"         // 成绩
    const val EXAMS = "exams"           // 考试
    const val INSIGHTS = "insights"     // 课程表洞察
    const val HOMEWORK = "homework"      // 学习通作业
    const val UJING = "ujing"           // U净
    const val CET = "cet"               // 六级
    const val KAOYAN = "kaoyan"         // 考研
    const val BACK_HOME = "back_home"   // 回家
    const val FRIENDS = "friends"       // 好友课表 / 共同空闲
    const val POWER = "power"           // 电费（照明 + 空调余额）
    const val SEAT = "seat"             // WebVPN（默认浏览器打开学校入口）
    // 快递：4 个取件入口（拼多多/淘宝身份码与待取）并成这一个，内含多平台身份码与包裹聚合
    const val EXPRESS = "express"

    val ALL = listOf(
        TIMETABLE, GRADES, EXAMS, INSIGHTS, HOMEWORK, UJING, POWER, SEAT, BACK_HOME, FRIENDS,
        EXPRESS,
    )

    fun label(id: String): String {
        if (isFriendEntry(id)) return "好友"
        return when (id) {
            TIMETABLE -> "课程表"
            GRADES -> "成绩"
            EXAMS -> "考试"
            INSIGHTS -> "课程表洞察"
            HOMEWORK -> "作业"
            UJING -> "U净"
            BACK_HOME -> "回家"
            FRIENDS -> "好友课表"
            POWER -> "电费"
            SEAT -> "WebVPN"
            EXPRESS -> "快递"
            else -> id
        }
    }
}

/** 常用应用的本地存储（files/quick_apps.json） */
class QuickAppsStore(context: Context) {

    private val file = File(context.applicationContext.filesDir, "quick_apps.json")
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    @Synchronized
    fun load(): QuickAppsConfig {
        if (!file.exists()) {
            return QuickAppsConfig(QuickAppsConfig.DEFAULT_IDS, QuickAppsConfig.CURRENT_VERSION)
        }
        return runCatching {
            val parsed = json.decodeFromString<QuickAppsConfig>(file.readText())
            val base = QuickAppsConfig.sanitize(parsed.ids)
            // 2.0.10：在 2.0.9 之前，常用应用只默认 5 个、上限 8 个。
            // 老用户升级时一次性补齐全套固定入口，之后仍可自由隐藏/排序。
            // 已经写过 version=3 的配置不再强行补回，尊重用户手动隐藏。
            val ids = if (parsed.version < QuickAppsConfig.CURRENT_VERSION) {
                QuickAppsConfig.sanitize(base + QuickAppsConfig.DEFAULT_IDS)
            } else {
                base
            }
            val config = QuickAppsConfig(ids, QuickAppsConfig.CURRENT_VERSION)
            if (config != parsed) save(ids)
            config
        }.getOrElse {
            QuickAppsConfig(QuickAppsConfig.DEFAULT_IDS, QuickAppsConfig.CURRENT_VERSION)
        }
    }

    @Synchronized
    fun save(ids: List<String>) {
        runCatching {
            val fixed = QuickAppsConfig(QuickAppsConfig.sanitize(ids), QuickAppsConfig.CURRENT_VERSION)
            val tmp = File(file.parentFile, "${file.name}.tmp")
            tmp.writeText(json.encodeToString(fixed))
            if (!tmp.renameTo(file)) {
                file.writeText(json.encodeToString(fixed))
                tmp.delete()
            }
        }
    }
}
