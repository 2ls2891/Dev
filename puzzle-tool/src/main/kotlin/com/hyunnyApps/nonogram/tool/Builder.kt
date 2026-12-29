package com.hyunnyApps.nonogram.tool

import com.hyunnyApps.nonogram.core.format.*
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import com.hyunnyApps.nonogram.core.BoardSolver
import com.hyunnyApps.nonogram.core.DifficultyRater
import com.hyunnyApps.nonogram.core.Grid
import com.hyunnyApps.nonogram.core.Outcome
import com.hyunnyApps.nonogram.core.SolveResult
import java.io.File
import java.time.DayOfWeek
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.ceil

class BuildConfig(
    val candidates: File,
    val outDir: File,
    /** true면 기존 결과를 무시하고 처음부터 만든다. 출시 후에는 절대 쓰지 말 것 */
    val fresh: Boolean,
    val epoch: LocalDate = LocalDate.of(2026, 10, 19),
    /** 흑백 퍼즐 중 데일리 전용으로 떼어둘 비율(%) */
    val dailyShare: Int = 30,
    val volumeSize: Int = 40,
    val probeBudget: Int = 4_000,
)

private data class Theme(val id: String, val title: Localized)

private val THEMES = mapOf(
    "Smileys & Emotion" to Theme("faces", Localized("표정", "Faces", "表情", "表情")),
    "People & Body" to Theme("people", Localized("사람", "People", "人物", "人物")),
    "Animals & Nature" to Theme("nature", Localized("동물과 자연", "Animals & Nature", "動物と自然", "動物與自然")),
    "Food & Drink" to Theme("food", Localized("음식", "Food & Drink", "食べ物", "食物")),
    "Travel & Places" to Theme("travel", Localized("여행과 장소", "Travel & Places", "旅行と場所", "旅行與地點")),
    "Activities" to Theme("activities", Localized("활동", "Activities", "アクティビティ", "活動")),
    "Objects" to Theme("objects", Localized("물건", "Objects", "もの", "物品")),
    "Symbols" to Theme("symbols", Localized("기호", "Symbols", "記号", "符號")),
)

private val KIND_TITLE = mapOf("mono" to Localized("", "", "", ""), "color" to Localized("컬러 ", "Color ", "カラー ", "彩色 "))

/** 팩 이름: (컬러) 테마 이름 + 권 번호 */
private fun packTitle(kind: String, theme: Theme, no: Int): Localized {
    val p = KIND_TITLE.getValue(kind)
    val t = theme.title
    return Localized("${p.ko}${t.ko} $no", "${p.en}${t.en} $no", "${p.ja}${t.ja} $no", "${p.zhHant}${t.zhHant} $no")
}

/** 크기 선택 분포 (긴 변 → 가중치). 같은 그림이 여러 크기로 중복 수록되지 않도록 그림마다 한 크기만 고른다 */
private val SIZE_WEIGHTS = mapOf(
    "mono" to linkedMapOf(10 to 10, 15 to 30, 20 to 30, 25 to 20, 30 to 10),
    "color" to linkedMapOf(15 to 35, 20 to 40, 25 to 25),
)

/**
 * 한 줄 단서 묶음 수 상한. 이보다 많으면 폰에서 단서 영역이 화면을 거의 다 차지해 풀기 어렵다.
 * 같은 그림의 더 작은 크기가 기준을 통과하면 그 크기로 수록된다.
 */
const val MAX_CLUE_BLOCKS = 12

/**
 * 전체 이용가(Google Play IARC 3+, App Store 4+)와 여러 나라 사용자를 생각해 수록하지 않는 그림 (safeKey 기준).
 * 술·담배, 무례한 손짓, 종교 상징·시설, 영토 분쟁이 얽힐 수 있는 지도.
 */
