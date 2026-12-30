package com.repmacro.app

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.DrawerDefaults
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.rememberCoroutineScope
import com.repmacro.app.data.TabPlace
import com.repmacro.app.ui.Page
import com.repmacro.app.ui.between
import com.repmacro.app.ui.gone
import com.repmacro.app.ui.isTab
import com.repmacro.app.ui.neighbour
import com.repmacro.app.ui.slideBetween
import com.repmacro.app.ui.untouchable
import kotlinx.coroutines.launch
import com.repmacro.app.data.cardioKcal
import androidx.activity.result.PickVisualMediaRequest
import androidx.compose.foundation.lazy.rememberLazyListState
import com.repmacro.app.data.Picture
import com.repmacro.app.ui.BadgesScreen
import com.repmacro.app.ui.EditProfileScreen
import com.repmacro.app.ui.ProfileActions
import com.repmacro.app.ui.ProfileBackground
import com.repmacro.app.ui.ProfileData
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.Color
import androidx.compose.material3.Surface
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.RowScope
import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.res.Configuration
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import android.bluetooth.BluetoothAdapter
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Settings
import com.repmacro.app.scale.ScaleProblem
import com.repmacro.app.scale.ScaleReader
import com.repmacro.app.ui.FitText
import com.repmacro.app.ui.RecordsScreen
import com.repmacro.app.ui.ScaleScreen
import com.repmacro.app.ui.WeighInScreen
import com.repmacro.app.ui.WeightScreen
import com.repmacro.app.ui.YouScreen
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.PermissionController
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import com.repmacro.app.data.Food
import com.repmacro.app.data.Look
import com.repmacro.app.data.Widget
import com.repmacro.app.health.Health
import com.repmacro.app.health.HealthStatus
import com.repmacro.app.ui.AddCardScreen
import com.repmacro.app.ui.AmountScreen
import com.repmacro.app.ui.AppearanceScreen
import com.repmacro.app.ui.CaloriesScreen
import com.repmacro.app.ui.CreditsScreen
import com.repmacro.app.ui.CustomizeScreen
import com.repmacro.app.ui.DashActions
import com.repmacro.app.ui.DashData
import com.repmacro.app.ui.DashboardScreen
import com.repmacro.app.ui.DiaryScreen
import com.repmacro.app.ui.EditCardScreen
import com.repmacro.app.ui.EditFoodScreen
import com.repmacro.app.ui.EditSessionScreen
import com.repmacro.app.ui.ExercisePicker
import com.repmacro.app.ui.LocalMeasures
import com.repmacro.app.ui.AppBackground
import com.repmacro.app.ui.Intro
import android.animation.ValueAnimator
import com.repmacro.app.ui.MacroTheme
import com.repmacro.app.ui.MusclesScreen
import com.repmacro.app.ui.MyExercisesScreen
import com.repmacro.app.ui.NewExerciseScreen
import com.repmacro.app.ui.Nutrient
import com.repmacro.app.ui.QuickAddScreen
import com.repmacro.app.ui.Range
import com.repmacro.app.ui.RemindersScreen
import com.repmacro.app.ui.RoutineScreen
import com.repmacro.app.ui.LogMealScreen
import com.repmacro.app.ui.SavedMealScreen
import com.repmacro.app.ui.SearchScreen
import com.repmacro.app.ui.SessionScreen
import com.repmacro.app.ui.SettingsScreen
import com.repmacro.app.ui.SetupScreen
import com.repmacro.app.ui.SetupStep
import com.repmacro.app.ai.Gemini
import com.repmacro.app.ui.AssistantScreen
import com.repmacro.app.ui.AssistantSetupScreen
import com.repmacro.app.ui.TransferScreen
import com.repmacro.app.ui.UnitsScreen
import com.repmacro.app.ui.exportName
import com.repmacro.app.data.TrainingFile
import com.repmacro.app.ui.UpdatePanel
import com.repmacro.app.ui.UpdatesScreen
import com.repmacro.app.ui.WorkoutScreen
import com.repmacro.app.ui.isDark
import com.repmacro.app.ui.updateLine
import com.repmacro.app.ui.pageColor
import com.repmacro.app.ui.LocalTheme
import com.repmacro.app.data.Theme
import java.time.LocalDate
import kotlinx.coroutines.flow.collectLatest

