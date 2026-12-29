package com.hyunnyApps.nonogram.data

import android.util.AtomicFile
import android.util.Log
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import java.io.File

/** 퍼즐 한 판의 저장 데이터 */
@Serializable
data class PuzzleProgress(
    val w: Int,
    val h: Int,
    /** MarkCodec 형식 */
    val marks: String,
    val elapsedMs: Long = 0,
    val hintsUsed: Int = 0,
    val completed: Boolean = false,
    val completedAtMs: Long? = null,
    /** 광고 보고 "정답 보기"로 완성함 (최고 기록·연속 기록에 넣지 않는다) */
    val revealed: Boolean = false,
)

@Serializable
data class PuzzleStatus(
    /** 팩 id 또는 "daily" (팩별 진행률 집계용) */
    val source: String,
    val completed: Boolean,
    /** 최고 기록(ms). 한 번이라도 풀었으면 있고, 다시 풀기를 해도 남는다 */
    val bestMs: Long? = null,
) {
    /** 지금 완료 상태이거나 예전에 푼 적이 있다 (컬렉션·진행률·기록 기준) */
    val everSolved: Boolean get() = completed || bestMs != null
}

/**
 * 퍼즐 진행 저장소. 퍼즐마다 파일 하나(progress/<id>.json), 목록 화면용 요약(progress/summary.json).
 * 모든 쓰기는 AtomicFile 로 한다 → 쓰는 중 앱이 죽어도 이전 내용이 남는다.
 */
class ProgressRepository(rootDir: File, scope: CoroutineScope) {
    private val dir = File(rootDir, "progress").apply { mkdirs() }
    private val summaryFile = AtomicFile(File(dir, "summary.json"))
    private val mutex = Mutex()
    private val json = Json { ignoreUnknownKeys = true }
    private val summarySerializer = MapSerializer(String.serializer(), PuzzleStatus.serializer())

    private val _statuses = MutableStateFlow<Map<String, PuzzleStatus>>(emptyMap())
    /** puzzleId → 상태 (시작한 적 있는 퍼즐만) */
    val statuses: StateFlow<Map<String, PuzzleStatus>> = _statuses.asStateFlow()

    /** 요약 파일 로드 완료 신호. 로드 전에 요약을 덮어쓰면 기록이 사라지므로 쓰기는 반드시 이걸 기다린다 */
    private val summaryLoaded = CompletableDeferred<Unit>()

    init {
        scope.launch(Dispatchers.IO) {
            try {
                val loaded = mutex.withLock { readOrNull(summaryFile) { json.decodeFromString(summarySerializer, it) } }
                if (loaded != null) _statuses.value = loaded
            } finally {
                summaryLoaded.complete(Unit)
            }
        }
    }

    private fun fileOf(id: String) = AtomicFile(File(dir, "${id.replace(Regex("[^A-Za-z0-9_.-]"), "_")}.json"))

    /** 요약 로드를 기다린 뒤 완성 여부 (백그라운드 작업용) */
    suspend fun isCompleted(id: String): Boolean {
        summaryLoaded.await()
        return _statuses.value[id]?.completed == true
    }

    /** 요약 로드를 기다린 뒤 전체 상태 (앱을 켠 직후에도 푼 기록이 빠지지 않게) */
    suspend fun loadedStatuses(): Map<String, PuzzleStatus> {
        summaryLoaded.await()
        return _statuses.value
    }

    suspend fun load(id: String): PuzzleProgress? = withContext(Dispatchers.IO) {
        mutex.withLock { readOrNull(fileOf(id)) { json.decodeFromString(PuzzleProgress.serializer(), it) } }
    }

    suspend fun save(id: String, source: String, progress: PuzzleProgress) = withContext(Dispatchers.IO) {
        summaryLoaded.await()
        mutex.withLock {
            write(fileOf(id), json.encodeToString(PuzzleProgress.serializer(), progress))
            val prevBest = _statuses.value[id]?.bestMs
            val best = if (progress.completed && !progress.revealed) minOf(prevBest ?: Long.MAX_VALUE, progress.elapsedMs) else prevBest
            val status = PuzzleStatus(source, progress.completed, best)
            if (_statuses.value[id] != status) {
                _statuses.update { it + (id to status) }
                write(summaryFile, json.encodeToString(summarySerializer, _statuses.value))
            }
        }
    }

    /** 진행을 지우고 처음부터 (최고 기록은 남긴다) */
    suspend fun reset(id: String) = withContext(Dispatchers.IO) {
        summaryLoaded.await()
        mutex.withLock {
            fileOf(id).delete()
            val old = _statuses.value[id] ?: return@withLock
            _statuses.update { if (old.bestMs != null) it + (id to old.copy(completed = false)) else it - id }
            write(summaryFile, json.encodeToString(summarySerializer, _statuses.value))
        }
    }

    private fun <T> readOrNull(file: AtomicFile, parse: (String) -> T): T? =
        try {
            if (!file.baseFile.exists()) null else parse(file.readFully().toString(Charsets.UTF_8))
        } catch (e: Exception) {
            // 손상된 파일은 무시하고 새로 시작 (앱이 죽는 것보다 낫다)
            Log.w("Progress", "corrupted ${file.baseFile.name}", e)
            null
        }

    private fun write(file: AtomicFile, text: String) {
        val out = file.startWrite()
        try {
            out.write(text.toByteArray(Charsets.UTF_8))
            file.finishWrite(out)
        } catch (e: Exception) {
            file.failWrite(out)
            throw e
        }
    }
}