val EXCLUDED_KEYS = setOf(
    // 술·담배
    "beer_mug", "bottle_with_popping_cork", "clinking_beer_mugs", "cocktail_glass", "sake", "tumbler_glass", "wine_glass",
    "cigarette",
    // 무례한 손짓
    "middle_finger_flat_default_svg",
    // 종교 상징·시설
    "church", "kaaba", "mosque", "synagogue", "shinto_shrine", "hindu_temple", "place_of_worship",
    "latin_cross", "orthodox_cross", "star_of_david", "star_and_crescent", "om", "wheel_of_dharma", "menorah", "prayer_beads",
    // 영토
    "map_of_japan",
)

/** 요일(월~일)별 데일리 목표 레벨 */
private val WEEKDAY_LEVELS = listOf(1, 2, 2, 3, 3, 4, 5)

private val SOURCES = listOf(
    SourceInfo(
        "fluent-emoji", "Microsoft Fluent Emoji", "MIT",
        "https://github.com/microsoft/fluentui-emoji", "1ffb34c752ecf5d402f04cfb4b392c77f57c54bc",
    ),
    SourceInfo(
        "cldr", "Unicode CLDR (한국어·일본어·중국어 번체 이모지 이름)", "Unicode-3.0",
        "https://github.com/unicode-org/cldr-json", "48.0.0",
    ),
)

private class Accepted(val candidate: Candidate, val grid: Grid, val result: SolveResult) {
    val difficulty = DifficultyRater.rate(grid, result)
}

private sealed interface Selection {
    data class Ok(val accepted: Accepted) : Selection
    data class Rejected(val key: String, val kind: String, val reason: String) : Selection
}

val json = Json { prettyPrint = false; ignoreUnknownKeys = true; encodeDefaults = true; explicitNulls = false }
private val prettyJson = Json { prettyPrint = true; encodeDefaults = true; explicitNulls = false }

/** 플랫폼 독립적인 64비트 FNV-1a. 배정(데일리/크기)이 실행마다 바뀌지 않도록 사용 */
fun stableHash(s: String): Long {
    var h = -0x340d631b7bdddcdbL
    for (b in s.toByteArray(Charsets.UTF_8)) {
        h = h xor (b.toLong() and 0xff)
        h *= 0x100000001b3L
    }
    return h
}

private fun bucket(s: String, mod: Int): Int = Math.floorMod(stableHash(s), mod.toLong()).toInt()

private fun safeKey(key: String): String = key.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_')

private fun hexDistance(a: String, b: String): Double {
    val x = a.removePrefix("#").toInt(16)
    val y = b.removePrefix("#").toInt(16)
    val dr = (x shr 16 and 0xff) - (y shr 16 and 0xff)
    val dg = (x shr 8 and 0xff) - (y shr 8 and 0xff)
    val db = (x and 0xff) - (y and 0xff)
    return Math.sqrt((dr * dr + dg * dg + db * db).toDouble())
}

/** 풀이 전에 걸러내는 품질 기준. null이면 통과, 아니면 탈락 사유 */
private fun prefilter(c: Candidate): String? = if (safeKey(c.key) in EXCLUDED_KEYS) "excluded" else if (Grid.fromRows(c.rows).maxClueBlocks() > MAX_CLUE_BLOCKS) "clues" else when (c.kind) {
    "mono" -> when {
        c.fill < 0.15 || c.fill > 0.75 -> "fill"
        (c.fidelity ?: 0.0) < (if (c.size <= 10) 0.72 else 0.60) -> "fidelity"
        else -> null
    }
    "color" -> when {
        c.size < 15 -> "size"
        c.palette.size < 2 -> "colors"
        c.fill < 0.25 -> "fill"
        c.palette.indices.any { i -> (i + 1 until c.palette.size).any { j -> hexDistance(c.palette[i], c.palette[j]) < 48 } } -> "similar-colors"
        else -> null
    }
    else -> "kind"
}

