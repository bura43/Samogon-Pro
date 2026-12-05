package ru.samogonpro.app.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import ru.samogonpro.app.data.*
import ru.samogonpro.app.domain.*

@Composable
fun SettingsPage(settings: Settings, model: AppModel, go: (String) -> Unit) = Screen {
    val context = LocalContext.current
    var permissionDenied by rememberSaveable { mutableStateOf(false) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        permissionDenied = !it
        if (it) model.notifySetting(true)
    }
    Section("Оформление и измерения")
    val themes = mapOf("system" to "Системная", "light" to "Светлая", "dark" to "Тёмная")
    Choice("Тема", settings.theme, themes.keys.toList(), { themes[it] ?: it }) { model.setting { setTheme(it) } }
    if (Build.VERSION.SDK_INT >= 31) Toggle("Динамические цвета Android", settings.dynamic) { model.setting { setDynamic(it) } }
    Choice("Единицы калькуляторов", settings.units, listOf("base", "small"),
        { if (it == "base") "Литры, килограммы, сантиметры" else "Миллилитры, граммы, миллиметры" }) {
        model.setting { setUnits(it) }
    }
    Choice("Знаков после запятой", settings.precision, (0..6).toList(), Int::toString) { model.setting { setPrecision(it) } }
    Muted("Для SG сохраняется минимум три знака после запятой.")
    val currencies = mapOf("₽" to "Рубль · ₽", "₸" to "Тенге · ₸", "Br" to "Белорусский рубль · Br", "€" to "Евро · €", "$" to "Доллар · $")
    Choice("Валюта учёта", settings.currency, currencies.keys.toList(), { currencies[it] ?: it }) { model.setting { setCurrency(it) } }
    Muted("Валюта задаёт обозначение для всего журнала. Суммы вводятся в одной валюте.")

    Section("Напоминания")
    Toggle("Уведомления событий", settings.notifications) { enabled ->
        permissionDenied = false
        if (enabled && Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            permission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else model.notifySetting(enabled)
    }
    if (permissionDenied) Muted("Android не выдал доступ. Его можно включить в системных настройках приложения.")

    Section("Журнал и данные")
    listOf("Карточки главного экрана" to "widgets", "История вычислений" to "history", "Рецепты" to "recipes",
        "Тарифы и цены" to "tariffs", "Оборудование" to "equipment", "Резервные копии и экспорт" to "backup",
        "Справочник и безопасность" to "reference").forEach { (title, route) -> ActionRow(title) { go(route) } }

    Section("О приложении")
    ActionRow("Самогон PRO 1.0.4", "Список изменений") { go("changelog") }
    ActionRow("Политика конфиденциальности") { go("privacy") }
}

@Composable
fun WidgetsPage(settings: Settings, model: AppModel) = Screen {
    Heading("Карточки", "Выберите состав и порядок блоков на главной.")
    settings.widgets.forEachIndexed { index, widget ->
        Panel {
            Toggle(widget.label, widget !in settings.hidden) { model.setting { toggleWidget(widget) } }
            Actions {
                TextButton({
                    val order = settings.widgets.toMutableList()
                    java.util.Collections.swap(order, index, index - 1)
                    model.setting { setOrder(order) }
                }, enabled = index > 0) { Text("Выше") }
                TextButton({
                    val order = settings.widgets.toMutableList()
                    java.util.Collections.swap(order, index, index + 1)
                    model.setting { setOrder(order) }
                }, enabled = index < settings.widgets.lastIndex) { Text("Ниже") }
            }
        }
    }
}

@Composable
fun BackupPage(model: AppModel) = Screen {
    Heading("Сохранить или восстановить журнал")
    Panel {
        Text("Резервная копия JSON", style = MaterialTheme.typography.titleMedium)
        Muted("Содержит партии, фотографии, рецепты, оборудование, тарифы и историю вычислений. Контрольная сумма проверяется при восстановлении.")
        Muted("Настройки интерфейса и избранные калькуляторы хранятся отдельно на устройстве.")
        ReportButtons(model, "samogon-pro", csv = false, pdf = false)
        ImportButton(model)
    }
    Panel {
        Text("Отчёты", style = MaterialTheme.typography.titleMedium)
        Muted("CSV подходит для таблиц, PDF — для просмотра и печати.")
        ReportButtons(model, "samogon-pro-otchet", json = false)
    }
}

@Composable
fun ReportButtons(model: AppModel, name: String, recipes: Boolean = false, selection: Set<String>? = null,
                  json: Boolean = true, csv: Boolean = true, pdf: Boolean = true) {
    val jsonFile = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(ExportFormat.JSON.mime)) {
        if (it != null) model.export(it, ExportFormat.JSON, recipes, selection)
    }
    val csvFile = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(ExportFormat.CSV.mime)) {
        if (it != null) model.export(it, ExportFormat.CSV, recipes, selection)
    }
    val pdfFile = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(ExportFormat.PDF.mime)) {
        if (it != null) model.export(it, ExportFormat.PDF, recipes, selection)
    }
    Actions {
        if (json) OutlinedButton({ jsonFile.launch("$name.json") }) { Text("Экспорт JSON") }
        if (csv) OutlinedButton({ csvFile.launch("$name.csv") }) { Text("Экспорт CSV") }
        if (pdf) OutlinedButton({ pdfFile.launch("$name.pdf") }) { Text("Экспорт PDF") }
    }
}

