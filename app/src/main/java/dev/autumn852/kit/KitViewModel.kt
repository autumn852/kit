package dev.autumn852.kit

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.autumn852.kit.core.Accessory
import dev.autumn852.kit.core.Drink
import dev.autumn852.kit.core.CalorieMath
import dev.autumn852.kit.core.CaloriePlan
import dev.autumn852.kit.core.Forgiveness
import dev.autumn852.kit.core.Profile
import dev.autumn852.kit.core.TrendPoint
import dev.autumn852.kit.core.WeightEntry
import dev.autumn852.kit.core.WeightTrend
import dev.autumn852.kit.data.WeightEntity
import dev.autumn852.kit.update.UpdateInfo
import dev.autumn852.kit.update.Updater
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
    /** Drinks so far, in glasses of water (a can of Coke Zero counts for most of one). */
    val drinks: Double,
    val calories: Int,
    val proteinG: Int,
    val carbsG: Int,
    val fatG: Int,
)

sealed interface UpdateState {
    data object None : UpdateState
    data object Checking : UpdateState
    data object UpToDate : UpdateState
    data class Available(val info: UpdateInfo) : UpdateState
    data class Downloading(val info: UpdateInfo, val progress: Float) : UpdateState
    data class NeedsPermission(val info: UpdateInfo) : UpdateState
    data class Failed(val info: UpdateInfo) : UpdateState
}

data class WarmthInfo(val warmth: Int, val unlocked: List<Accessory>, val next: Accessory?)

