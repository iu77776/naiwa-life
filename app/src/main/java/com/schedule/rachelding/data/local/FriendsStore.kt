package com.schedule.rachelding.data.local

import android.content.Context
import com.schedule.rachelding.data.model.CachedSchedule
import com.schedule.rachelding.data.model.CourseBlock
import com.schedule.rachelding.data.model.PeriodTime
import com.schedule.rachelding.data.model.StudentInfo
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

/**
 * 好友。
 *
 * ★ 为什么密码也要存
 *
 *   没有服务器，好友的课表只能靠「用对方的教务账号登录一次」抓回来。
 *   密码用 [Crypto]（AndroidKeyStore AES-GCM）加密后落盘，与「我的」账号同一套。
 *
 * 没有后端，两台手机交换课表使用 FriendShare 的分享文本；
 * 不再使用「好友码」这种无法关联课表的本地标识。
 */
@Serializable
data class Friend(
    val id: String,
    val nickname: String = "",
    val baseUrl: String = "",
    val account: String = "",
    /** Crypto.encrypt 之后的密文；空表示没记密码 */
    val passwordEnc: String = "",
    val cachedAt: Long = 0L,
    val xnm: Int = 0,
    val term: Int = 1,
    val student: StudentInfo = StudentInfo(),
    val courses: List<CourseBlock> = emptyList(),
    /** 她/他那所学校的作息；空表示还没抓到，渲染时回落到我自己的 */
    val periodTimes: List<PeriodTime> = emptyList(),
) {
    /** 抓过的课表能不能直接用 */
    fun hasSchedule(): Boolean = courses.isNotEmpty()

    fun toSchedule(): CachedSchedule = CachedSchedule(
        xnm = xnm,
        term = term,
        fetchedAt = cachedAt,
        student = student,
        courses = courses,
    )
}

/** 好友列表的本地存储（files/friends.json）。 */
class FriendsStore(context: Context) {

    private val app = context.applicationContext
    private val file = File(app.filesDir, "friends.json")
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    @Synchronized
    fun list(): List<Friend> = runCatching {
        if (!file.exists()) emptyList()
        else json.decodeFromString<List<Friend>>(file.readText())
    }.getOrDefault(emptyList())

    @Synchronized
    fun save(list: List<Friend>) {
        runCatching { file.writeText(json.encodeToString(list)) }
    }

    @Synchronized
    fun upsert(friend: Friend) {
        val cur = list().toMutableList()
        val idx = cur.indexOfFirst { it.id == friend.id }
        if (idx >= 0) cur[idx] = friend else cur += friend
        save(cur)
    }

    @Synchronized
    fun remove(id: String) {
        save(list().filterNot { it.id == id })
    }

    @Synchronized
    fun rename(id: String, nickname: String) {
        save(list().map { if (it.id == id) it.copy(nickname = nickname) else it })
    }

}
