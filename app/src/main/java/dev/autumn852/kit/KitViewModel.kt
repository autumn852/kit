package dev.autumn852.kit

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.autumn852.kit.core.Accessory
import dev.autumn852.kit.core.CareKind
import dev.autumn852.kit.core.ClaudeResult
import dev.autumn852.kit.core.ClaudeService
import dev.autumn852.kit.core.ExportBundle
import dev.autumn852.kit.core.ExportEvent
import dev.autumn852.kit.core.ExportJson
import dev.autumn852.kit.core.FoxEngine
import dev.autumn852.kit.core.FoxState
import dev.autumn852.kit.core.Goals
import dev.autumn852.kit.core.LocalGoalReader
import dev.autumn852.kit.core.MealEstimate
import dev.autumn852.kit.core.MoodLines
import dev.autumn852.kit.core.Onboarding
import dev.autumn852.kit.data.CareEntity
import dev.autumn852.kit.data.Photos
import dev.autumn852.kit.data.careKind
import dev.autumn852.kit.data.toEvent
import dev.autumn852.kit.data.Settings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant
import java.time.ZoneId

data class Reaction(val id: Long, val kind: CareKind, val line: String)

data class TodayInfo(
    val entries: List<CareEntity>,
    val counts: Map<CareKind, Int>,
    val calories: Int,
    val proteinG: Int,
    val carbsG: Int,
    val fatG: Int,
)

data class WarmthInfo(val warmth: Int, val unlocked: List<Accessory>, val next: Accessory?)