private fun select(group: List<Candidate>, probeBudget: Int): Selection {
    val first = group.first()
    val weights = SIZE_WEIGHTS.getValue(first.kind)
    val passed = group.filter { it.size in weights && prefilter(it) == null }
    if (passed.isEmpty()) {
        val reason = group.mapNotNull { prefilter(it) }.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key ?: "size"
        return Selection.Rejected(first.key, first.kind, reason)
    }
    // 그림마다 목표 크기를 가중치에 따라 고정 배정하고, 가능한 크기 중 가장 가까운 것부터 시도
    var roll = bucket("${first.key}/${first.kind}/size", weights.values.sum())
    var target = weights.keys.last()
    for ((size, weight) in weights) {
        if (roll < weight) { target = size; break }
        roll -= weight
    }
    for (c in passed.sortedWith(compareBy({ abs(it.size - target) }, { it.size }))) {
        val grid = Grid.fromRows(c.rows)
        val result = BoardSolver(grid).solve(useProbing = true, probeBudget = probeBudget)
        if (result.outcome == Outcome.SOLVED) return Selection.Ok(Accepted(c, grid, result))
    }
    return Selection.Rejected(first.key, first.kind, "not-unique")
}

private fun Accepted.toPuzzle(): PuzzleOut {
    val c = candidate
    val k = safeKey(c.key)
    return PuzzleOut(
        id = "fe-$k-${c.kind[0]}${c.size}",
        title = Localized(c.name_ko ?: c.name, c.name.replaceFirstChar { it.uppercase() }, c.name_ja, c.name_zh_hant),
        kind = c.kind,
        w = c.w, h = c.h,
        palette = c.palette,
        rows = c.rows,
        reveal = c.reveal,
        difficulty = DifficultyOut(
            difficulty.level,
            Math.round(difficulty.score * 10) / 10.0,
            difficulty.technique.name.lowercase(),
        ),
        source = c.source,
        sourceKey = k,
    )
}

class BuildReport(val lines: List<String>) {
    override fun toString() = lines.joinToString("\n")
}

fun build(cfg: BuildConfig): BuildReport {
    require(cfg.epoch.dayOfWeek == DayOfWeek.MONDAY) { "epoch must be a Monday (weekday levels start on Monday)" }
    val started = System.currentTimeMillis()
    val candidates = json.decodeFromString<List<Candidate>>(cfg.candidates.readText())
    cfg.outDir.mkdirs()

    // 1) 기존 결과 로드: 이미 수록된 퍼즐은 그대로 두고, 새 그림만 추가한다 (사용자 진행 데이터 보호)
    val indexFile = File(cfg.outDir, "index.json")
    val existingPacks = mutableListOf<PackOut>()
    var existingDaily: DailyOut? = null
    if (!cfg.fresh && indexFile.exists()) {
        val index = json.decodeFromString<IndexOut>(indexFile.readText())
        index.packs.forEach { existingPacks += json.decodeFromString<PackOut>(File(cfg.outDir, it.file).readText()) }
        existingDaily = json.decodeFromString<DailyOut>(File(cfg.outDir, index.daily.file).readText())
        require(existingDaily.epoch == cfg.epoch.toString()) { "daily epoch cannot change after release" }
    }
    val used = (existingPacks.flatMap { it.puzzles } + (existingDaily?.puzzles ?: emptyList()))
        .map { "${it.sourceKey}/${it.kind}" }.toSet()

    // 2) 그림(key)·종류(kind)별로 묶어 검증/선택 (병렬)
    val groups = candidates.groupBy { "${safeKey(it.key)}/${it.kind}" }.filterKeys { it !in used }.values.toList()
    val selections = groups.parallelStream().map { select(it, cfg.probeBudget) }.toList()
    val accepted = selections.filterIsInstance<Selection.Ok>().map { it.accepted }
    val rejected = selections.filterIsInstance<Selection.Rejected>()

    // 3) 흑백 일부는 데일리 전용 풀로
    val (dailyPool, packPool) = accepted.partition { it.candidate.kind == "mono" && bucket("${it.candidate.key}/daily", 100) < cfg.dailyShare }

    // 4) 테마별 볼륨 구성: 점수순으로 정렬한 뒤 볼륨에 번갈아 배분 → 각 볼륨이 쉬움→어려움으로 고르게 구성됨
    val newPacks = mutableListOf<PackOut>()
    packPool.groupBy { it.candidate.kind to (THEMES[it.candidate.group] ?: error("unknown group ${it.candidate.group}")) }
        .toSortedMap(compareBy({ it.first }, { it.second.id }))
        .forEach { (kt, items) ->
            val (kind, theme) = kt
            val sorted = items.sortedWith(compareBy({ it.difficulty.score }, { it.candidate.key }))
            val volumes = ceil(sorted.size / cfg.volumeSize.toDouble()).toInt().coerceAtLeast(1)
            val firstVolume = (existingPacks.filter { it.kind == kind && it.theme == theme.id }.maxOfOrNull { it.volume } ?: 0) + 1
            for (v in 0 until volumes) {
                val puzzles = sorted.filterIndexed { i, _ -> i % volumes == v }.map { it.toPuzzle() }
                val no = firstVolume + v
                newPacks += PackOut(
                    id = "$kind-${theme.id}-$no",
                    kind = kind,
                    theme = theme.id,
                    volume = no,
                    title = packTitle(kind, theme, no),
                    puzzles = puzzles,
                )
            }
        }

    // 5) 데일리: 기존 일정 뒤에 새 퍼즐을 요일별 목표 난이도에 맞춰 이어 붙인다
    val schedule = extendSchedule(
        existingDaily?.puzzles ?: emptyList(),
        dailyPool.sortedBy { stableHash("${it.candidate.key}/order") }.map { it.toPuzzle() },
    )
    val daily = DailyOut(epoch = cfg.epoch.toString(), weekdayLevels = WEEKDAY_LEVELS, puzzles = schedule)

    // 6) 쓰기
    val allPacks = existingPacks + newPacks
    writeContent(cfg.outDir, allPacks, daily)

    // 7) 리포트
    val r = mutableListOf<String>()
    r += "# 콘텐츠 빌드 리포트"
    r += ""
    r += "- 후보 그룹: ${groups.size} (기존 수록 제외), 채택 ${accepted.size}, 탈락 ${rejected.size}"
    r += "- 소요: ${(System.currentTimeMillis() - started) / 1000}s"
    r += contentSummary(allPacks, daily)
    r += ""
    r += "## 탈락 사유"
    rejected.groupBy { "${it.kind}: ${it.reason}" }.toSortedMap().forEach { (k, v) -> r += "- $k: ${v.size}" }
    r += ""
    r += "## 팩"
    allPacks.forEach { p -> r += "- ${p.id} (${p.title.ko}): ${p.puzzles.size}" }
    return BuildReport(r)
}