class MainActivity : ComponentActivity() {
    /** The animation at the start is playing. */
    private var intro by mutableStateOf(false)
    private val vm: AppViewModel by viewModels { viewModelFactory { initializer { AppViewModel(application) } } }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Not when the phone is turned, or on the way to what a notification is about, or with animations switched off.
        if (savedInstanceState == null) intro = !follow(intent) && ValueAnimator.areAnimatorsEnabled()
        setThemedContent({ vm.prefs.collectAsStateWithLifecycle().value.look }, vm.prefs.value.look) {
            val prefs by vm.prefs.collectAsStateWithLifecycle()
            CompositionLocalProvider(LocalMeasures provides prefs.measures) {
                MacroApp(vm)
                if (intro) Intro { intro = false }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (follow(intent)) intro = false
    }

    /** A tapped notification says where to go. Reopening from the recent apps list replays the old intent, so skip those. */
    private fun follow(i: Intent): Boolean {
        val to = i.getStringExtra(OPEN)
        if (to == null || i.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return false
        vm.openFrom(to)
        return true
    }

    override fun onStart() { super.onStart(); visible = true }
    override fun onStop() { visible = false; super.onStop() }

    override fun onResume() {
        super.onResume()
        vm.newDay()
        vm.refreshHealth()
        vm.checkNotifications()
        vm.checkForUpdate(asked = false)
    }

    companion object {
        const val OPEN = "open"
        @Volatile var visible = false
            private set
    }
}

/** Keeps the clock and navigation buttons readable on the chosen background, and the window behind the app the same color. */
private fun ComponentActivity.paintWindow(look: Look, dark: Boolean) {
    SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT) { dark }.let { enableEdgeToEdge(it, it) }
    window.setBackgroundDrawable(ColorDrawable(pageColor(look, dark).toArgb()))
}

/** Paints the window before the first frame, then again only when the look changes. */
fun ComponentActivity.setThemedContent(look: @Composable () -> Look, now: Look, content: @Composable () -> Unit) {
    val first = isDark(now, resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES)
    var painted = pageColor(now, first) to first
    paintWindow(now, first)
    setContent {
        val l = look()
        val dark = isDark(l, isSystemInDarkTheme())
        val page = pageColor(l, dark) to dark
        LaunchedEffect(page) { if (page != painted) { painted = page; paintWindow(l, dark) } }
        MacroTheme(l, content)
    }
}

private class Tab(val screen: Screen, val label: String, val icon: @Composable () -> Unit)
private val TABS = listOf(
    Tab(Screen.Dashboard, "Dashboard") { Icon(painterResource(R.drawable.ic_dashboard), null) },
    Tab(Screen.Diary, "Food") { Icon(painterResource(R.drawable.ic_food), null) },
    Tab(Screen.Workout, "Workout") { Icon(painterResource(R.drawable.ic_dumbbell), null) },
    Tab(Screen.You, "You") { Icon(Icons.Filled.Person, null) },
    Tab(Screen.Settings, "Settings") { Icon(Icons.Filled.Settings, null) },
)

/** A bar along the edge, or One UI's floating one. */
@Composable
private fun TabBar(top: Boolean, tabs: @Composable RowScope.() -> Unit) {
    val insets = WindowInsets.systemBars.only(WindowInsetsSides.Horizontal + if (top) WindowInsetsSides.Top else WindowInsetsSides.Bottom)
    if (LocalTheme.current != Theme.ONE_UI) return NavigationBar(windowInsets = insets, content = tabs)
    Surface(
        Modifier.fillMaxWidth().windowInsetsPadding(insets).padding(start = 12.dp, end = 12.dp, top = 6.dp, bottom = if (top) 6.dp else 10.dp),
        shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainer, shadowElevation = 3.dp,
    ) { NavigationBar(Modifier.padding(horizontal = 12.dp), containerColor = Color.Transparent, windowInsets = WindowInsets(0), content = tabs) }
}

@Composable
fun MacroApp(vm: AppViewModel) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(vm) {
        // The newest message replaces the one showing, so an Undo always belongs to the last action.
        vm.notices.collectLatest { n ->
            val r = snackbar.showSnackbar(n.text, n.action, duration = if (n.action != null) SnackbarDuration.Long else SnackbarDuration.Short)
            if (r == SnackbarResult.ActionPerformed) n.onAction()
        }
    }
    fun launch(vararg intents: Intent) {
        for (i in intents) try { context.startActivity(i); return } catch (_: ActivityNotFoundException) {}
    }
    // Android doesn't let an app open anything from the background; the button then says Install.
    LaunchedEffect(vm) { vm.installers.collect { if (MainActivity.visible) launch(it) } }
    LaunchedEffect(vm) { vm.opens.collect { launch(it) } }
    val screen = vm.screen
    val permissions = rememberLauncherForActivityResult(PermissionController.createRequestPermissionResultContract()) { vm.permissionsAnswered(it) }
    val scanner = rememberLauncherForActivityResult(ScanContract()) { r ->
        val s = vm.screen
        if (r.contents != null && s is Screen.Search) vm.scanned(r.contents, s.meal, s.into)
    }
    val fontPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let(vm::addFont) }
    var saving by remember { mutableStateOf<TrainingFile?>(null) }
    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri -> saving?.let { f -> uri?.let { vm.exportTo(it, f) } }; saving = null }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let(vm::openImport) }
    var picking by rememberSaveable { mutableStateOf(Picture.PHOTO) }
    // Android's own picker only hands over the picture that was chosen, so it needs no permission.
    val picturePicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { it?.let { uri -> vm.setPicture(picking, uri) } }
    val pickPicture = { p: Picture -> picking = p; try { picturePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) } catch (_: ActivityNotFoundException) { vm.noFilePicker() } }
    // Kept here so that coming back to the profile doesn't start at the top.
    val youList = rememberLazyListState()
    val askNotify = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { vm.checkNotifications() }
    fun allowNotifications() { if (Build.VERSION.SDK_INT >= 33 && !vm.notificationsAllowed) askNotify.launch(Manifest.permission.POST_NOTIFICATIONS) }
    // On the very first page, back leaves the app; the setup is still there next time.
    BackHandler(enabled = screen != Screen.Dashboard && !(screen is Screen.Setup && vm.stack.size == 1)) { vm.back() }

    // These screens keep their main button at the bottom; messages must not cover it.
    val bottomButton = screen is Screen.Amount || screen is Screen.LogMeal || screen is Screen.EditFood || screen is Screen.QuickAdd || screen is Screen.NewExercise || screen is Screen.EditExercise || screen == Screen.MyExercises || screen is Screen.EditSession || screen is Screen.EditCard || screen == Screen.Customize || screen is Screen.Setup || screen is Screen.EditWeight || screen == Screen.Scale || (screen is Screen.Session && vm.rest != null)

    val askScale = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r ->
        // After two refusals Android no longer asks, but its settings still work.
        if (r.values.all { it }) vm.startScale() else launch(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)))
    }
    val turnOn = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { vm.startScale() }

    // Five labels only fit side by side if they don't grow without limit.
    val tabDensity = LocalDensity.current.let { Density(it.density, it.fontScale.coerceAtMost(1f)) }

    val tabs = vm.prefs.collectAsStateWithLifecycle().value.look.tabs
    val drawer = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val bar: @Composable () -> Unit = {
        // It slides in when coming back to a tab, and makes room at once when leaving one.
        val side = if (tabs == TabPlace.TOP) -1 else 1
        AnimatedVisibility(screen.isTab, enter = slideInVertically { side * it / 2 } + fadeIn(), exit = ExitTransition.None) {
            // It comes in where the page before had its main button, so the second half of a double tap mustn't land on it.
            Box(Modifier.untouchable(transition.isRunning)) { CompositionLocalProvider(LocalDensity provides tabDensity) { TabBar(tabs == TabPlace.TOP) {
                TABS.forEach { t -> NavigationBarItem(screen == t.screen, { vm.openTab(t.screen) }, { t.icon() }, label = { FitText(t.label) }) }
            } } }
        }
    }

    vm.prefs.collectAsStateWithLifecycle().value.let { AppBackground(it.look, it.me) }
    AnimatedVisibility(screen == Screen.You, enter = fadeIn(), exit = fadeOut()) { ProfileBackground(vm.prefs.collectAsStateWithLifecycle().value.me) }
    ModalNavigationDrawer(
        // The page stays the same one when the tabs move, so nothing on it is lost.
        drawerContent = {
            if (tabs != TabPlace.MENU) return@ModalNavigationDrawer Spacer(Modifier.width(DrawerDefaults.MaximumDrawerWidth))
            ModalDrawerSheet(Modifier.width(290.dp), drawerContainerColor = MaterialTheme.colorScheme.surfaceContainer) {
                Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 16.dp)) {
                    Text("RepMacro", Modifier.padding(start = 16.dp, bottom = 16.dp, top = 8.dp), style = MaterialTheme.typography.headlineSmall)
                    TABS.forEach { t ->
                        NavigationDrawerItem({ Text(t.label) }, screen == t.screen, { scope.launch { drawer.close() }; vm.openTab(t.screen) }, icon = { t.icon() })
                    }
                }
            }
        },
        // Only the button opens it, because sliding goes from tab to tab. Once open it can be slid away.
        drawerState = drawer, gesturesEnabled = drawer.isOpen,
    ) { Scaffold(
        containerColor = Color.Transparent, contentColor = MaterialTheme.colorScheme.onBackground,
        snackbarHost = { SnackbarHost(snackbar, Modifier.padding(bottom = if (bottomButton) 80.dp else 0.dp)) },
        topBar = {
            if (tabs == TabPlace.TOP) bar()
            else if (tabs == TabPlace.MENU && screen.isTab) Row(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top)).padding(horizontal = 8.dp)) {
                IconButton({ scope.launch { drawer.open() } }) { Icon(Icons.Filled.Menu, "Open menu") }
            }
        },
        bottomBar = { if (tabs == TabPlace.BOTTOM) bar() },
    ) { pad ->
        val prefs by vm.prefs.collectAsStateWithLifecycle()
        val date by vm.date.collectAsStateWithLifecycle()
        val entries by vm.entries.collectAsStateWithLifecycle()
        val year by vm.year.collectAsStateWithLifecycle()
        val workouts by vm.workouts.collectAsStateWithLifecycle()
        val routines by vm.routines.collectAsStateWithLifecycle()
        val ownExercises by vm.ownExercises.collectAsStateWithLifecycle()
        val records by vm.records.collectAsStateWithLifecycle()
        val weighIns by vm.weighIns.collectAsStateWithLifecycle()
        val badges by vm.badges.collectAsStateWithLifecycle()
        val editInfo = { vm.open(Screen.Setup(listOf(SetupStep.ABOUT, SetupStep.AIM, SetupStep.GOALS))) }
        val remindWeekly = { vm.remindWeekly(); allowNotifications() }
        val update by vm.update.collectAsStateWithLifecycle()
        // Fresh form state for every screen that gets opened.
        LaunchedEffect(vm.stack.size, screen) { vm.arrived() }
        AnimatedContent(
            Page(vm.stack.size, screen),
            Modifier.fillMaxSize().slideBetween(screen.isTab, { vm.screen.neighbour(it) != null }) { by -> vm.screen.neighbour(by)?.let(vm::openTab) },
            { between(initialState, targetState) }, label = "page") { page ->
            // Asked of the navigation itself, because the animation only finds out a frame later.
            val leaving = page != Page(vm.stack.size, vm.screen)
            val screen = page.screen
            // The bars come and go with the page, which must not move the one on its way out.
            val room = remember { arrayOf(pad) }
            if (!leaving) room[0] = pad
            Box(Modifier.fillMaxSize().padding(room[0]).consumeWindowInsets(room[0]).gone(leaving)) {
                when (screen) {
                    Screen.Diary -> DiaryScreen(
                        date, entries, prefs, vm.activity, workouts.orEmpty().cardioKcal(date), vm::setDate, vm::startSearch,
                        { vm.open(Screen.Amount(Food(info = it.info), it.meal, it)) }, vm::copyFromYesterday, vm::saveAsMeal,
                    )
                    Screen.Dashboard -> {
                        // Wait for both, so the cards don't flash empty first.
                        if (year != null && workouts != null) DashboardScreen(
                            year!!, workouts!!, prefs, vm.steps, vm.burnedToday,
                            DashActions(
                                onOpen = { m ->
                                    when (m.widget) {
                                        Widget.MUSCLES -> vm.open(Screen.Muscles())
                                        Widget.CALORIES, Widget.MACROS -> vm.open(Screen.Calories())
                                        Widget.PROTEIN -> vm.open(Screen.Calories(Nutrient.PROTEIN))
                                        Widget.FAT -> vm.open(Screen.Calories(Nutrient.FAT))
                                        Widget.CARBS -> vm.open(Screen.Calories(Nutrient.CARBS))
                                        Widget.TODAY, Widget.WEEK -> { vm.setDate(LocalDate.now()); vm.openTab(Screen.Diary) }
                                        Widget.FOOD_HABIT -> vm.openTab(Screen.Diary)
                                        Widget.VOLUME, Widget.WORKOUT_HABIT -> vm.openTab(Screen.Workout)
                                        Widget.LAST_WORKOUT -> workouts?.firstOrNull { it.session.endedAt != null }?.let { vm.open(Screen.Session(it.session.id)) } ?: vm.openTab(Screen.Workout)
                                        Widget.STEPS -> vm.openTab(Screen.Settings)
                                        Widget.ACTIONS, Widget.HEADING -> {}
                                    }
                                },
                                onLogFood = { vm.setDate(LocalDate.now()); vm.startSearch(it) },
                                onWorkout = {
                                    // With own workouts to choose from, the choice comes first.
                                    if (!routines.isNullOrEmpty() && workouts!!.none { it.session.endedAt == null }) vm.openTab(Screen.Workout)
                                    else { if (prefs.restSeconds > 0 || prefs.liveWorkout) allowNotifications(); vm.startWorkout() }
                                },
                            ),
                            onAssistant = vm::openAssistant, onReminders = { vm.open(Screen.Reminders) }, onCustomize = { vm.open(Screen.Customize) },
                            news = { update.found?.takeIf { !update.later }?.let { UpdatePanel(it, update, vm::getUpdate, vm::updateLater, Modifier.padding(bottom = 12.dp)) } },
                        )
                    }
                    is Screen.Calories -> {
                        var nutrient by rememberSaveable { mutableStateOf(screen.nutrient) }
                        var range by rememberSaveable { mutableStateOf(Range.WEEK) }
                        CaloriesScreen(nutrient, { nutrient = it }, range, { range = it }, year, prefs.goals, { vm.setDate(it); vm.openTab(Screen.Diary) }, vm::back)
                    }
                    Screen.Customize -> CustomizeScreen(prefs.modules, vm::setModules, { vm.open(Screen.EditCard(it.id)) }, { vm.open(Screen.AddCard) }, vm::resetModules, vm::back)
                    Screen.AddCard -> AddCardScreen(vm::addModule, vm::back)
                    is Screen.EditCard -> prefs.modules.find { it.id == screen.id }?.let { m ->
                        val data = remember(year, workouts, prefs, vm.steps, vm.burnedToday) {
                            DashData(year.orEmpty(), workouts.orEmpty(), prefs, vm.steps, vm.burnedToday, LocalDate.now())
                        }
                        EditCardScreen(m, data, { new -> vm.setModules(prefs.modules.map { if (it.id == new.id) new else it }) }, { vm.removeModule(m) }, vm::back)
                    }
                    Screen.Units -> UnitsScreen(prefs.measures, vm::setMeasures, vm::back)
                    Screen.Appearance -> AppearanceScreen(
                        prefs.look, prefs.me, vm::setLook, { pickPicture(Picture.WALL) },
                        // Many file managers don't know what a font is, so every file can be picked and is checked afterwards.
                        onAddFont = { try { fontPicker.launch(arrayOf("*/*")) } catch (_: ActivityNotFoundException) { vm.noFilePicker() } }, vm::removeFont, vm::back,
                    )
                    is Screen.Setup -> SetupScreen(
                        prefs, screen.steps, canSkip = remember { !prefs.setupDone }, healthAvailable = vm.healthStatus == HealthStatus.READY, healthOn = Health.WRITE in vm.granted,
                        vm::setMeasures, vm::setProfile, vm::setGoals, vm::setLook, { pickPicture(Picture.WALL) },
                        onReminder = { r, p -> vm.setReminder(r, p); if (p.on) allowNotifications() }, onWeighDay = vm::setWeighDay,
                        onConnect = { permissions.launch(Health.PERMISSIONS) }, onDone = vm::finishSetup, onBack = vm::back,
                    )
                    Screen.Reminders -> RemindersScreen(
                        prefs, vm.notificationsAllowed, { vm.setLiveWorkout(it); if (it) allowNotifications() }, { r, p -> vm.setReminder(r, p); if (p.on) allowNotifications() }, vm::setTrainingDays, vm::setWeighDay,
                        // Settings work even after Android stops showing the permission question.
                        onAllow = { launch(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)) },
                        onLive = {
                            launch(
                                Intent("android.settings.APP_NOTIFICATION_PROMOTION_SETTINGS").putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName),
                                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName),
                            )
                        },
                        onBack = vm::back,
                    )
                    Screen.Workout -> WorkoutScreen(
                        workouts, records, prefs.pounds,
                        routines, onStartRoutine = { if (prefs.restSeconds > 0 || prefs.liveWorkout) allowNotifications(); vm.startRoutine(it) },
                        onEditRoutine = { vm.open(Screen.EditRoutine(it.routine.id)) }, onNewRoutine = { vm.newRoutine() },
                        onStart = { if (prefs.restSeconds > 0 || prefs.liveWorkout) allowNotifications(); vm.startWorkout() },
                        onOpen = { vm.open(Screen.Session(it.session.id)) }, onRepeat = vm::startWorkout, onTransfer = vm::openTransfer, onMuscles = { vm.open(Screen.Muscles()) },
                        ownExercises = ownExercises, onExercises = { vm.open(Screen.MyExercises) },
                    )
                    is Screen.Muscles -> MusclesScreen(workouts, screen.lastSession, records, badges, prefs.pounds, vm::back)
                    is Screen.Session -> workouts?.find { it.session.id == screen.id }?.let { w ->
                        SessionScreen(
                            w, workouts!!, records, badges, prefs.pounds, vm.rest, vm::saveSet, vm::addSet, vm::addWarmUp, vm::removeSet,
                            onAddExercise = { vm.openPicker(screen.id) }, onMove = { e, by -> vm.moveExercise(w, e, by) }, onRemoveExercise = vm::removeExercise,
                            onEdit = { vm.open(Screen.EditSession(w.session)) }, onFinish = { vm.finishWorkout(w) }, onDelete = { vm.deleteWorkout(w) }, onRest = vm::changeRest, onBack = vm::back,
                        )
                    }
                    is Screen.EditRoutine -> routines?.find { it.routine.id == screen.id }?.let { r ->
                        RoutineScreen(
                            r, { vm.nameRoutine(screen.id, it) }, onAdd = { vm.openPicker(screen.id, routine = true) }, vm::changeSets, vm::changeWarmUps, vm::moveInRoutine, vm::removeFromRoutine,
                            onDelete = { vm.removeRoutine(screen.id) }, onBack = vm::back,
                        )
                    }
                    Screen.You -> YouScreen(
                        prefs, remember(weighIns, workouts, records, badges, year) { ProfileData(weighIns ?: return@remember null, workouts ?: return@remember null, records ?: return@remember null, badges ?: return@remember null, year ?: return@remember null) },
                        ProfileActions(
                            onEditProfile = { vm.open(Screen.EditProfile) }, onInfo = editInfo, onWeight = { vm.open(Screen.Weight) }, onAddWeight = { vm.open(Screen.EditWeight()) },
                            onScale = { vm.open(Screen.Scale) }, onRecords = { vm.open(Screen.Records) }, onBadges = { vm.open(Screen.Badges(it)) }, onPin = { id -> vm.setMe { it.togglePin(id) } }, onOpen = { vm.open(Screen.Session(it)) }, onRemind = remindWeekly,
                        ),
                        youList,
                    )
                    Screen.EditProfile -> EditProfileScreen(prefs.me, vm::setMe, pickPicture, { vm.open(Screen.Badges()) }, editInfo, vm::back)
                    is Screen.Badges -> BadgesScreen(badges, prefs.me, screen.group, { id -> vm.setMe { it.togglePin(id) } }, vm::back)
                    Screen.Weight -> WeightScreen(weighIns, prefs, { vm.open(Screen.EditWeight()) }, { vm.open(Screen.Scale) }, { vm.open(Screen.EditWeight(it)) }, editInfo, remindWeekly, vm::back)
                    is Screen.EditWeight -> WeighInScreen(screen.weighIn, weighIns?.firstOrNull()?.kg, prefs.measures, vm::saveWeighIn, vm::removeWeighIn, vm::back)
                    Screen.Records -> RecordsScreen(records, prefs.pounds, vm::back)
                    Screen.Scale -> {
                        val scale by vm.scale.collectAsStateWithLifecycle()
                        ScaleScreen(
                            scale, prefs.profile, prefs.measures, vm::startScale, vm::stopScale, onAllow = { askScale.launch(ScaleReader.NEEDED.toTypedArray()) },
                            onSettings = { p ->
                                val i = Intent(if (p == ScaleProblem.OFF) BluetoothAdapter.ACTION_REQUEST_ENABLE else Settings.ACTION_LOCATION_SOURCE_SETTINGS)
                                try { turnOn.launch(i) } catch (_: ActivityNotFoundException) { launch(Intent(Settings.ACTION_SETTINGS)) }
                            },
                            vm::saveWeighIn, vm::keepWeighIn, onProfile = { vm.open(Screen.Setup(listOf(SetupStep.ABOUT))) }, onBack = vm::back,
                        )
                    }
                    Screen.Updates -> UpdatesScreen(vm.appVersion, update, prefs.autoUpdate, vm::setAutoUpdate, { vm.checkForUpdate(asked = true) }, vm::getUpdate, vm::back)
                    Screen.Assistant -> {
                        val models by vm.chat.models.state.collectAsStateWithLifecycle()
                        val ready = remember(models.ready, vm.chat.hasKey, prefs.helper) { vm.chat.ready(prefs.helper) }
                        AssistantScreen(
                        vm.chat.turns, vm.chat.writing, vm.chat.asking, vm.chat.problem, prefs.helper, ready, prefs.measures,
                        vm.chat::ask, vm.chat::stop, vm.chat::again, vm.chat::allow, vm::takeProposal, vm.chat::clear, onSetup = { vm.open(Screen.AssistantSetup) }, onBack = vm::back,
                        )
                    }
                    Screen.AssistantSetup -> {
                        val models by vm.chat.models.state.collectAsStateWithLifecycle()
                        AssistantSetupScreen(
                            prefs, vm.chat.hasKey, vm.chat.checkingKey, vm.chat.keyProblem, models, vm.chat.models.supported, vm.chat.models::fits,
                            vm::setHelper, vm::connectGemini, vm.chat::removeKey, vm::setShareWithGemini, vm::getModel, vm.chat.models::cancel, vm.chat::removeModel,
                            onKeyPage = { launch(Intent(Intent.ACTION_VIEW, Uri.parse(Gemini.KEY_PAGE))) }, onBack = vm::back,
                        )
                    }
                    Screen.Transfer -> TransferScreen(
                        vm.mineToExport, vm.toImport,
                        onSave = { f -> saving = f; try { exporter.launch(exportName()) } catch (_: ActivityNotFoundException) { saving = null; vm.noFilePicker() } }, onShare = vm::share,
                        onPick = { try { importer.launch(arrayOf("*/*")) } catch (_: ActivityNotFoundException) { vm.noFilePicker() } },
                        onImport = vm::import, onForget = vm::forgetImport, onBack = vm::back,
                    )
                    Screen.Credits -> CreditsScreen(vm::back)
                    is Screen.EditSession -> EditSessionScreen(screen.session, vm::back, vm::editSession)
                    is Screen.PickExercise -> ExercisePicker(
                        vm.exerciseQuery, vm.exerciseGroup, vm.exerciseCardio, vm.exercises, { vm.findExercises(q = it) }, { g, cardio -> vm.findExercises(g = g, cardio = cardio) },
                        onPick = { vm.addExercise(screen.id, screen.routine, it) }, onCreate = { vm.open(Screen.NewExercise(screen.id, screen.routine, vm.exerciseQuery)) },
                        onForget = vm::forgetExercise, onBack = vm::back,
                    )
                    is Screen.NewExercise -> NewExerciseScreen(screen.name, vm.exerciseCardio, null, "Save and add", { vm.createExercise(screen.id, screen.routine, it) }, vm::back)
                    Screen.MyExercises -> MyExercisesScreen(ownExercises, { vm.open(Screen.EditExercise(it)) }, { vm.open(Screen.EditExercise()) }, vm::forgetExercise, vm::back)
                    is Screen.EditExercise -> NewExerciseScreen("", false, screen.exercise, "Save", vm::saveExercise, vm::back)
                    Screen.Settings -> SettingsScreen(
                        prefs, vm.healthStatus, vm.granted, vm.syncProblem, vm::setGoals,
                        onConnect = { permissions.launch(Health.PERMISSIONS) },
                        onInstall = {
                            val pkg = "com.google.android.apps.healthdata"
                            launch(
                                Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$pkg")),
                                Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=$pkg")),
                            )
                        },
                        onManage = { launch(HealthConnectClient.getHealthConnectManageDataIntent(context)) },
                        vm::setHealthSync, vm::setAddBurned, vm::setAddCardio, vm::setStepGoal, vm::resendAll, vm::setRestSeconds, { vm.open(Screen.Reminders) },
                        onPlan = { vm.open(Screen.Setup(listOf(SetupStep.ABOUT, SetupStep.AIM, SetupStep.GOALS))) },
                        onUnits = { vm.open(Screen.Units) }, onAppearance = { vm.open(Screen.Appearance) }, onDashboard = { vm.open(Screen.Customize) },
                        onSetup = { vm.open(Screen.Setup()) }, onCredits = { vm.open(Screen.Credits) }, updates = updateLine(vm.appVersion, update), onUpdates = { vm.open(Screen.Updates) }, onTransfer = vm::openTransfer, onAssistant = vm::openAssistant,
                    )
                    is Screen.Search -> {
                        val recent by vm.recent.collectAsStateWithLifecycle()
                        val meals by vm.myMeals.collectAsStateWithLifecycle()
                        val into = screen.into
                        SearchScreen(
                            screen.meal, into != null, vm.query, recent, vm.mine, vm.generic, vm.online, vm.lookingUp, vm::type, vm::searchOnline,
                            onScan = {
                                scanner.launch(
                                    ScanOptions().setDesiredBarcodeFormats(ScanOptions.PRODUCT_CODE_TYPES)
                                        .setPrompt("Point the camera at the barcode").setBeepEnabled(false).setOrientationLocked(false)
                                )
                            },
                            onFood = { vm.pick(it, screen.meal, into) }, onInfo = { vm.pick(it, screen.meal, into) },
                            onCreate = { vm.open(Screen.EditFood(null, screen.meal, into = into)) }, onQuickAdd = { vm.open(Screen.QuickAdd(screen.meal, into)) },
                            meals = meals, onMeal = { vm.open(Screen.LogMeal(it.meal.id, screen.meal)) }, onLogMeal = { vm.logMeal(it, 1.0, screen.meal) }, onNewMeal = { vm.newMeal(screen.meal) },
                            onBack = vm::back,
                        )
                    }
                    is Screen.EditMeal -> remember(screen.id) { vm.watchMeal(screen.id) }.collectAsStateWithLifecycle(null).value?.let { m ->
                        SavedMealScreen(
                            m, { vm.nameMeal(screen.id, it) }, { vm.startSearch(screen.meal, screen.id) },
                            onItem = { vm.open(Screen.Amount(Food(info = it.info, lastAmount = it.amount, lastUnit = it.unit), screen.meal, into = screen.id, item = it)) },
                            onRemoveItem = { vm.removeFromMeal(it) }, onServings = { vm.changeServings(screen.id, it) }, onDelete = { vm.removeMeal(screen.id) }, onBack = vm::back,
                        )
                    }
                    is Screen.LogMeal -> remember(screen.id) { vm.watchMeal(screen.id) }.collectAsStateWithLifecycle(null).value?.let { m ->
                        LogMealScreen(m, screen.meal, { now, n, meal -> vm.logMeal(now, n, meal) }, { vm.open(Screen.EditMeal(screen.id, screen.meal)) }, { vm.removeMeal(screen.id) }, vm::back)
                    }
                    is Screen.Amount -> AmountScreen(
                        screen.food, screen.meal, screen.entry, screen.into != null, screen.item != null,
                        onSave = { food, amount, unit, meal ->
                            when {
                                screen.entry != null -> vm.saveEntry(screen.entry, amount, unit, meal)
                                screen.item != null -> vm.measure(screen.item, amount, unit)
                                screen.into != null -> vm.addToMeal(screen.into, food, amount, unit)
                                else -> vm.log(food, amount, unit, meal)
                            }
                        },
                        onDelete = { screen.entry?.let(vm::delete); screen.item?.let(vm::removeFromMeal) },
                        onStar = vm::toggleStar, onCorrect = { vm.open(Screen.EditFood(it, screen.meal, into = screen.into)) }, onForget = vm::forget, onBack = vm::back,
                    )
                    is Screen.EditFood -> EditFoodScreen(screen.food, screen.barcode, { vm.saveFood(it, screen.meal, screen.into) }, vm::back)
                    is Screen.QuickAdd -> QuickAddScreen(
                        screen.meal, screen.into != null,
                        { food, unit, meal -> if (screen.into != null) vm.addToMeal(screen.into, food, 1.0, unit) else vm.log(food, 1.0, unit, meal) }, vm::back,
                    )
                }
            }
        }
    } }
    // Last, so that back closes the menu before it does anything else.
    BackHandler(drawer.isOpen) { scope.launch { drawer.close() } }
}
