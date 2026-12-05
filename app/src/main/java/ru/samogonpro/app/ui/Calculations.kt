package ru.samogonpro.app.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import ru.samogonpro.app.data.*
import ru.samogonpro.app.domain.*

private val popular = listOf("dilute", "mix", "absolute", "alcoholometer")

@Composable
fun Dashboard(settings: Settings, projects: List<Project>, history: List<History>, go: (String) -> Unit) = Screen {
    val active = projects.filter { it.status !in listOf(Status.DONE, Status.ARCHIVED) }
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp))
            .background(androidx.compose.ui.graphics.Brush.horizontalGradient(listOf(colors.primaryContainer, colors.secondaryContainer)))
            .padding(21.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("Партии и расчёты", style = MaterialTheme.typography.headlineMedium, color = colors.onPrimaryContainer)
        Text("Ведите измерения, рецепты и затраты в одном месте.", color = colors.onPrimaryContainer,
            style = MaterialTheme.typography.bodyMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button({ go("project/new") }) { Text("Новая партия") }
            TextButton({ go("search") }) { Text("Поиск", color = colors.onPrimaryContainer) }
        }
    }
    settings.widgets.filterNot { it in settings.hidden }.forEach { widget ->
        Section(widget.label)
        when (widget) {
            Widget.QUICK -> {
                val tools = popular.mapNotNull { id -> Catalog.all.find { it.id == id } }
                tools.chunked(2).forEach { group ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        group.forEach { tool ->
                            FilledTonalButton({ go("calc/${tool.id}") }, Modifier.weight(1f).heightIn(min = 54.dp),
                                shape = RoundedCornerShape(14.dp)) { Text(tool.title) }
                        }
                    }
                }
            }
            Widget.FAVORITES -> {
                val tools = Catalog.all.filter { it.id in settings.favorites }
                if (tools.isEmpty()) Empty("Отметьте звёздочкой часто используемый калькулятор.")
                tools.forEach { ActionRow(it.title) { go("calc/${it.id}") } }
            }
            Widget.PROJECTS -> {
                if (active.isEmpty()) Empty("Активных партий пока нет.")
                active.take(3).forEach { ActionRow(it.title, it.status.label) { go("project/${it.id}") } }
            }
            Widget.HISTORY -> {
                if (history.isEmpty()) Empty("Сохранённые расчёты появятся здесь.")
                history.take(3).forEach { ActionRow(it.title, dateLabel(it.created)) { go("calc/${it.calculatorId}/${it.id}") } }
                if (history.isNotEmpty()) TextButton({ go("history") }) { Text("Вся история") }
            }
            Widget.JOURNAL -> {
                val entries = projects.flatMap { project -> project.observations.map { project to it } }.sortedByDescending { it.second.date }
                if (entries.isEmpty()) Empty("Добавьте измерение или заметку в карточке партии.")
                entries.take(3).forEach { (project, entry) ->
                    ActionRow(entry.title, "${project.title} · ${dateLabel(entry.date)}") { go("project/${project.id}") }
                }
            }
            Widget.TOTALS -> {
                val cost = projects.sumOf { it.cost.toDouble() }
                val withOutput = projects.filter { (it.outputLiters ?: 0.0) > 0 }
                val volume = withOutput.sumOf { it.outputLiters ?: 0.0 }
                Panel {
                    Text("Расходы по всем партиям")
                    ResultNumber("${formatted(cost, 2)} ${settings.currency}", "Всего")
                    if (volume > 0) Muted("${formatted(withOutput.sumOf { it.cost.toDouble() } / volume, 2)} ${settings.currency}/л по партиям с выходом")
                    else Muted("Себестоимость появится после внесения итогового объёма.")
                }
            }
        }
    }
    TextButton({ go("widgets") }) { Text("Настроить карточки") }
}

@Composable
fun CatalogPage(settings: Settings, go: (String) -> Unit) = Screen {
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf("") }
    val categories = listOf("Все", "Избранное") + Category.entries.map { it.label }
    val list = Catalog.all.filter { tool ->
        tool.matches(query) && when (filter) {
            "", "Все" -> true
            "Избранное" -> tool.id in settings.favorites
            else -> tool.category.label == filter
        }
    }
    Entry("Найти калькулятор", query, { query = it })
    Choice("Категория", filter.ifEmpty { "Все" }, categories, { it }) { filter = it }
    TextButton({ go("history") }) { Text("История вычислений") }
    if (list.isEmpty()) Empty("Калькуляторы не найдены.")
    list.groupBy { it.category }.forEach { (category, calculators) ->
        Section(category.label)
        calculators.forEach {
            ActionRow(it.title, if (it.id in settings.favorites) "В избранном" else "") { go("calc/${it.id}") }
        }
    }
}