/** 팩 파일, daily.json, index.json 을 쓴다 */
/**
 * 기존 일정 뒤에 [pool] 의 퍼즐을 요일별 목표 난이도에 맞춰 이어 붙인다.
 * 일정이 한 바퀴 돌아도 요일별 난이도가 맞도록 길이를 7의 배수로 맞춘다 (남는 퍼즐은 다음 빌드에서 이어 붙는다).
 */
private fun extendSchedule(existing: List<PuzzleOut>, pool: List<PuzzleOut>): List<PuzzleOut> {
    val schedule = existing.toMutableList()
    val left = pool.toMutableList()
    while (left.isNotEmpty()) {
        val want = WEEKDAY_LEVELS[schedule.size % 7]
        val pick = left.minWith(compareBy({ abs(it.difficulty.level - want) }, { if (it.difficulty.level <= want) 0 else 1 }))
        left.remove(pick)
        schedule += pick
    }
    while (schedule.size % 7 != 0 && schedule.size > existing.size) schedule.removeAt(schedule.lastIndex)
    return schedule
}

private fun writeContent(outDir: File, allPacks: List<PackOut>, daily: DailyOut) {
    allPacks.forEach { File(outDir, "${it.id}.json").writeText(json.encodeToString(PackOut.serializer(), it)) }
    File(outDir, "daily.json").writeText(json.encodeToString(DailyOut.serializer(), daily))
    val index = IndexOut(
        packs = allPacks.map { p ->
            PackSummary(
                id = p.id,
                kind = p.kind,
                theme = p.theme,
                volume = p.volume,
                title = p.title,
                themeTitle = THEMES.values.firstOrNull { it.id == p.theme }?.title ?: p.title,
                file = "${p.id}.json",
                count = p.puzzles.size,
                levels = (1..5).map { l -> p.puzzles.count { it.difficulty.level == l } },
                cover = p.puzzles.lastOrNull()?.reveal,
            )
        },
        daily = DailySummary("daily.json", daily.epoch, daily.puzzles.size),
        sources = SOURCES,
    )
    File(outDir, "index.json").writeText(prettyJson.encodeToString(IndexOut.serializer(), index))
}