@OptIn(ExperimentalCoroutinesApi::class)
class KitViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as KitApp
    private val dao = app.database.care()
    private val weightDao = app.database.weights()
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
            drinks = list.filter { it.careKind == CareKind.WATER }.sumOf { it.credit ?: 1.0 },
            calories = list.sumOf { it.calories ?: 0 },
            proteinG = list.sumOf { it.proteinG ?: 0 },
            carbsG = list.sumOf { it.carbsG ?: 0 },
            fatG = list.sumOf { it.fatG ?: 0 },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TodayInfo(emptyList(), emptyMap(), 0.0, 0, 0, 0, 0))

    /** Yesterday's number of logs, for the "fresh page" forgiveness line. */
    private val yesterdayCount = combine(recent, minuteTicker) { events, now ->
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        val start = today.minusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val end = today.atStartOfDay(zone).toInstant().toEpochMilli()
        events.count { it.timeMillis in start until end }
    }

    val forgiveness: StateFlow<String?> = combine(settings, today, yesterdayCount, dao.lastTime(), minuteTicker) { s, t, y, last, now ->
        if (s == null) null
        else Forgiveness.line(s.foxName, now, zone, last, y, s.goals, t.calories, Instant.ofEpochMilli(now).atZone(zone).dayOfYear)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val weights: StateFlow<List<TrendPoint>> = weightDao.all()
        .map { list -> WeightTrend.trend(list.map { WeightEntry(it.timeMillis, it.kg) }) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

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

    // ---- Updates from GitHub releases ----

    private val _update = MutableStateFlow<UpdateState>(UpdateState.None)
    val update: StateFlow<UpdateState> = _update.asStateFlow()

    init {
        checkForUpdate()
    }

    fun checkForUpdate(force: Boolean = false) {
        viewModelScope.launch {
            if (force) _update.value = UpdateState.Checking
            val info = Updater.check(getApplication(), force)
            _update.value = when {
                info != null -> UpdateState.Available(info)
                force -> UpdateState.UpToDate
                else -> UpdateState.None
            }
        }
    }

    /** Downloads the new version and opens Android's installer. */
    fun installUpdate(info: UpdateInfo) {
        val ctx = getApplication<Application>()
        if (!Updater.canInstall(ctx)) {
            _update.value = UpdateState.NeedsPermission(info)
            ctx.startActivity(Updater.allowInstallsIntent(ctx))
            return
        }
        viewModelScope.launch {
            _update.value = UpdateState.Downloading(info, 0f)
            val apk = Updater.download(ctx, info) { p -> _update.value = UpdateState.Downloading(info, p) }
            if (apk == null) {
                _update.value = UpdateState.Failed(info)
            } else {
                _update.value = UpdateState.Available(info)
                ctx.startActivity(Updater.installIntent(ctx, apk))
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

    /** Logs a drink. Any drink is care for the fox; some count as a bit less than a glass of water. */
    suspend fun logDrink(drink: Drink, name: String? = null, calories: Int? = null): Long {
        val id = dao.insert(
            CareEntity(
                kind = CareKind.WATER.name,
                timeMillis = System.currentTimeMillis(),
                foodName = if (drink == Drink.WATER) null else name?.takeIf { it.isNotBlank() } ?: drink.label,
                calories = calories?.takeIf { it > 0 },
                drink = drink.name,
                credit = settings.value?.credit(drink) ?: drink.credit,
            ),
        )
        lastDrink.value = drink
        val fox = settings.value?.foxName ?: "Your fox"
        val line = when (drink) {
            Drink.WATER -> MoodLines.reaction(CareKind.WATER, fox, id.toInt())
            Drink.DIET_SODA, Drink.SPARKLING -> "Fizz! $fox loved sharing that with you."
            Drink.COFFEE_TEA -> "Mmm, cozy. $fox is warm and happy."
            Drink.OTHER -> "Cheers! $fox enjoyed that drink with you."
        }
        _reaction.value = Reaction(id, CareKind.WATER, line)
        viewModelScope.launch {
            delay(4_000)
            if (_reaction.value?.id == id) _reaction.value = null
        }
        return id
    }

    /** The drink she logged most recently (other than plain water), shown first in the drink chips. */
    val lastDrink = MutableStateFlow<Drink?>(null)

    fun saveMeal(kind: CareKind, photo: File?, estimate: MealEstimate?, note: String?, timeMillis: Long = System.currentTimeMillis()) {
        viewModelScope.launch {
            val before = today.value.calories
            val id = dao.insert(
                CareEntity(
                    kind = kind.name,
                    timeMillis = timeMillis,
                    foodName = estimate?.name?.takeIf { it.isNotBlank() },
                    calories = estimate?.calories,
                    proteinG = estimate?.proteinG,
                    carbsG = estimate?.carbsG,
                    fatG = estimate?.fatG,
                    photoPath = photo?.absolutePath,
                    note = note?.takeIf { it.isNotBlank() },
                ),
            )
            val s = settings.value
            val target = s?.goals?.calorieTarget
            val after = before + (estimate?.calories ?: 0)
            if (s != null && s.goals.showNumbers && target != null && before <= target && after > target) {
                _reaction.value = Reaction(id, kind, Forgiveness.overTargetReaction(s.foxName, id.toInt()))
                viewModelScope.launch {
                    delay(5_000)
                    if (_reaction.value?.id == id) _reaction.value = null
                }
            } else {
                react(id, kind)
            }
        }
    }

    /** Log something she forgot, at the time it happened. */
    fun logAt(kind: CareKind, timeMillis: Long, calories: Int?, name: String?) {
        viewModelScope.launch {
            dao.insert(
                CareEntity(
                    kind = kind.name,
                    timeMillis = timeMillis,
                    foodName = name?.takeIf { it.isNotBlank() },
                    calories = calories,
                ),
            )
        }
    }

    /** Fix a logged entry: no history kept, no judgment, it's just corrected. */
    fun update(entity: CareEntity) {
        viewModelScope.launch { dao.update(entity) }
    }

    // ---- Weight and calorie plan ----

    fun logWeight(lb: Double) {
        viewModelScope.launch {
            weightDao.insert(WeightEntity(timeMillis = System.currentTimeMillis(), kg = dev.autumn852.kit.core.Units.lbToKg(lb)))
        }
    }

    fun deleteWeight(timeMillis: Long) {
        viewModelScope.launch {
            weightDao.allOnce().firstOrNull { it.timeMillis == timeMillis }?.let { weightDao.delete(it.id) }
        }
    }

    fun planFor(profile: Profile): CaloriePlan = CalorieMath.plan(profile)

    fun setProfile(profile: Profile) {
        viewModelScope.launch { store.setProfile(profile) }
    }

    /** Recomputes the calorie target from the profile, using the latest weight trend if there is one. */
    fun recalculateTarget() {
        viewModelScope.launch {
            val s = settings.value ?: return@launch
            val latest = weights.value.lastOrNull()?.trendKg
            val profile = if (latest != null) s.profile.copy(weightKg = latest) else s.profile
            store.setProfile(profile)
            CalorieMath.plan(profile).target?.let { store.setGoals(s.goals.copy(calorieTarget = it)) }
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

    fun finishOnboarding(foxName: String, goals: Goals, nudges: Boolean, profile: Profile) {
        viewModelScope.launch {
            profile.weightKg?.let { kg ->
                if (weightDao.allOnce().isEmpty()) weightDao.insert(WeightEntity(timeMillis = System.currentTimeMillis(), kg = kg))
            }
            store.finishOnboarding(foxName.trim().ifBlank { "Maple" }, goals, nudges, profile)
        }
    }

    fun setDrinkCredit(drink: Drink, credit: Double) {
        viewModelScope.launch { store.setDrinkCredit(drink, credit) }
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
                weights = weightDao.allOnce().map {
                    dev.autumn852.kit.core.ExportWeight(
                        time = Instant.ofEpochMilli(it.timeMillis).atZone(zone).toOffsetDateTime().toString(),
                        lb = Math.round(dev.autumn852.kit.core.Units.kgToLb(it.kg) * 10) / 10.0,
                    )
                },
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