@OptIn(ExperimentalCoroutinesApi::class)
class KitViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as KitApp
    private val dao = app.database.care()
    private val store = app.settingsStore
    private val vault = app.keyVault
    private val zone: ZoneId get() = ZoneId.systemDefault()

    /** Ticks once a minute so the fox's meters drift while the app is open. */
    private val minuteTicker = flow {
        while (true) {
            emit(System.currentTimeMillis())
            delay(60_000)
        }
    }

    val settings: StateFlow<Settings?> = store.settings
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val windowStart = minuteTicker
        .map { now -> Instant.ofEpochMilli(now).atZone(zone).toLocalDate().minusDays(2).atStartOfDay(zone).toInstant().toEpochMilli() }
        .distinctUntilChanged()

    private val recent = windowStart.flatMapLatest { dao.since(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val fox: StateFlow<FoxState?> = combine(recent, settings, minuteTicker, dao.lastTime()) { events, s, now, last ->
        if (s == null) null
        else FoxEngine.state(events.map { it.toEvent() }, s.goals, s.foxName, now, zone, last)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val today: StateFlow<TodayInfo> = combine(recent, minuteTicker) { events, now ->
        val start = Instant.ofEpochMilli(now).atZone(zone).toLocalDate().atStartOfDay(zone).toInstant().toEpochMilli()
        val list = events.filter { it.timeMillis >= start }
        TodayInfo(
            entries = list,
            counts = list.groupingBy { it.careKind }.eachCount(),
            calories = list.sumOf { it.calories ?: 0 },
            proteinG = list.sumOf { it.proteinG ?: 0 },
            carbsG = list.sumOf { it.carbsG ?: 0 },
            fatG = list.sumOf { it.fatG ?: 0 },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TodayInfo(emptyList(), emptyMap(), 0, 0, 0, 0))

    val warmth: StateFlow<WarmthInfo> = dao.counts().map { rows ->
        val counts = rows.mapNotNull { r -> runCatching { CareKind.valueOf(r.kind) to r.n }.getOrNull() }.toMap()
        val w = FoxEngine.warmth(counts)
        WarmthInfo(w, FoxEngine.unlocked(w), FoxEngine.nextUnlock(w))
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), WarmthInfo(0, emptyList(), Accessory.SCARF))

    private val _reaction = MutableStateFlow<Reaction?>(null)
    val reaction: StateFlow<Reaction?> = _reaction.asStateFlow()

    init {
        // Tidy up photos from meals that were never saved (for example if the app was closed mid-way).
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val keep = dao.photoPaths().toSet()
                val dayAgo = System.currentTimeMillis() - 24L * 60 * 60 * 1000
                File(application.filesDir, "meals").listFiles()
                    ?.filter { it.absolutePath !in keep && it.lastModified() < dayAgo }
                    ?.forEach { it.delete() }
            }
        }
    }

    private val _hasKey = MutableStateFlow(vault.hasKey())
    val hasKey: StateFlow<Boolean> = _hasKey.asStateFlow()

    // ---- Care logging ----

    /** Logs a quick care action and returns its id so the screen can offer Undo. */
    suspend fun log(kind: CareKind): Long {
        val id = dao.insert(CareEntity(kind = kind.name, timeMillis = System.currentTimeMillis()))
        react(id, kind)
        return id
    }

    fun saveMeal(kind: CareKind, photo: File?, estimate: MealEstimate?, note: String?) {
        viewModelScope.launch {
            val id = dao.insert(
                CareEntity(
                    kind = kind.name,
                    timeMillis = System.currentTimeMillis(),
                    foodName = estimate?.name?.takeIf { it.isNotBlank() },
                    calories = estimate?.calories,
                    proteinG = estimate?.proteinG,
                    carbsG = estimate?.carbsG,
                    fatG = estimate?.fatG,
                    photoPath = photo?.absolutePath,
                    note = note?.takeIf { it.isNotBlank() },
                ),
            )
            react(id, kind)
        }
    }

    fun delete(id: Long) {
        viewModelScope.launch {
            val entity = dao.byId(id) ?: return@launch
            dao.delete(id)
            withContext(Dispatchers.IO) { Photos.delete(entity.photoPath) }
            if (_reaction.value?.id == id) _reaction.value = null
        }
    }

    private fun react(id: Long, kind: CareKind) {
        val name = settings.value?.foxName ?: "Your fox"
        _reaction.value = Reaction(id, kind, MoodLines.reaction(kind, name, id.toInt()))
        viewModelScope.launch {
            delay(4_000)
            if (_reaction.value?.id == id) _reaction.value = null
        }
    }

    // ---- Photos and Claude ----

    suspend fun importPhoto(uri: Uri): File? = withContext(Dispatchers.IO) {
        runCatching { Photos.importPhoto(getApplication(), uri) }.getOrNull()
    }

    fun discardPhoto(file: File?) {
        if (file != null) viewModelScope.launch(Dispatchers.IO) { Photos.delete(file.absolutePath) }
    }

    private var service: Pair<String, ClaudeService>? = null

    private fun claude(): ClaudeService? {
        val key = vault.load() ?: return null
        service?.let { (k, s) -> if (k == key) return s else s.close() }
        return ClaudeService(key).also { service = key to it }
    }

    suspend fun estimate(photo: File, note: String?): ClaudeResult<MealEstimate> = withContext(Dispatchers.IO) {
        try {
            val c = claude() ?: return@withContext ClaudeResult.Failed("Add a Claude key in Settings to get estimates.")
            c.estimateMeal(photo.readBytes(), note)
        } catch (e: VirtualMachineError) {
            throw e
        } catch (e: Throwable) {
            ClaudeResult.Failed("Something went wrong talking to Claude (${e.javaClass.simpleName}).")
        }
    }

    /**
     * Goals from onboarding answers. Claude reads answers written in her own words; quick picks, no key
     * or any failure fall back to the built-in reader, so onboarding never gets stuck.
     */
    suspend fun goalsFrom(answers: Map<String, String>, foxName: String): Goals = withContext(Dispatchers.IO) {
        val local = LocalGoalReader.read(answers)
        val chipsOnly = Onboarding.questions(foxName).all { q -> answers[q.id]?.let { it in q.chips } ?: true }
        if (chipsOnly) return@withContext local
        try {
            val c = claude() ?: return@withContext local
            when (val r = c.readGoals(answers, foxName)) {
                is ClaudeResult.Ok -> r.value.copy(showNumbers = local.showNumbers)
                is ClaudeResult.Failed -> local
            }
        } catch (e: VirtualMachineError) {
            throw e
        } catch (e: Throwable) {
            local
        }
    }

    // ---- Settings ----

    fun finishOnboarding(foxName: String, goals: Goals, nudges: Boolean) {
        viewModelScope.launch { store.finishOnboarding(foxName.trim().ifBlank { "Maple" }, goals, nudges) }
    }

    fun setNudges(on: Boolean) {
        viewModelScope.launch { store.setNudges(on) }
    }

    fun setFoxName(name: String) {
        if (name.isNotBlank()) viewModelScope.launch { store.setFoxName(name.trim()) }
    }

    fun setGoals(goals: Goals) {
        viewModelScope.launch { store.setGoals(goals) }
    }

    fun setAccessoryHidden(a: Accessory, hidden: Boolean) {
        viewModelScope.launch { store.setAccessoryHidden(a, hidden) }
    }

    fun restartOnboarding() {
        viewModelScope.launch { store.restartOnboarding() }
    }

    fun saveKey(key: String) {
        if (key.isBlank()) return
        viewModelScope.launch(Dispatchers.IO) {
            vault.save(key)
            _hasKey.value = true
        }
    }

    fun clearKey() {
        vault.clear()
        service?.second?.close()
        service = null
        _hasKey.value = false
    }

    suspend fun export(target: Uri): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val s = settings.value ?: return@runCatching false
            val events = dao.all().map { e ->
                ExportEvent(
                    kind = e.kind,
                    time = Instant.ofEpochMilli(e.timeMillis).atZone(zone).toOffsetDateTime().toString(),
                    foodName = e.foodName,
                    calories = e.calories,
                    proteinG = e.proteinG,
                    carbsG = e.carbsG,
                    fatG = e.fatG,
                    note = e.note,
                )
            }
            val bundle = ExportBundle(
                exportedAt = Instant.now().atZone(zone).toOffsetDateTime().toString(),
                foxName = s.foxName,
                goals = s.goals,
                warmth = warmth.value.warmth,
                events = events,
            )
            getApplication<Application>().contentResolver.openOutputStream(target)?.use {
                it.write(ExportJson.encode(bundle).toByteArray())
            } ?: return@runCatching false
            true
        }.getOrDefault(false)
    }

    override fun onCleared() {
        service?.second?.close()
    }
}