/** 수록 현황 (종류×레벨, 크기 분포) */
private fun contentSummary(allPacks: List<PackOut>, daily: DailyOut): List<String> {
    val all = allPacks.flatMap { it.puzzles } + daily.puzzles
    val r = mutableListOf<String>()
    r += "- 전체 수록: 팩 ${allPacks.size}개 / 퍼즐 ${allPacks.sumOf { it.puzzles.size }}개, 데일리 ${daily.puzzles.size}일"
    r += ""
    r += "## 종류 × 레벨"
    r += "| 종류 | L1 | L2 | L3 | L4 | L5 | 합계 |"
    r += "|---|---|---|---|---|---|---|"
    for (kind in listOf("mono", "color")) {
        val ps = all.filter { it.kind == kind }
        r += "| $kind | ${(1..5).joinToString(" | ") { l -> ps.count { it.difficulty.level == l }.toString() }} | ${ps.size} |"
    }
    r += ""
    r += "## 크기(긴 변) 분포"
    all.groupBy { "${it.kind} ${maxOf(it.w, it.h)}" }.toSortedMap().forEach { (k, v) -> r += "- $k: ${v.size}" }
    r += ""
    r += "## probing이 필요한 퍼즐: ${all.count { it.difficulty.technique == "probing" }}"
    r += "## 한 줄 단서 최대: ${all.maxOfOrNull { Grid.fromRows(it.rows).maxClueBlocks() } ?: 0} (상한 $MAX_CLUE_BLOCKS)"
    return r
}

/**
 * 이미 만든 팩·데일리에서 단서 묶음이 [MAX_CLUE_BLOCKS] 를 넘는 퍼즐을 뺀다.
 * 데일리 일정과 팩 구성이 바뀌므로 출시 전에만 쓴다 (출시 후에는 build 의 기준으로만 거른다).
 */
fun prune(outDir: File): BuildReport {
    val index = json.decodeFromString<IndexOut>(File(outDir, "index.json").readText())
    val packs = index.packs.map { json.decodeFromString<PackOut>(File(outDir, it.file).readText()) }
    val daily = json.decodeFromString<DailyOut>(File(outDir, index.daily.file).readText())
    fun reason(p: PuzzleOut): String? = when {
        p.sourceKey in EXCLUDED_KEYS -> "제외 소재"
        Grid.fromRows(p.rows).maxClueBlocks() > MAX_CLUE_BLOCKS -> "단서 ${Grid.fromRows(p.rows).maxClueBlocks()}"
        else -> null
    }
    fun ok(p: PuzzleOut) = reason(p) == null

    val removed = packs.flatMap { it.puzzles }.filterNot(::ok) + daily.puzzles.filterNot(::ok)
    val keptPacks = packs.map { it.copy(puzzles = it.puzzles.filter(::ok)) }
    val emptied = keptPacks.filter { it.puzzles.isEmpty() }
    emptied.forEach { File(outDir, "${it.id}.json").delete() }
    // 빠진 자리부터 요일별 난이도가 어긋나지 않게, 남은 데일리를 원래 순서대로 다시 배치한다
    val firstGap = daily.puzzles.indexOfFirst { !ok(it) }.let { if (it < 0) daily.puzzles.size else it }
    val keptDaily = daily.copy(
        puzzles = extendSchedule(daily.puzzles.take(firstGap), daily.puzzles.drop(firstGap).filter(::ok)),
    )
    writeContent(outDir, keptPacks - emptied.toSet(), keptDaily)

    val r = mutableListOf<String>()
    r += "# 콘텐츠 빌드 리포트"
    r += ""
    r += "- 출시 전 정리(prune): 단서 묶음 ${MAX_CLUE_BLOCKS}개 초과·제외 소재 퍼즐 ${removed.size}개 제외" +
        " (팩 ${packs.sumOf { it.puzzles.size } - keptPacks.sumOf { it.puzzles.size }}, 데일리 ${daily.puzzles.size - keptDaily.puzzles.size})"
    r += contentSummary(keptPacks - emptied.toSet(), keptDaily)
    r += ""
    r += "## 제외한 퍼즐"
    removed.sortedBy { it.id }.forEach { r += "- ${it.id} (${it.kind} ${it.w}×${it.h}, ${reason(it)})" }
    r += ""
    r += "## 팩"
    (keptPacks - emptied.toSet()).forEach { p -> r += "- ${p.id} (${p.title.ko}): ${p.puzzles.size}" }
    return BuildReport(r)
}