private fun Calculator.matches(query: String) = query.trim().let { term ->
    title.contains(term, true) || category.label.contains(term, true) || fields.any { it.label.contains(term, true) }
}

@Composable
fun SearchPage(records: List<Record>, go: (String) -> Unit) = Screen {
    var query by rememberSaveable { mutableStateOf("") }
    Entry("Калькулятор, партия, рецепт или раздел", query, { query = it })
    val shortCuts = listOf(
        "История вычислений" to "history", "Книга рецептов" to "recipes", "Календарь событий" to "calendar",
        "Каталог оборудования" to "equipment", "Тарифы и цены" to "tariffs", "Справочник и безопасность" to "reference",
        "Резервные копии и экспорт" to "backup", "Настройка карточек главного экрана" to "widgets"
    ).filter { it.first.contains(query.trim(), true) }
    shortCuts.forEach { (title, route) -> ActionRow(title) { go(route) } }
    if (query.isBlank()) return@Screen
    val terms = query.trim()
    val matched = records.filter {
        when (it) {
            is Project -> listOf(it.title, it.batch, it.material, it.notes).any { value -> value.contains(terms, true) }
            is Recipe -> it.title.contains(terms, true) || it.ingredients.any { i -> i.name.contains(terms, true) }
            else -> it.title.contains(terms, true)
        }
    }
    val tools = Catalog.all.filter { it.matches(terms) }
    if (matched.isEmpty() && tools.isEmpty() && shortCuts.isEmpty()) Empty("Совпадений нет.")
    tools.forEach { ActionRow(it.title, it.category.label) { go("calc/${it.id}") } }
    matched.forEach { record ->
        val (route, label) = when (record) {
            is Project -> "project/${record.id}" to "Партия"
            is Recipe -> "recipe/${record.id}" to "Рецепт"
            is Equipment -> "gear/${record.id}" to "Оборудование"
            is Tariff -> "tariff/${record.id}" to "Тариф"
            is History -> "calc/${record.calculatorId}/${record.id}" to "Расчёт"
        }
        ActionRow(record.title, label) { go(route) }
    }
}

private data class DisplayUnit(val symbol: String, val factor: Double = 1.0)

private fun unit(symbol: String, system: String, currency: String): DisplayUnit = when {
    symbol.contains("вал.") -> DisplayUnit(symbol.replace("вал.", currency))
    system == "small" && symbol == "л" -> DisplayUnit("мл", 1000.0)
    system == "small" && symbol == "кг" -> DisplayUnit("г", 1000.0)
    system == "small" && symbol == "см" -> DisplayUnit("мм", 10.0)
    else -> DisplayUnit(symbol)
}