@Composable
fun ImportButton(model: AppModel, recipes: Boolean = false) {
    var confirm by rememberSaveable { mutableStateOf(false) }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) {
        if (it != null) model.importFile(it, recipes)
    }
    OutlinedButton({
        if (recipes) open.launch(arrayOf("application/json", "text/plain", "application/octet-stream"))
        else confirm = true
    }) { Text(if (recipes) "Импорт рецептов" else "Восстановить из JSON") }
    if (confirm) Confirm("Заменить данные журнала?", "После проверки файла текущие записи будут целиком заменены содержимым копии.",
        "Выбрать файл", { confirm = false }) {
        open.launch(arrayOf("application/json", "text/plain", "application/octet-stream"))
    }
}

@Composable
fun PrivacyPage() = Screen {
    Heading("Конфиденциальность")
    Panel {
        Muted("Данные журнала и фотографии хранятся в закрытом хранилище приложения. В приложении нет регистрации, рекламы, аналитических SDK и сетевого доступа.")
        Muted("При экспорте вы выбираете место сохранения. При отправке через меню Android данные получает выбранное вами приложение. Файлы резервных копий содержат ваши записи и фотографии в читаемом виде.")
        Muted("Удаление приложения удаляет локальную базу и настройки. Экспортированные файлы можно удалить через файловый менеджер.")
    }
}

@Composable
fun ChangelogPage() = Screen {
    Heading("Версия 1.0.4")
    Panel { Muted("Четыре новых настойки в подборке: лимонная, кедровка, медовая перцовка и черносмородиновая.") }
    Section("Версия 1.0.3")
    Panel { Muted("Подборка настоек и наливок с фотографиями, ингредиентами и пошаговыми рецептами.") }
    Section("Версия 1.0.2")
    Panel { Muted("Гидромодуль в формате 1 : M, расчёт воды и сырья, оценка объёма сахарного сусла.") }
    Section("Версия 1.0.1")
    Panel { Muted("Исправлены единицы массы и объёма в калькуляторах, тарифах и расходах.") }
    Section("Версия 1.0.0")
    Panel {
        Muted("Офлайн-каталог расчётов, история и избранное. Дневник партий, книга рецептов, оборудование, тарифы и статистика.")
        Muted("Резервная копия JSON с проверкой целостности, отчёты CSV и PDF, темы Material 3.")
    }
}