/** CLDR 주석(tts) → 이모지 문자(변형 선택자 제외) → 이름 */
private fun loadCldrNames(cldrDir: File, lang: String): Map<String, String> {
    val names = LinkedHashMap<String, String>()
    for ((file, root) in listOf("$lang.json" to "annotations", "${lang}_derived.json" to "annotationsDerived")) {
        val f = File(cldrDir, file)
        if (!f.exists()) continue
        val annotations = json.parseToJsonElement(f.readText()).jsonObject.getValue(root).jsonObject.getValue("annotations").jsonObject
        for ((glyph, entry) in annotations) {
            val tts = entry.jsonObject["tts"]?.jsonArray?.firstOrNull()?.jsonPrimitive?.content ?: continue
            names.putIfAbsent(glyph.replace("️", ""), tts)
        }
    }
    return names
}

/**
 * 이미 만든 팩·데일리의 퍼즐 이름에 일본어·중국어 번체를 채운다 (팩·테마 이름도).
 * 영어 이름(CLDR 영어 tts)으로 이모지를 찾고, 없으면 한국어 이름으로 찾는다. 퍼즐 구성·순서는 바뀌지 않는다.
 */
fun localize(outDir: File, cldrDir: File): BuildReport {
    val en = loadCldrNames(cldrDir, "en")
    val ko = loadCldrNames(cldrDir, "ko")
    val ja = loadCldrNames(cldrDir, "ja")
    val zh = loadCldrNames(cldrDir, "zh_Hant")
    require(en.isNotEmpty() && ja.isNotEmpty() && zh.isNotEmpty()) { "CLDR 주석이 없음: $cldrDir (content/scripts/fetch_sources.sh)" }
    val byEn = HashMap<String, String>().apply { en.forEach { (g, n) -> putIfAbsent(n.lowercase(), g) } }
    val byKo = HashMap<String, String>().apply { ko.forEach { (g, n) -> putIfAbsent(n, g) } }
    val missing = mutableListOf<String>()
    fun names(p: PuzzleOut): PuzzleOut {
        val g = byEn[p.title.en.lowercase()] ?: byKo[p.title.ko]
        if (g == null || ja[g] == null || zh[g] == null) missing += p.id
        if (g == null) return p
        return p.copy(title = p.title.copy(ja = ja[g] ?: p.title.ja, zhHant = zh[g] ?: p.title.zhHant))
    }

    val index = json.decodeFromString<IndexOut>(File(outDir, "index.json").readText())
    val packs = index.packs.map { json.decodeFromString<PackOut>(File(outDir, it.file).readText()) }.map { p ->
        val theme = THEMES.values.first { it.id == p.theme }
        p.copy(title = packTitle(p.kind, theme, p.volume), puzzles = p.puzzles.map(::names))
    }
    val dailyIn = json.decodeFromString<DailyOut>(File(outDir, index.daily.file).readText())
    val daily = dailyIn.copy(puzzles = dailyIn.puzzles.map(::names))
    writeContent(outDir, packs, daily)
    val total = packs.sumOf { it.puzzles.size } + daily.puzzles.size
    return BuildReport(listOf("이름 번역: ${total - missing.size} / $total (일본어·중국어 번체 모두)", "영어로 남는 퍼즐: ${missing.distinct().joinToString()}"))
}