@Composable
fun CalculatorPage(calculator: Calculator, previous: History?, projects: List<Project>, settings: Settings, model: AppModel,
                   repeat: Boolean = false, changeCalculator: (String) -> Unit) = Screen {
    val context = LocalContext.current
    val switchable = calculator.fields.map { it.unit }.distinct().filter { unit(it, "small", settings.currency).factor != 1.0 }
    val supported = switchable.isNotEmpty() && calculator.id !in listOf("volume-units", "mass-units")
    var units by rememberSaveable { mutableStateOf(if (supported) settings.units else "base") }
    var raw by rememberSaveable {
        mutableStateOf(calculator.fields.mapIndexed { index, field ->
            val initial = previous?.inputs?.getOrNull(index).orEmpty()
            val scale = unit(field.unit, units, settings.currency).factor
            if (scale == 1.0) initial else decimal(initial)?.let { plain(it * scale) }.orEmpty()
        })
    }
    var projectId by rememberSaveable { mutableStateOf(previous?.projectId.orEmpty()) }
    var editingId by rememberSaveable { mutableStateOf(if (repeat) "" else previous?.id.orEmpty()) }
    var savedId by rememberSaveable { mutableStateOf(editingId) }
    var formula by rememberSaveable { mutableStateOf(false) }
    val inputs = calculator.fields.mapIndexed { index, field ->
        val scale = unit(field.unit, units, settings.currency).factor
        val text = raw[index]
        if (scale == 1.0) text else decimal(text)?.let { plain(it / scale) } ?: text
    }
    val result = remember(inputs, calculator.id) { calculator.evaluate(inputs) }
    val favorite = calculator.id in settings.favorites

    Heading(calculator.title, calculator.category.label)
    val hydroModes = mapOf("hydromodule" to "Пропорцию 1 : M", "hydromodule-water" to "Объём воды", "hydromodule-mass" to "Массу сырья")
    if (calculator.id in hydroModes) {
        Choice("Что рассчитать", calculator.id, hydroModes.keys.toList(), { hydroModes.getValue(it) }) {
            if (it != calculator.id) changeCalculator(it)
        }
        Muted("Первое число — 1 кг сырья, второе — литры добавленной воды.")
    }
    Actions {
        FilterChip(favorite, { model.setting { toggleFavorite(calculator.id) } }, {
            Text(if (favorite) "В избранном" else "В избранное")
        }, leadingIcon = { Icon(Icons.Default.Star, null, Modifier.size(17.dp)) })
        if (previous != null && !repeat) AssistChip({ model.save(previous.copy(favorite = !previous.favorite)) }, {
            Text(if (previous.favorite) "Убрать закладку" else "Закладка расчёта")
        })
    }
    if (supported) {
        Choice("Единицы ввода", units, listOf("base", "small"), { system -> switchable.joinToString(", ") { unit(it, system, settings.currency).symbol } }) { pick ->
            raw = raw.mapIndexed { index, text ->
                val symbol = calculator.fields[index].unit
                val oldFactor = unit(symbol, units, settings.currency).factor
                val newFactor = unit(symbol, pick, settings.currency).factor
                if (oldFactor == newFactor) text else decimal(text)?.let { plain(it / oldFactor * newFactor) } ?: text
            }
            units = pick
        }
    }
    calculator.fields.forEachIndexed { index, field ->
        if (calculator.id in hydroModes && field.unit == "л/кг") {
            Muted("Пропорции для сахарной браги")
            Actions {
                for (m in 3..5) {
                    FilterChip(decimal(raw[index]) == m.toDouble(), {
                        raw = raw.toMutableList().apply { set(index, m.toString()) }
                    }, { Text("1 : $m") })
                }
            }
            val strengthHint = when (decimal(raw[index])) {
                3.0 -> "Ориентир для сахара — около 15 % об. Понадобятся дрожжи с подходящей спиртоустойчивостью."
                4.0 -> "Ориентир для сахара — около 12 % об."
                5.0 -> "Ориентир для сахара — около 10 % об."
                else -> null
            }
            if (strengthHint != null) Muted("$strengthHint Фактическая крепость зависит от полноты сбраживания.")
        }
        Entry(field.label, raw[index], {
            raw = raw.mapIndexed { i, value -> if (i == index) it.take(32) else value }
        }, numeric = true, unit = unit(field.unit, units, settings.currency).symbol, signed = field.min < 0,
            invalid = (result as? Evaluation.Invalid)?.field == index)
    }
    when (result) {
        Evaluation.Incomplete -> Empty("Заполните поля, чтобы увидеть результат.")
        is Evaluation.Invalid -> Panel {
            val message = result.field?.let { index ->
                val field = calculator.fields[index]
                val display = unit(field.unit, units, settings.currency)
                field.rangeMessage(display.symbol, display.factor)
            } ?: result.message
            Text(message, color = MaterialTheme.colorScheme.error)
        }
        is Evaluation.Success -> {
            fun value(quantity: Quantity): String {
                val display = unit(quantity.unit, if (supported) units else "base", settings.currency)
                val digits = if (display.symbol == "SG") settings.precision.coerceAtLeast(3) else settings.precision
                return quantity.display(formatted(quantity.value * display.factor, digits), display.symbol)
            }
            Panel(Modifier.testTag("calculation_result")) {
                result.quantities.firstOrNull()?.let { ResultNumber(value(it), it.label) }
                result.quantities.drop(1).forEach {
                    HorizontalDivider()
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Muted(it.label, Modifier.weight(1f))
                        Text(value(it), style = MaterialTheme.typography.titleMedium)
                    }
                }
            }
            if (projects.isNotEmpty()) {
                val options = listOf("") + projects.map { it.id }
                Choice("Привязать к партии", projectId.takeIf { it in options }.orEmpty(), options,
                    { id -> projects.find { it.id == id }?.title ?: "Без партии" }) { projectId = it }
            }
            val text = buildString {
                appendLine(calculator.title)
                calculator.fields.zip(raw).forEach { (field, input) ->
                    appendLine("${field.label} — $input ${unit(field.unit, units, settings.currency).symbol}".trimEnd())
                }
                result.quantities.forEach { appendLine("${it.label} — ${value(it)}") }
                append(calculator.limitation)
            }
            Actions {
                Button({
                    val history = previous?.takeIf { it.id == editingId } ?: History(
                        id = editingId.ifEmpty { newId() }, title = calculator.title, calculatorId = calculator.id, inputs = inputs
                    )
                    editingId = history.id
                    model.save(history.copy(inputs = inputs, projectId = projectId.takeIf { id -> projects.any { it.id == id } })) {
                        savedId = history.id
                    }
                    // The stable id also makes a retry update the same record.
                }) { Text("Сохранить") }
                OutlinedButton({
                    context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText(calculator.title, text))
                }) { Text("Копировать") }
                OutlinedButton({
                    val intent = Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, text) }
                    context.startActivity(Intent.createChooser(intent, "Поделиться расчётом"))
                }) { Text("Поделиться") }
            }
        }
    }
    if (savedId.isNotBlank()) {
        Muted("Экспорт сохранённого расчёта")
        ReportButtons(model, "raschet-${calculator.id}", selection = setOf(savedId), json = false)
    }
    Actions {
        TextButton({ raw = calculator.fields.map { "" } }) { Text("Сбросить") }
        TextButton({ formula = !formula }) { Text(if (formula) "Скрыть формулу" else "Формула и источник") }
    }
    AnimatedVisibility(formula) {
        Panel {
            Text(calculator.formula, style = MaterialTheme.typography.titleMedium)
            Muted(calculator.source)
        }
    }
    Muted(calculator.limitation)
}

