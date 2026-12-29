package com.hyunnyApps.nonogram.data

import android.content.res.AssetManager
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.DeserializationStrategy
import com.hyunnyApps.nonogram.core.RowCodec
import com.hyunnyApps.nonogram.core.format.DifficultyOut
import com.hyunnyApps.nonogram.core.format.Localized
import com.hyunnyApps.nonogram.core.format.Picture
import com.hyunnyApps.nonogram.core.random.RandomPuzzle
import com.hyunnyApps.nonogram.core.format.ContentJson
import com.hyunnyApps.nonogram.core.format.DailyOut
import com.hyunnyApps.nonogram.core.format.FORMAT_VERSION
import com.hyunnyApps.nonogram.core.format.IndexOut
import com.hyunnyApps.nonogram.core.format.PackOut
import com.hyunnyApps.nonogram.core.format.PuzzleOut
import java.util.concurrent.Executors

/** 퍼즐이 어디서 왔는지. 팩이면 packId, 데일리면 [DAILY] */
const val DAILY = "daily"

/**
 * 데일리 진행 저장 키. 퍼즐 id가 아니라 날짜(dayIndex)로 저장한다
 * → 일정이 한 바퀴 돌아 같은 퍼즐이 다시 나와도 새 판으로 시작한다.
 */
fun dailyProgressId(day: Long) = "daily-$day"

/** 무한 모드(무작위 퍼즐) 출처. 퍼즐 id 는 [randomPuzzleId] */
const val RANDOM = "random"

/** 무한 모드 퍼즐 id: 크기와 seed 로 퍼즐이 정해진다 */
fun randomPuzzleId(size: Int, seed: Long) = "r$size-$seed"

/** [randomPuzzleId] 를 (크기, seed) 로. 형식이 아니면 null */
fun parseRandomPuzzleId(id: String): Pair<Int, Long>? {
    val m = Regex("""r(\d+)-(\d+)""").matchEntire(id) ?: return null
    return m.groupValues[1].toInt() to m.groupValues[2].toLong()
}

/** [dailyProgressId] 로 만든 키면 dayIndex, 아니면 null */
fun dailyDayOf(progressId: String): Long? = progressId.removePrefix("daily-").takeIf { it != progressId }?.toLongOrNull()

data class PuzzleRef(
    val puzzle: PuzzleOut,
    val source: String,
    /** 팩 안 순서(0부터) 또는 데일리 dayIndex */
    val position: Int,
    /** 같은 팩의 다음 퍼즐 id (마지막이거나 데일리면 null) */
    val nextId: String?,
)

/** 열 퍼즐 하나 (완성 화면의 "다음 퍼즐", 튜토리얼 뒤 첫 퍼즐) */
data class PuzzleLink(val source: String, val puzzleId: String)

/** 테마 표시·추천 순서 (첫 화면에서 친숙한 것부터) */
private val THEME_ORDER = listOf("nature", "food", "faces", "objects", "activities", "travel", "people", "symbols")

/** [THEME_ORDER] 안의 순번. 목록에 없는 테마는 맨 뒤 */
fun themeRank(theme: String): Int = THEME_ORDER.indexOf(theme).let { i -> if (i < 0) Int.MAX_VALUE else i }

/**
 * 앱에 번들된 퍼즐 콘텐츠(assets = content/packs) 읽기. 한 번 읽은 파일은 메모리에 둔다.
 */
/** 무한 모드 그림 색 (클리어 그림도 같은 잉크색) */
private const val RANDOM_INK = "#26304F"

class ContentRepository(private val assets: AssetManager) {
    private val mutex = Mutex()
    private var index: IndexOut? = null
    @Volatile
    private var daily: DailyOut? = null

    /** 홈에 필요한 콘텐츠(목록·오늘의 퍼즐)를 다 읽었는지 (시작 화면을 언제 걷을지) */
    val homeReady: Boolean get() = daily != null
    private val packs = HashMap<String, PackOut>()
    private val randoms = HashMap<String, PuzzleOut>()

    /**
     * 콘텐츠 전용 스레드. 첫 화면이 이 파싱을 기다리므로 우선순위를 높인다
     * (일반 백그라운드 스레드는 기기가 바쁠 때 CPU 를 덜 받아 첫 화면이 늦게 뜬다).
     */
    private val loader = Executors.newSingleThreadExecutor { r ->
        Thread(r, "content-loader").apply {
            priority = Thread.MAX_PRIORITY
            isDaemon = true
        }
    }.asCoroutineDispatcher()

    /**
     * 파일 읽기와 JSON 파싱을 모두 메인 스레드 밖에서 한다.
     * (daily.json 은 500KB 가 넘어 느린 기기에서 메인 스레드로 파싱하면 화면이 멈추고 ANR 이 난다)
     */
    private suspend fun <T> read(name: String, serializer: DeserializationStrategy<T>): T = withContext(loader) {
        val text = assets.open(name).bufferedReader(Charsets.UTF_8).use { it.readText() }
        ContentJson.decodeFromString(serializer, text)
    }

