package ru.samogonpro.app.ui

import android.util.Base64
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import ru.samogonpro.app.domain.*

private enum class Tab(val label: String, val icon: ImageVector) {
    HOME("Главная", Icons.Default.Home),
    CALCULATORS("Калькуляторы", Icons.AutoMirrored.Filled.List),
    JOURNAL("Дневник", Icons.Default.DateRange),
    STATS("Статистика", Icons.Default.Info),
    SETTINGS("Настройки", Icons.Default.Settings)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SamogonApp(model: AppModel = viewModel()) {
    val resources = LocalContext.current.resources
    val settings by model.settings.collectAsStateWithLifecycle()
    val records by model.records.collectAsStateWithLifecycle()
    var selected by rememberSaveable { mutableStateOf(Tab.HOME.name) }
    var stack by rememberSaveable { mutableStateOf<List<String>>(emptyList()) }
    val tab = Tab.valueOf(selected)
    val route = stack.lastOrNull()
    val screens = rememberSaveableStateHolder()
    val go: (String) -> Unit = { path -> stack = stack + path }
    val back: () -> Unit = {
        route?.takeIf { it == stack.lastOrNull() }?.let { previous ->
            model.discardDraft(previous)
            screens.removeState(previous)
            stack = stack.dropLast(1)
        }
    }
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(model) { model.messages.collect { snackbar.showSnackbar(it) } }
    BackHandler(route != null, back)
    CopperTheme(settings) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { SnackbarHost(snackbar) },
            topBar = {
                TopAppBar(
                    title = { Text(if (route == null && tab == Tab.HOME) "Самогон PRO" else routeTitle(route) ?: tab.label) },
                    navigationIcon = {
                        if (route != null) {
                            IconButton(back) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Назад") }
                        }
                    },
                    actions = {
                        if (route == null) IconButton({ go("search") }) { Icon(Icons.Default.Search, "Поиск по приложению") }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
                )
            },
            bottomBar = {
                if (route == null) NavigationBar {
                    Tab.entries.forEach { item ->
                        NavigationBarItem(tab == item, { selected = item.name },
                            modifier = Modifier.semantics { contentDescription = item.label },
                            icon = { Icon(item.icon, null) },
                            label = { Text(item.label, fontSize = 9.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) })
                    }
                }
            }
        ) { padding ->
            Box(Modifier.fillMaxSize().padding(padding)) {
                val data = records
                if (data == null) {
                    CircularProgressIndicator(Modifier.align(Alignment.Center))
                } else screens.SaveableStateProvider(route ?: selected) {
                    val projects = data.filterIsInstance<Project>()
                    val history = data.filterIsInstance<History>()
                    val recipes = data.filterIsInstance<Recipe>()
                    val equipment = data.filterIsInstance<Equipment>()
                    val tariffs = data.filterIsInstance<Tariff>()
                    val segments = route.orEmpty().split('/')
                    val id = segments.getOrNull(1)
                    val record = if (id == null || id == "new") null else data.find { it.id == id }
                    when (segments.first()) {
                        "search" -> SearchPage(data, go)
                        "calc" -> {
                            val calculator = Catalog.all.find { it.id == id }
                            val previous = history.find { it.id == segments.getOrNull(2) }
                            if (calculator != null) CalculatorPage(calculator, previous, projects, settings, model, segments.getOrNull(3) == "repeat") { next ->
                                route?.let { screens.removeState(it) }
                                stack = stack.dropLast(1) + "calc/$next"
                            }
                            else Screen { Empty("Калькулятор недоступен.") }
                        }
                        "history" -> HistoryPage(history, projects, model, settings, go)
                        "recipes" -> RecipesPage(recipes, model, go)
                        "recipe-collection" -> {
                            val item = recipeCollection.find { it.id == id }
                            if (item != null) CollectionRecipePage(item, go)
                            else Screen { Empty("Рецепт недоступен.") }
                        }
                        "calendar" -> CalendarPage(projects, go)
                        "equipment" -> EquipmentPage(equipment, go)
                        "tariffs" -> TariffsPage(tariffs, settings, go)
                        "project" -> {
                            val original = record as? Project
                            val recipe = recipes.find { it.id == segments.getOrNull(2) }
                            val draft = model.draft(checkNotNull(route)) { original ?: if (recipe == null) Project(title = "") else
                                Project(title = recipe.title, material = recipe.category, plannedLiters = recipe.liters,
                                    notes = recipe.notes, ingredients = recipe.ingredients, photos = recipe.photos) }
                            val linked = history.filter { it.projectId == draft.value.id }
                            ProjectPage(draft, original != null, linked, tariffs, settings, model, go, back)
                        }
                        "recipe" -> {
                            val original = record as? Recipe
                            val template = if (id == "new") recipeCollection.find { it.id == segments.getOrNull(2) } else null
                            val draft = model.draft(checkNotNull(route)) {
                                original ?: template?.let {
                                    val photo = resources.openRawResource(it.image).use { input ->
                                        Base64.encodeToString(input.readBytes(), Base64.NO_WRAP)
                                    }
                                    it.editableCopy(photo)
                                } ?: Recipe(title = "")
                            }
                            RecipePage(draft, original != null, model, go, back)
                        }
                        "gear" -> {
                            val original = record as? Equipment
                            val draft = model.draft(checkNotNull(route)) { original ?: Equipment(title = "") }
                            EquipmentEditor(draft, original != null, settings, model, back)
                        }
                        "tariff" -> {
                            val original = record as? Tariff
                            val draft = remember { original ?: Tariff(title = "", kind = CostKind.OTHER, unit = "", rate = 0.0) }
                            TariffEditor(draft, original != null, settings, model, back)
                        }
                        "reference" -> ReferencePage(go)
                        "backup" -> BackupPage(model)
                        "widgets" -> WidgetsPage(settings, model)
                        "privacy" -> PrivacyPage()
                        "changelog" -> ChangelogPage()
                        else -> when (tab) {
                            Tab.HOME -> Dashboard(settings, projects, history, go)
                            Tab.CALCULATORS -> CatalogPage(settings, go)
                            Tab.JOURNAL -> JournalPage(projects, go)
                            Tab.STATS -> StatisticsPage(projects, settings)
                            Tab.SETTINGS -> SettingsPage(settings, model, go)
                        }
                    }
                }
            }
        }
    }
}

private fun routeTitle(route: String?): String? = when (route?.substringBefore('/')) {
    "search" -> "Поиск"
    "calc" -> "Калькулятор"
    "history" -> "История"
    "recipes", "recipe", "recipe-collection" -> "Книга рецептов"
    "calendar" -> "Календарь"
    "equipment", "gear" -> "Оборудование"
    "tariffs", "tariff" -> "Тарифы и цены"
    "project" -> "Карточка партии"
    "reference" -> "Справочник"
    "backup" -> "Резервные копии"
    "widgets" -> "Главный экран"
    "privacy" -> "Конфиденциальность"
    "changelog" -> "Список изменений"
    else -> null
}
