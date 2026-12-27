package com.schedule.rachelding.data

import com.schedule.rachelding.data.local.ZfSessionStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException

/**
 * 哈商大正方成绩/考场的薄封装。
 *
 * 课表由 ScheduleRepository 负责；学习页的成绩和考试只需要同一个 WebVPN
 * 会话，所以单独放一个仓库，避免把 URP 的验证码/心跳逻辑牵进来。
 */
class ZfRepository(
    private val store: ZfSessionStore,
) {

    private data class AllScoresCache(
        val anchorYear: Int,
        val yearsBack: Int,
        val fetchedAt: Long,
        val items: List<ZfClient.ZfGrade>,
    )

    @Volatile
    private var allScoresCache: AllScoresCache? = null
    private val cacheLock = Any()

    fun hasSession(): Boolean = store.load() != null

    fun session(): com.schedule.rachelding.data.local.ZfSession? = store.load()

    fun saveSession(
        baseUrl: String,
        cookie: String,
        csrf: String = "",
        userAgent: String = "",
    ) {
        clearAllScoresCache()
        store.save(
            com.schedule.rachelding.data.local.ZfSession(
                baseUrl = baseUrl,
                cookie = cookie,
                csrf = csrf,
                userAgent = userAgent,
            )
        )
    }

    fun clearSession() {
        clearAllScoresCache()
        store.clear()
    }

    private fun clearAllScoresCache() {
        synchronized(cacheLock) { allScoresCache = null }
    }

    suspend fun fetchScores(year: Int, term: Int): Result<List<ZfClient.ZfGrade>> =
        withContext(Dispatchers.IO) {
            val session = store.load()
                ?: return@withContext Result.failure(IOException("还没有 WebVPN 教务会话，请先登录"))
            runCatching { ZfClient(session).fetchScores(year, term) }
        }

    /**
     * 拉取最近若干学年的全部成绩。
     *
     * 成绩页的“总学分/绩点”和“历史补考/重修”需要跨学年，按整学年口径
     * （xqm 置空）一次拿回两个学期。只用于成绩页，考试页不会调用。
     */
    suspend fun fetchAllScores(
        anchorYear: Int,
        yearsBack: Int = 6,
        force: Boolean = false,
    ): Result<List<ZfClient.ZfGrade>> = withContext(Dispatchers.IO) {
        val cached = synchronized(cacheLock) {
            allScoresCache?.takeIf {
                !force &&
                    it.anchorYear == anchorYear &&
                    it.yearsBack == yearsBack &&
                    System.currentTimeMillis() - it.fetchedAt < ALL_SCORES_CACHE_TTL_MS
            }
        }
        if (cached != null) return@withContext Result.success(cached.items)
        val session = store.load()
            ?: return@withContext Result.failure(IOException("还没有 WebVPN 教务会话，请先登录"))
        val result = runCatching {
            val client = ZfClient(session)
            buildList {
                val start = (anchorYear - yearsBack).coerceAtLeast(2000)
                for (year in start..anchorYear) {
                    addAll(client.fetchScores(year, 0))
                }
            }
        }
        result.onSuccess { items ->
            synchronized(cacheLock) {
                allScoresCache = AllScoresCache(
                    anchorYear = anchorYear,
                    yearsBack = yearsBack,
                    fetchedAt = System.currentTimeMillis(),
                    items = items,
                )
            }
        }
        result
    }

    suspend fun fetchExams(year: Int, term: Int): Result<List<ZfClient.ZfExam>> =
        withContext(Dispatchers.IO) {
            val session = store.load()
                ?: return@withContext Result.failure(IOException("还没有 WebVPN 教务会话，请先登录"))
            runCatching { ZfClient(session).fetchExams(year, term) }
        }
}

private const val ALL_SCORES_CACHE_TTL_MS = 30 * 60 * 1000L