    suspend fun index(): IndexOut = mutex.withLock {
        index ?: read("index.json", IndexOut.serializer()).also {
            check(it.format <= FORMAT_VERSION) { "unsupported content format ${it.format}" }
            index = it
        }
    }

    suspend fun pack(id: String): PackOut {
        val file = index().packs.firstOrNull { it.id == id }?.file ?: error("unknown pack $id")
        return mutex.withLock {
            packs[id] ?: read(file, PackOut.serializer()).also { packs[id] = it }
        }
    }

    /** 무한 모드 퍼즐을 만든다 (같은 id 면 같은 퍼즐). 다음 퍼즐은 seed + 1 */
    private suspend fun randomPuzzle(id: String): PuzzleRef {
        val (size, seed) = requireNotNull(parseRandomPuzzleId(id)) { "bad random puzzle id $id" }
        val puzzle = mutex.withLock { randoms[id] } ?: withContext(loader) {
            val g = RandomPuzzle.generate(size, size, seed)
            val rows = RowCodec.encodeRows(g.grid)
            val palette = listOf(RANDOM_INK)
            PuzzleOut(
                id = id,
                title = Localized("무한 모드 #$seed", "Endless #$seed", "エンドレス #$seed", "無限模式 #$seed"),
                kind = "mono",
                w = size, h = size,
                palette = palette,
                rows = rows,
                reveal = Picture(palette, rows),
                difficulty = DifficultyOut(g.difficulty.level, g.difficulty.score, g.difficulty.technique.name.lowercase()),
                source = RANDOM,
                sourceKey = id,
            )
        }.also { p -> mutex.withLock { randoms[id] = p } }
        return PuzzleRef(puzzle, RANDOM, seed.toInt(), randomPuzzleId(size, seed + 1))
    }

    suspend fun daily(): DailyOut {
        val file = index().daily.file
        return mutex.withLock {
            daily ?: read(file, DailyOut.serializer()).also { daily = it }
        }
    }

    /**
     * 완성한 뒤 이어서 풀 퍼즐. 이미 푼 퍼즐은 건너뛴다.
     *  - 무한 모드: 다음 번호
     *  - 팩: 같은 팩의 뒤쪽 → 앞쪽 순으로 안 푼 퍼즐, 팩을 다 풀었으면 다른 팩
     *  - 데일리: 팩에서 고른다 (오늘의 퍼즐만 풀고 끝나지 않게)
     */
    suspend fun nextPuzzle(ref: PuzzleRef, statuses: Map<String, PuzzleStatus>): PuzzleLink? {
        if (ref.source == RANDOM) return ref.nextId?.let { PuzzleLink(RANDOM, it) }
        if (ref.source != DAILY) {
            val puzzles = pack(ref.source).puzzles
            (puzzles.drop(ref.position + 1) + puzzles.take(ref.position))
                .firstOrNull { statuses[it.id]?.everSolved != true }
                ?.let { return PuzzleLink(ref.source, it.id) }
        }
        return firstUnsolved(ref.puzzle.kind, statuses, except = ref.source)
    }

    /** 풀던 팩(없으면 표시 순서대로)에서 안 푼 첫 퍼즐. 팩 안은 쉬운 것부터라 처음이면 가장 쉬운 퍼즐이 나온다 */
    suspend fun firstUnsolved(kind: String, statuses: Map<String, PuzzleStatus>, except: String? = null): PuzzleLink? {
        val solvedByPack = statuses.values.filter { it.everSolved }.groupingBy { it.source }.eachCount()
        return index().packs
            .filter { it.kind == kind && it.id != except && (solvedByPack[it.id] ?: 0) < it.count }
            .sortedWith(compareBy({ it.id !in solvedByPack }, { themeRank(it.theme) }, { it.volume }))
            .firstNotNullOfOrNull { p ->
                pack(p.id).puzzles.firstOrNull { statuses[it.id]?.everSolved != true }?.let { PuzzleLink(p.id, it.id) }
            }
    }

    suspend fun puzzle(source: String, puzzleId: String): PuzzleRef {
        if (source == RANDOM) return randomPuzzle(puzzleId)
        if (source == DAILY) {
            val d = daily()
            val pos = d.puzzles.indexOfFirst { it.id == puzzleId }
            require(pos >= 0) { "unknown daily puzzle $puzzleId" }
            return PuzzleRef(d.puzzles[pos], DAILY, pos, null)
        }
        val p = pack(source)
        val pos = p.puzzles.indexOfFirst { it.id == puzzleId }
        require(pos >= 0) { "unknown puzzle $puzzleId in $source" }
        return PuzzleRef(p.puzzles[pos], source, pos, p.puzzles.getOrNull(pos + 1)?.id)
    }
}