@Composable
fun HistoryPage(history: List<History>, projects: List<Project>, model: AppModel, settings: Settings, go: (String) -> Unit) = Screen {
    var favorites by rememberSaveable { mutableStateOf(false) }
    var deleteId by rememberSaveable { mutableStateOf("") }
    var clear by rememberSaveable { mutableStateOf(false) }
    Toggle("Только закладки", favorites) { favorites = it }
    val shown = history.filter { !favorites || it.favorite }
    if (shown.isEmpty()) Empty("Расчёты появятся после сохранения.")
    if (history.isNotEmpty()) {
        ReportButtons(model, "raschety", selection = shown.map { it.id }.toSet(), json = false)
        TextButton({ clear = true }) { Text("Очистить историю") }
    }
    shown.forEach { saved ->
        val tool = Catalog.all.find { it.id == saved.calculatorId }
        val result = tool?.evaluate(saved.inputs) as? Evaluation.Success
        Panel {
            Text(saved.title, style = MaterialTheme.typography.titleMedium)
            Muted(listOfNotNull(dateLabel(saved.created, true), projects.find { it.id == saved.projectId }?.title).joinToString(" · "))
            result?.quantities?.firstOrNull()?.let {
                val number = formatted(it.value, if (it.unit == "SG") settings.precision.coerceAtLeast(3) else settings.precision)
                Text("${it.label} — ${it.display(number, it.unit.replace("вал.", settings.currency))}")
            }
            Actions {
                if (tool != null) {
                    TextButton({ go("calc/${tool.id}/${saved.id}") }) { Text("Править") }
                    TextButton({ go("calc/${tool.id}/${saved.id}/repeat") }) { Text("Повторить") }
                }
                TextButton({ model.save(saved.copy(favorite = !saved.favorite)) }) {
                    Text(if (saved.favorite) "Снять закладку" else "В закладки")
                }
                TextButton({ deleteId = saved.id }) { Text("Удалить") }
            }
        }
    }
    val target = shown.find { it.id == deleteId }
    if (target != null) Confirm("Удалить расчёт?", target.title, "Удалить", { deleteId = "" }) { model.delete(target) }
    if (clear) Confirm("Очистить историю?", "Будут удалены все сохранённые расчёты, включая закладки.", "Очистить", { clear = false }) { model.clearHistory() }
}
