package com.repmacro.app

import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import com.repmacro.app.data.RecordBook
import com.repmacro.app.data.WeighIn
import com.repmacro.app.scale.Person
import com.repmacro.app.scale.ScaleState
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.combine
import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import com.repmacro.app.ai.AssistantChat
import com.repmacro.app.ai.KeyVault
import com.repmacro.app.ai.Models
import com.repmacro.app.ai.PhoneModel
import com.repmacro.app.data.Added
import com.repmacro.app.data.Helper
import com.repmacro.app.data.TrainingFile
import com.repmacro.app.data.TransferException
import com.repmacro.app.ui.addedText
import com.repmacro.app.ui.exportName
import java.io.File
import com.repmacro.app.data.UpdateState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.repmacro.app.data.CustomExercise
import com.repmacro.app.data.Entry
import com.repmacro.app.data.Exercise
import com.repmacro.app.data.ExerciseWithSets
import com.repmacro.app.data.Food
import com.repmacro.app.data.FoodInfo
import com.repmacro.app.data.FoodLookupException
import com.repmacro.app.data.FontException
import com.repmacro.app.data.Fonts
import com.repmacro.app.data.Goals
import com.repmacro.app.data.DEFAULT_MODULES
import com.repmacro.app.data.Look
import com.repmacro.app.data.Meal
import com.repmacro.app.data.Measures
import com.repmacro.app.data.Module
import com.repmacro.app.data.MuscleGroup
import com.repmacro.app.data.MyWorkout
import com.repmacro.app.data.OwnFont
import com.repmacro.app.data.Portion
import com.repmacro.app.data.Prefs
import com.repmacro.app.data.Profile
import com.repmacro.app.data.Reminder
import com.repmacro.app.data.ReminderPref
import com.repmacro.app.data.Ingredient
import com.repmacro.app.data.MyMeal
import com.repmacro.app.data.Routine
import com.repmacro.app.data.RoutineExercise
import com.repmacro.app.data.Source
import com.repmacro.app.data.Wall
import com.repmacro.app.data.Widget
import com.repmacro.app.data.WorkSet
import com.repmacro.app.data.Workout
import com.repmacro.app.data.previousSets
import com.repmacro.app.health.Activity
import com.repmacro.app.health.Health
import com.repmacro.app.health.HealthStatus
import com.repmacro.app.ui.Nutrient
import com.repmacro.app.notify.Rest
import com.repmacro.app.ui.SetupStep
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import com.repmacro.app.data.BadgeBook
import com.repmacro.app.data.Me
import com.repmacro.app.data.Picture
import com.repmacro.app.data.ProfilePictures
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime

sealed interface Screen {
    data object Diary : Screen
    data object Dashboard : Screen
    data object Workout : Screen
    data object Settings : Screen
    data object You : Screen
    data object Weight : Screen
    /** Typing in a weigh-in, or one from before. */
    data class EditWeight(val weighIn: WeighIn? = null) : Screen
    data object Scale : Screen
    data object Records : Screen
    data class Badges(val group: com.repmacro.app.data.BadgeGroup? = null) : Screen
    data object EditProfile : Screen
    /** With [into], food goes into one of the user's own meals instead of the diary. The same goes for the pages after it. */
    data class Search(val meal: Meal, val into: Long? = null) : Screen
    /** Making or changing one of the user's own meals. */
    data class EditMeal(val id: Long, val meal: Meal) : Screen
    data class LogMeal(val id: Long, val meal: Meal) : Screen
    /** Logging a food (entry == null) or editing something already logged. */
    data class Amount(val food: Food, val meal: Meal, val entry: Entry? = null, val into: Long? = null, val item: Ingredient? = null) : Screen
    data class EditFood(val food: Food?, val meal: Meal, val barcode: String = "", val into: Long? = null) : Screen
    data class QuickAdd(val meal: Meal, val into: Long? = null) : Screen
    data class Calories(val nutrient: Nutrient = Nutrient.CALORIES) : Screen
    data object Customize : Screen
    data object AddCard : Screen
    data class EditCard(val id: Int) : Screen
    data object Units : Screen
    data object Appearance : Screen
    /** The first-start questions, or just some of them when opened from Settings. */
    data class Setup(val steps: List<SetupStep> = SetupStep.entries) : Screen
    data object Reminders : Screen
    data object Updates : Screen
    data class Muscles(val lastSession: Boolean = false) : Screen
    data class Session(val id: Long) : Screen
    data class EditSession(val session: com.repmacro.app.data.Session) : Screen
    /** Making or changing one of the user's own workouts. */
    data class EditRoutine(val id: Long) : Screen
    data object Credits : Screen
    /** Exercises and workouts to and from a file. */
    data object Transfer : Screen
    data object Assistant : Screen
    data object AssistantSetup : Screen
    /** Adds to a session, or to one of the user's own workouts when [routine] is set. */
    data class PickExercise(val id: Long, val routine: Boolean = false) : Screen
    data class NewExercise(val id: Long, val routine: Boolean, val name: String) : Screen
    data object MyExercises : Screen
    /** Null for a new one. */
    data class EditExercise(val exercise: CustomExercise? = null) : Screen
}

data class Notice(val text: String, val action: String? = null, val onAction: () -> Unit = {})

sealed interface Online {
    data object Idle : Online
    data object Loading : Online
    data class Done(val foods: List<FoodInfo>) : Online
    data class Failed(val message: String) : Online
}

@OptIn(ExperimentalCoroutinesApi::class)
class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = (app as App).repo
    private val health = (app as App).health
    private val library = (app as App).library
    private val notifier = (app as App).notifier
    private val live = (app as App).live
    private val updater = (app as App).updater

    // --- navigation: the last item is what is on screen ---
    val stack = mutableStateListOf(if (repo.settings.prefs.value.setupDone) Screen.Dashboard else Screen.Setup())
    val screen: Screen get() = stack.last()

    fun open(s: Screen) { stack.add(s) }
    fun back() {
        val left = screen
        if (stack.size > 1) stack.removeAt(stack.lastIndex) else openTab(Screen.Dashboard)
        if (left == Screen.Assistant) chat.leave()
        if (left is Screen.Setup) logTypedWeight()
        if (left is Screen.EditMeal) train { repo.dao.deleteBlankMeals() }
        if (left is Screen.EditRoutine) train { repo.training.deleteBlankRoutines() }
    }
    fun openTab(s: Screen) { if (Screen.Assistant in stack) chat.leave(); stack.clear(); stack.add(s); refreshHealth() }

    private val noticeChannel = Channel<Notice>(Channel.BUFFERED)
    val notices: Flow<Notice> = noticeChannel.receiveAsFlow()
    private fun notify(n: Notice) { noticeChannel.trySend(n) }

    // --- new versions of the app ---
    val appVersion get() = updater.version
    val update: StateFlow<UpdateState> = updater.state
    private val opensChannel = Channel<Intent>(Channel.CONFLATED)
    /** Other apps to open, such as the share sheet. */
    val opens: Flow<Intent> = opensChannel.receiveAsFlow()
    private val installerChannel = Channel<Intent>(Channel.CONFLATED)
    /** Android's installer, to be opened as soon as a download is done. */
    val installers: Flow<Intent> = installerChannel.receiveAsFlow()

    fun checkForUpdate(asked: Boolean) {
        if (asked || (prefs.value.autoUpdate && prefs.value.setupDone)) viewModelScope.launch { updater.check(asked) }
    }
    fun getUpdate() { viewModelScope.launch { updater.get()?.let { installerChannel.trySend(it) } } }
    fun updateLater() = updater.later()
    fun setAutoUpdate(on: Boolean) = repo.settings.update { it.copy(autoUpdate = on) }

    // --- diary ---
    private val day = MutableStateFlow(LocalDate.now())
    val date: StateFlow<LocalDate> = day
    /** Null while the day is loading. */
    val entries: StateFlow<List<Entry>?> = day.flatMapLatest { repo.dao.entriesOn(it) }.state(null)
    val prefs: StateFlow<Prefs> = repo.settings.prefs
    val recent: StateFlow<List<Food>> = repo.dao.recentFoods().state(emptyList())

    fun setDate(d: LocalDate) {
        day.value = d
        activity = null
        refreshHealth()
    }

    fun suggestedMeal() = Meal.forHour(LocalTime.now().hour)

    private val today = MutableStateFlow(LocalDate.now())
    /** Everything logged in the past year, for the dashboard and charts. Null while loading. */
    val year: StateFlow<List<Entry>?> = today.flatMapLatest { repo.dao.entriesBetween(it.minusDays(363), it) }.state(null)

    /** An app left open overnight moves on with the calendar. */
    fun newDay() {
        val now = LocalDate.now()
        if (now == today.value) return
        if (day.value == today.value) setDate(now)
        today.value = now
    }

    fun log(food: Food, amount: Double, unit: Portion, meal: Meal) = once {
        repo.log(food, amount, unit, meal, day.value)
        stack.clear(); stack.add(Screen.Diary)
    }

    fun saveEntry(entry: Entry, amount: Double, unit: Portion, meal: Meal) = once {
        repo.edit(entry, amount, unit, meal)
        back()
    }

    fun delete(entry: Entry) = once {
        repo.remove(entry)
        back()
        notify(Notice("Removed ${entry.info.name}", "Undo") { act { repo.restore(entry) } })
    }

    fun copyFromYesterday(meal: Meal) = act {
        val n = repo.copyMeal(day.value.minusDays(1), day.value, meal)
        notify(Notice(if (n == 0) "Nothing logged for ${meal.label.lowercase()} the day before" else "Copied $n ${if (n == 1) "item" else "items"}"))
    }

    // --- the user's own meals ---
    val myMeals: StateFlow<List<MyMeal>> = repo.dao.savedMeals().state(emptyList())
    fun watchMeal(id: Long): Flow<MyMeal?> = repo.dao.watchMeal(id)

    fun newMeal(meal: Meal) = trainOnce { open(Screen.EditMeal(repo.newMeal(), meal)) }
    fun saveAsMeal(meal: Meal) = trainOnce { repo.saveAsMeal(day.value, meal)?.let { open(Screen.EditMeal(it, meal)) } }
    fun nameMeal(id: Long, name: String) = train { repo.dao.nameMeal(id, name) }
    fun changeServings(id: Long, by: Int) = train { repo.dao.changeServings(id, by) }

    fun addToMeal(id: Long, food: Food, amount: Double, unit: Portion) = trainOnce {
        repo.addToMeal(id, food, amount, unit)
        while (stack.size > 1 && screen !is Screen.EditMeal) stack.removeAt(stack.lastIndex)
    }
    fun measure(i: Ingredient, amount: Double, unit: Portion) = trainOnce { repo.dao.measure(i.id, amount, unit.label, amount * unit.size); back() }
    fun removeFromMeal(i: Ingredient) = trainOnce {
        repo.dao.deleteIngredient(i.id)
        if (screen is Screen.Amount) back()
        notify(Notice("Removed ${i.info.name}", "Undo") { train { if (repo.dao.savedMeal(i.mealId) != null) repo.dao.insert(i) } })
    }
    fun removeMeal(id: Long) = trainOnce {
        val now = repo.dao.savedMeal(id) ?: return@trainOnce
        repo.dao.deleteMeal(id)
        while (stack.size > 1 && (screen is Screen.EditMeal || screen is Screen.LogMeal)) stack.removeAt(stack.lastIndex)
        notify(Notice("Removed ${now.meal.title}. Your diary is unchanged.", "Undo") { train { repo.dao.restoreMeal(now) } })
    }
    /** [m] can hold other amounts than the saved meal, for this one time. */
    fun logMeal(m: MyMeal, servings: Double, meal: Meal) = once {
        repo.logMeal(m, servings, meal, day.value)
        stack.clear(); stack.add(Screen.Diary)
    }

    // --- finding foods ---
    var query by mutableStateOf("")
        private set
    var mine by mutableStateOf<List<Food>>(emptyList())
        private set
    var generic by mutableStateOf<List<FoodInfo>>(emptyList())
        private set
    var online by mutableStateOf<Online>(Online.Idle)
        private set
    var lookingUp by mutableStateOf(false)
        private set
    private var localJob: Job? = null
    private var onlineJob: Job? = null

    fun startSearch(meal: Meal, into: Long? = null) {
        type("")
        open(Screen.Search(meal, into))
        viewModelScope.launch { repo.prepareSearch() }
    }

    fun type(q: String) {
        query = q
        onlineJob?.cancel()
        online = Online.Idle
        localJob?.cancel()
        localJob = viewModelScope.launch {
            delay(120)
            val (m, g) = repo.searchLocal(q)
            mine = m
            generic = g
        }
    }

    /** Runs only on request: Open Food Facts allows about ten searches a minute. */
    fun searchOnline() {
        val q = query.trim()
        if (q.length < 2) return
        if (q.length in 8..14 && q.all(Char::isDigit)) {
            (screen as? Screen.Search)?.let { return scanned(q, it.meal, it.into) }
        }
        onlineJob?.cancel()
        online = Online.Loading
        onlineJob = viewModelScope.launch {
            online = try {
                Online.Done(repo.searchOnline(q))
            } catch (e: CancellationException) {
                throw e
            } catch (e: FoodLookupException) {
                Online.Failed(e.message!!)
            } catch (e: Exception) {
                Online.Failed("Open Food Facts sent something unexpected. Try again shortly.")
            }
        }
    }

    fun pick(info: FoodInfo, meal: Meal, into: Long? = null) = act { open(Screen.Amount(repo.asFood(info), meal, into = into)) }
    fun pick(food: Food, meal: Meal, into: Long? = null) = open(Screen.Amount(food, meal, into = into))

    fun scanned(code: String, meal: Meal, into: Long? = null) {
        if (lookingUp) return
        lookingUp = true
        viewModelScope.launch {
            try {
                val food = repo.lookupBarcode(code)
                if (food != null) open(Screen.Amount(food, meal, into = into))
                else {
                    open(Screen.EditFood(null, meal, code, into))
                    notify(Notice("No nutrition facts for that barcode yet. Add them from the label."))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: FoodLookupException) {
                notify(Notice(e.message!!, "Retry") { scanned(code, meal, into) })
            } catch (e: Exception) {
                notify(Notice("Couldn't look up that barcode. Try again."))
            } finally {
                lookingUp = false
            }
        }
    }

    // --- the user's own foods ---

    /** Saves the food, then goes on to choosing the amount. */
    fun saveFood(food: Food, meal: Meal, into: Long? = null) = once {
        val saved = repo.saveFood(food.copy(info = food.info.copy(source = Source.CUSTOM), lastUsed = System.currentTimeMillis()))
        while (screen is Screen.EditFood || screen is Screen.Amount) stack.removeAt(stack.lastIndex)
        open(Screen.Amount(saved, meal, into = into))
    }

    fun toggleStar(food: Food, onSaved: (Food) -> Unit) = act { onSaved(repo.saveFood(food.copy(favorite = !food.favorite))) }

    fun forget(food: Food) = once {
        repo.dao.deleteFood(food.id)
        type(query)
        back()
        notify(Notice("Removed from your foods. Your diary is unchanged."))
    }

    // --- training ---
    /** Null while loading. */
    val workouts: StateFlow<List<Workout>?> = repo.training.workouts().state(null)
    // Worked out in the background, but handed over on the main thread.
    val records: StateFlow<RecordBook?> = repo.training.workouts().mapLatest<List<Workout>, RecordBook?> { withContext(Dispatchers.Default) { RecordBook(it) } }.state(null)
    val badges: StateFlow<BadgeBook?> = combine(repo.training.workouts(), repo.dao.foodDays(), repo.dao.newFoods(), combine(repo.settings.prefs.map { it.pounds }.distinctUntilChanged(), repo.training.steps(), ::Pair), today) { w, days, foods, (pounds, steps), now ->
        suspend { withContext(Dispatchers.Default) { BadgeBook(w, RecordBook(w).broken, days, foods, pounds, now, steps = steps) } }
    }.mapLatest<suspend () -> BadgeBook, BadgeBook?> { it() }.state(null)
    var rest by mutableStateOf(live.rest.value)
        private set
    var exerciseQuery by mutableStateOf("")
        private set
    var exerciseGroup by mutableStateOf<MuscleGroup?>(null)
        private set
    /** Only cardio in the list. */
    var exerciseCardio by mutableStateOf(false)
        private set
    var exercises by mutableStateOf<List<Exercise>?>(null)
        private set
    private var exerciseJob: Job? = null
    /** Fair, so typed numbers are stored in the order they were typed, and before Finish reads them. */
    private val setLock = Mutex()

    fun startWorkout(copyOf: Workout? = null) = once {
        val running = repo.training.active()
        if (running != null && copyOf != null) notify(Notice("Finish or discard the workout in progress first."))
        else open(Screen.Session(repo.startWorkout(copyOf)))
    }

    // --- workouts made in advance ---
    val routines: StateFlow<List<MyWorkout>?> = repo.training.routines().state(null)

    fun startRoutine(r: MyWorkout) = once {
        if (repo.training.active() != null) notify(Notice("Finish or discard the workout in progress first."))
        // Typing a name saves in the background, so take the latest version.
        else setLock.withLock { repo.training.routine(r.routine.id) }?.let { open(Screen.Session(repo.startWorkout(it))) }
    }
    fun newRoutine() = trainOnce { open(Screen.EditRoutine(repo.training.insert(Routine()))) }
    fun nameRoutine(id: Long, name: String) { viewModelScope.launch { setLock.withLock { repo.training.nameRoutine(id, name) } } }
    fun changeSets(e: RoutineExercise, by: Int) = train { repo.training.changeSets(e.id, by) }
    fun changeWarmUps(e: RoutineExercise, by: Int) = train { repo.training.changeWarmUps(e.id, by) }
    fun moveInRoutine(e: RoutineExercise, by: Int) = train { repo.moveInRoutine(e, by) }
    fun removeFromRoutine(e: RoutineExercise) = train {
        val now = repo.training.routine(e.routineId)?.rawExercises?.find { it.id == e.id } ?: return@train
        repo.training.deleteRoutineExercise(e.id)
        notify(Notice("Removed ${e.name}", "Undo") { train { if (repo.training.routine(e.routineId) != null) repo.training.insert(now) } })
    }
    fun removeRoutine(id: Long) = trainOnce {
        val now = repo.training.routine(id) ?: return@trainOnce
        repo.training.deleteRoutine(id)
        back()
        notify(Notice("Removed ${now.routine.title}. Finished workouts are kept.", "Undo") { train { repo.training.restoreRoutine(now) } })
    }

    fun openWorkoutTab() {
        openTab(Screen.Workout)
        viewModelScope.launch { repo.training.active()?.let { if (screen == Screen.Workout) open(Screen.Session(it.id)) } }
    }

    init {
        viewModelScope.launch {
            combine(repo.training.workouts().map { all -> all.firstOrNull { it.session.endedAt == null } }, live.rest, repo.settings.prefs.map { it.liveWorkout }, ::Triple)
                .distinctUntilChanged().conflate().collect { live.refresh() }
        }
        viewModelScope.launch { live.rest.collect { rest = it } }
        viewModelScope.launch { repo.correctMuscles(library) }
        viewModelScope.launch { repo.addMissingPictures() }
    }

    private fun train(block: suspend () -> Unit) = act { setLock.withLock { block() } }
    private fun trainOnce(block: suspend () -> Unit) = once { setLock.withLock { block() } }

    fun saveSet(s: WorkSet, ticked: Boolean) {
        viewModelScope.launch { setLock.withLock { repo.saveSet(s) } }
        val seconds = prefs.value.restSeconds
        // After a run there is no next set to rest for.
        if (ticked && s.reps != null && seconds > 0) live.startRest(Rest(System.currentTimeMillis() + seconds * 1000L, seconds))
    }
    fun addSet(e: ExerciseWithSets) = train { repo.addSet(e) }
    fun addWarmUp(e: ExerciseWithSets) = train { repo.training.addWarmUp(e.exercise.id) }
    fun removeSet(s: WorkSet) = train { repo.training.deleteSet(s.id) }
    fun moveExercise(w: Workout, e: ExerciseWithSets, by: Int) = train { repo.moveExercise(w, e, by) }
    fun removeExercise(e: ExerciseWithSets) = train {
        // Read again under the lock, so that Undo brings back the latest numbers.
        val now = repo.training.workout(e.exercise.sessionId)?.rawExercises?.find { it.exercise.id == e.exercise.id } ?: return@train
        repo.training.deleteExercise(e.exercise.id)
        notify(Notice("Removed ${e.exercise.name}", "Undo") { train { repo.training.insert(now.exercise); repo.training.insertSets(now.rawSets) } })
    }
    fun editSession(s: com.repmacro.app.data.Session) = trainOnce {
        // Numbers may have changed while the form was open; only take over what the form edits.
        repo.training.workout(s.id)?.let { repo.updateSession(it.session.copy(name = s.name, startedAt = s.startedAt, endedAt = s.endedAt)) }
        back()
    }

    fun finishWorkout(w: Workout) = trainOnce {
        val wasActive = w.session.endedAt == null
        if (!repo.finishWorkout(w.session.id)) {
            notify(Notice(if (wasActive) "Fill in at least one set first, or discard the workout." else "Fill in at least one set, or delete the workout."))
            return@trainOnce
        }
        if (wasActive) {
            live.startRest(null)
            openTab(Screen.Workout)
            open(Screen.Muscles(lastSession = true))
        } else back()
    }

    fun deleteWorkout(w: Workout) = trainOnce {
        val now = repo.training.workout(w.session.id) ?: return@trainOnce
        repo.removeWorkout(now.session)
        if (now.session.endedAt == null) live.startRest(null)
        back()
        notify(Notice(if (now.session.endedAt == null) "Workout discarded" else "Workout deleted", "Undo") {
            train {
                // Only one workout can be in progress.
                if (now.session.endedAt == null && repo.training.active() != null) notify(Notice("Another workout is already in progress."))
                else repo.restoreWorkout(now)
            }
        })
    }

    fun changeRest(by: Int?) = live.changeRest(by)

    fun openPicker(id: Long, routine: Boolean = false) {
        exercises = null
        findExercises("", null, false)
        open(Screen.PickExercise(id, routine))
    }

    fun findExercises(q: String = exerciseQuery, g: MuscleGroup? = exerciseGroup, cardio: Boolean = exerciseCardio) {
        exerciseCardio = cardio
        exerciseQuery = q
        exerciseGroup = g
        exerciseJob?.cancel()
        exerciseJob = viewModelScope.launch {
            exercises = library.search(q, repo.training.customExercises().first().map { it.toExercise() }, g, cardio)
        }
    }

    fun addExercise(to: Long, routine: Boolean, x: Exercise) = once { put(to, routine, x) }
    private suspend fun put(to: Long, routine: Boolean, x: Exercise) = setLock.withLock {
        val sets = if (x.cardio == null) 3 else 1
        if (routine) repo.addToRoutine(to, x, sets)
        else {
            val w = repo.training.workout(to) ?: return@withLock
            repo.addExercise(to, x, workouts.value.orEmpty().previousSets(x.key, w.session).size.takeIf { it > 0 } ?: sets)
        }
        while (screen is Screen.PickExercise || screen is Screen.NewExercise) stack.removeAt(stack.lastIndex)
    }

    fun createExercise(to: Long, routine: Boolean, x: CustomExercise) = once {
        val id = repo.training.insert(x)
        put(to, routine, x.copy(id = id).toExercise())
    }

    /** By name. Null while loading. */
    val ownExercises: StateFlow<List<CustomExercise>?> = repo.training.customExercises().state(null)

    fun saveExercise(x: CustomExercise) = once {
        if (x.id == 0L) repo.training.insert(x) else repo.training.correct(x)
        if (screen is Screen.EditExercise) back()
    }

    fun forgetExercise(x: Exercise) = act {
        val c = repo.training.customExercises().first().find { it.toExercise().key == x.key } ?: return@act
        repo.training.delete(c)
        findExercises()
        notify(Notice("Removed ${x.name}. Past workouts keep it.", "Undo") { act { repo.training.insert(c); findExercises() } })
    }

    // --- body ---
    /** Newest first. Null while loading. */
    val weighIns: StateFlow<List<WeighIn>?> = repo.body.weighIns().state(null)
    private val scales = (app as App).scale
    val scale: StateFlow<ScaleState> = scales.state

    fun startScale() = scales.start(Person(prefs.value.profile, LocalDate.now().year, prefs.value.measures.body))
    fun stopScale() = scales.stop()
    fun saveWeighIn(w: WeighIn) = once {
        repo.saveWeighIn(w)
        back()
        notify(Notice("Saved ${prefs.value.measures.weighText(w.kg)}"))
    }
    /** One that the scale had kept, while the screen stays open. */
    fun keepWeighIn(w: WeighIn) = act { repo.saveWeighIn(w) }
    fun removeWeighIn(w: WeighIn) = once {
        repo.removeWeighIn(w)
        back()
        notify(Notice("Removed ${prefs.value.measures.weighText(w.kg)}", "Undo") { act { repo.restoreWeighIn(w) } })
    }

    // --- assistant ---
    val chat = AssistantChat(app, viewModelScope, repo, library, KeyVault(app), Models(app))

    fun openAssistant() {
        chat.follow()
        open(Screen.Assistant)
    }
    fun setHelper(h: Helper) { chat.leave(); repo.settings.update { it.copy(helper = h) } }
    fun setShareWithGemini(on: Boolean) = repo.settings.update { it.copy(shareWithGemini = on) }
    fun connectGemini(key: String) = chat.saveKey(key) { setHelper(Helper.GEMINI) }
    fun getModel(m: PhoneModel, onlyWifi: Boolean) { chat.models.download(m, onlyWifi); chat.follow() }
    fun takeProposal(turn: Int, card: Int) = act { chat.take(turn, card) }
    override fun onCleared() { chat.leave() }

    // --- exercises and workouts to and from a file ---
    /** Everything that could go into a file. Null while loading. */
    var mineToExport by mutableStateOf<TrainingFile?>(null)
        private set
    /** A file that was picked, and what of it is new here. */
    var toImport by mutableStateOf<Pair<TrainingFile, Added>?>(null)
        private set

    fun openTransfer() {
        toImport = null
        open(Screen.Transfer)
        loadExport()
    }
    private fun loadExport() = act { mineToExport = repo.trainingFile() }

    fun exportTo(uri: Uri, file: TrainingFile) = fileWork("Couldn't save the file there. Try another place.") {
        getApplication<Application>().contentResolver.openOutputStream(uri, "wt")!!.use { it.write(file.write().encodeToByteArray()) }
        "Saved"
    }
    fun share(file: TrainingFile) = fileWork("Couldn't make the file. Try again.") {
        val app = getApplication<Application>()
        val f = File(app.cacheDir, "share/${exportName()}").also { it.parentFile!!.mkdirs() }
        f.writeText(file.write())
        val uri = FileProvider.getUriForFile(app, app.packageName + ".files", f)
        val send = Intent(Intent.ACTION_SEND).setType("application/json").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        send.clipData = android.content.ClipData.newRawUri(null, uri)
        opensChannel.trySend(Intent.createChooser(send, null))
        null
    }
    fun openImport(uri: Uri) = fileWork("Couldn't open that file.") {
        val file = getApplication<Application>().contentResolver.openInputStream(uri)!!.use(TrainingFile::read)
        if (file.isEmpty) throw TransferException("There is nothing in that file.")
        val added = repo.training.compare(file).added
        withContext(Dispatchers.Main) { toImport = file to added }
        null
    }
    fun forgetImport() { toImport = null }
    fun import(file: TrainingFile) = train {
        val a = repo.training.add(file, System.currentTimeMillis())
        repo.correctMuscles(library)
        toImport = null
        mineToExport = repo.trainingFile()
        notify(Notice("Added " + addedText(a)))
    }

    private fun fileWork(problem: String, block: suspend () -> String?) {
        viewModelScope.launch {
            val text = try {
                withContext(Dispatchers.IO) { block() }
            } catch (e: CancellationException) {
                throw e
            } catch (e: TransferException) {
                e.message
            } catch (e: Exception) {
                problem
            }
            text?.let { notify(Notice(it)) }
        }
    }

    // --- dashboard and reminders ---
    /** Null when steps aren't shared with the app. */
    var steps by mutableStateOf<Map<LocalDate, Long>?>(null)
        private set
    var notificationsAllowed by mutableStateOf(true)
        private set

    fun checkNotifications() {
        val before = notificationsAllowed
        notificationsAllowed = notifier.allowed
        if (notificationsAllowed && !before) viewModelScope.launch { live.refresh(again = true) }
    }
    fun setLiveWorkout(on: Boolean) = repo.settings.update { it.copy(liveWorkout = on) }
    fun setModules(m: List<Module>) = repo.settings.update { it.copy(modules = m) }
    /** Goes straight on to the new card's options. */
    fun addModule(w: Widget) {
        val all = prefs.value.modules
        val m = Module((all.maxOfOrNull { it.id } ?: 0) + 1, w)
        setModules(all + m)
        back()
        open(Screen.EditCard(m.id))
    }
    fun removeModule(m: Module) {
        val before = prefs.value.modules
        back()
        setModules(before.filter { it.id != m.id })
        notify(Notice("Removed ${m.title.ifBlank { m.widget.label }}", "Undo") { setModules(before) })
    }
    fun resetModules() {
        val before = prefs.value.modules
        setModules(DEFAULT_MODULES)
        notify(Notice("Back to the original dashboard", "Undo") { setModules(before) })
    }
    fun setReminder(r: Reminder, p: ReminderPref) {
        repo.settings.update { it.copy(reminders = it.reminders + (r to p)) }
        notifier.schedule(r, prefs.value)
    }
    fun setTrainingDays(d: Set<DayOfWeek>) {
        repo.settings.update { it.copy(trainingDays = d) }
        notifier.schedule(Reminder.WORKOUT, prefs.value)
    }
    /** Switched on from the goal weight; the day and time are in the reminders. */
    fun remindWeekly() {
        setReminder(Reminder.WEIGH_IN, prefs.value.reminders.getValue(Reminder.WEIGH_IN).copy(on = true))
        notify(Notice("You'll be reminded every week", "Change") { open(Screen.Reminders) })
    }
    fun setWeighDay(d: DayOfWeek) {
        repo.settings.update { it.copy(weighDay = d) }
        notifier.schedule(Reminder.WEIGH_IN, prefs.value)
    }
    fun setMeasures(m: Measures) = repo.settings.update { it.copy(measures = m) }
    fun setMe(change: (Me) -> Me) {
        repo.settings.update { it.copy(me = change(it.me)) }
        tidyPictures()
    }
    private fun tidyPictures() = act { withContext(Dispatchers.IO) { repo.settings.prefs.value.let { ProfilePictures.tidy(getApplication(), it.me, it.look.wallPicture) } } }
    fun setPicture(p: Picture, uri: Uri) = act {
        val name = withContext(Dispatchers.IO) { ProfilePictures.save(getApplication(), uri, p) }
        if (name == null) notify(Notice("That file couldn't be opened as a picture")) else if (p == Picture.WALL) setLook(prefs.value.look.copy(wall = Wall.OWN, wallPicture = name)) else setMe { it.with(p, name) }
    }
    fun setLook(l: Look) {
        val before = prefs.value.look.wallPicture
        repo.settings.update { it.copy(look = l) }
        if (before != null && before != l.wallPicture) tidyPictures()
    }
    fun addFont(uri: Uri) {
        viewModelScope.launch {
            try {
                val f = withContext(Dispatchers.IO) { Fonts.add(getApplication(), uri) }
                repo.settings.update { it.copy(look = it.look.copy(font = f.file, ownFonts = it.look.ownFonts + f)) }
                notify(Notice("Now using ${f.name}"))
            } catch (e: FontException) {
                notify(Notice(e.message!!))
            }
        }
    }
    fun noFilePicker() = notify(Notice("This phone has no app for picking files."))
    fun removeFont(f: OwnFont) {
        // Stop using it before the file goes.
        repo.settings.update { p -> p.copy(look = p.look.let { l -> l.copy(font = if (l.font == f.file) Look().font else l.font, ownFonts = l.ownFonts - f) }) }
        Fonts.file(getApplication(), f.file).delete()
        notify(Notice("Removed ${f.name}"))
    }
    /** A weight typed in with the personal info counts as a weigh-in once that page is left. */
    private var typedWeight = false
    fun setProfile(p: Profile) {
        if (p.weightKg != null && p.weightKg != prefs.value.profile.weightKg) typedWeight = true
        // Progress counts from the weight at which a goal was set.
        val old = prefs.value.profile
        val from = if (p.goalKg != old.goalKg || p.aim != old.aim) p.weightKg.takeIf { p.goalKg != null } else p.goalFromKg
        repo.settings.update { it.copy(profile = p.copy(goalFromKg = from)) }
    }
    private fun logTypedWeight() {
        val kg = prefs.value.profile.weightKg
        if (typedWeight && kg != null) act { if (repo.body.latest()?.kg != kg) repo.saveWeighIn(WeighIn(at = System.currentTimeMillis(), kg = kg)) }
        typedWeight = false
    }
    fun finishSetup() {
        val first = !prefs.value.setupDone
        repo.settings.update { it.copy(setupDone = true) }
        logTypedWeight()
        if (first) openTab(Screen.Dashboard) else back()
    }
    fun setRestSeconds(s: Int) = repo.settings.update { it.copy(restSeconds = s) }

    /** Where a tapped notification leads. */
    fun openFrom(target: String) {
        when {
            target == "workout" -> openWorkoutTab()
            target == "weigh" -> { openTab(Screen.You); open(Screen.Weight) }
            else -> {
                setDate(LocalDate.now())
                openTab(Screen.Diary)
                Meal.entries.find { target == "meal:${it.name}" }?.let(::startSearch)
            }
        }
    }

    // --- settings and Health Connect ---
    var healthStatus by mutableStateOf(HealthStatus.UNAVAILABLE)
        private set
    var granted by mutableStateOf<Set<String>>(emptySet())
        private set
    var activity by mutableStateOf<Activity?>(null)
        private set
    /** Active calories burned today, whatever day the diary shows. */
    var burnedToday by mutableStateOf(0.0)
        private set
    var syncProblem by mutableStateOf(false)
        private set

    fun setGoals(g: Goals) = repo.settings.update { it.copy(goals = g) }
    fun setAddBurned(on: Boolean) = repo.settings.update { it.copy(addBurned = on) }
    fun setAddCardio(on: Boolean) = repo.settings.update { it.copy(addCardio = on) }
    fun setStepGoal(steps: Int) {
        repo.settings.update { it.copy(stepGoal = steps) }
        viewModelScope.launch { repo.training.setStepGoal(LocalDate.now(), steps) }
    }
    fun setHealthSync(on: Boolean) { repo.settings.update { it.copy(healthSync = on) }; refreshHealth() }

    fun permissionsAnswered(result: Set<String>) {
        if (Health.WRITE in result) setHealthSync(true)
        else {
            notify(Notice("Health Connect didn't grant access. You can allow it in Health Connect's settings."))
            refreshHealth()
        }
    }

    /** Writes everything again, for when data was cleared on the Health Connect side. */
    fun resendAll() = act {
        repo.dao.markAllDirty()
        repo.training.markAllDirty()
        repo.body.markAllDirty()
        repo.sync()
        notify(Notice("Everything sent to Health Connect"))
    }

    private var healthJob: Job? = null
    fun refreshHealth() {
        healthJob?.cancel()
        healthJob = viewModelScope.launch {
            try {
                healthStatus = health.status
                granted = health.granted()
                repo.sync()
                syncProblem = false
                val d = day.value
                val a = health.activity(d, granted)
                if (d == day.value) activity = a
                val today = LocalDate.now()
                burnedToday = (if (d == today) a else health.activity(today, granted))?.activeKcal ?: 0.0
                // Health Connect shares the last 30 days, which also catches up on days when the app wasn't opened.
                val walked = if (Health.READ_STEPS in granted) health.stepsByDay(today.minusDays(29), today, granted) else null
                steps = walked
                if (walked != null) repo.training.saveSteps(walked, prefs.value.stepGoal, today)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Entries stay marked as unsent, so the next refresh retries them.
                syncProblem = true
            }
        }
    }

    /** Runs a user action, then pushes the result to Health Connect. */
    private var busy = false
    /** The page that is really being shown, which runs a little behind [stack]. */
    private var shown: Pair<Int, Screen>? = null
    fun arrived() { shown = stack.size to screen }
    /** For what saves or removes something and then leaves the page: a second tap before the next page is there does nothing. */
    private fun once(block: suspend () -> Unit) {
        if (busy || shown != null && shown != stack.size to screen) return
        busy = true
        act { try { block() } finally { busy = false } }
    }

    private fun act(block: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                block()
                refreshHealth()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                notify(Notice("That didn't work. Please try again."))
            }
        }
    }

    private fun <T> Flow<T>.state(initial: T) = stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), initial)
}
