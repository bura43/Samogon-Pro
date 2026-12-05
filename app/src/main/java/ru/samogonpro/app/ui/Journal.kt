package ru.samogonpro.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale
import ru.samogonpro.app.data.Settings
import ru.samogonpro.app.domain.*

@Composable
fun JournalPage(projects: List<Project>, go: (String) -> Unit) = Screen {
    var query by rememberSaveable { mutableStateOf("") }
    var status by rememberSaveable { mutableStateOf("") }
    Heading("Партии", "Измерения, этапы и расходы по каждому проекту")
    Actions {
        Button({ go("project/new") }) { Text("Новая партия") }
        OutlinedButton({ go("recipes") }) { Text("Рецепты") }
        OutlinedButton({ go("calendar") }) { Text("Календарь") }
    }
    Entry("Поиск по партиям", query, { query = it })
    Choice("Статус", status, listOf("") + Status.entries.map { it.name }, { key ->
        Status.entries.find { it.name == key }?.label ?: "Все статусы"
    }) { status = it }
    val shown = projects.filter {
        (status.isBlank() || status == it.status.name) &&
            listOf(it.title, it.batch, it.material, it.notes).any { field -> field.contains(query.trim(), true) }
    }
    if (shown.isEmpty()) Empty(if (projects.isEmpty()) "Создайте первую партию, чтобы начать вести записи." else "Партии не найдены.")
    shown.forEach { project ->
        ActionRow(project.title, listOf(project.batch.takeIf(String::isNotBlank), project.status.label, dateLabel(project.created))
            .filterNotNull().joinToString(" · ")) { go("project/${project.id}") }
    }
}

@Composable
fun CalendarPage(projects: List<Project>, go: (String) -> Unit) = Screen {
    val calendar = projects.filter { it.reminder != null && it.status != Status.ARCHIVED }.sortedBy { it.reminder }
    var past by rememberSaveable { mutableStateOf(false) }
    var monthKey by rememberSaveable { mutableStateOf(YearMonth.now().toString()) }
    var selectedDay by rememberSaveable { mutableIntStateOf(0) }
    val month = YearMonth.parse(monthKey)
    val days = calendar.filter { YearMonth.from(localDateTime(checkNotNull(it.reminder))) == month }
        .filter { past || checkNotNull(it.reminder) >= now() }
        .groupBy { localDateTime(checkNotNull(it.reminder)).dayOfMonth }
    Heading("События партий")
    Panel {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            TextButton({ monthKey = month.minusMonths(1).toString(); selectedDay = 0 }) { Text("‹", style = MaterialTheme.typography.titleLarge) }
            Text(month.format(DateTimeFormatter.ofPattern("LLLL yyyy", Locale.forLanguageTag("ru-RU"))),
                style = MaterialTheme.typography.titleMedium)
            TextButton({ monthKey = month.plusMonths(1).toString(); selectedDay = 0 }) { Text("›", style = MaterialTheme.typography.titleLarge) }
        }
        Row(Modifier.fillMaxWidth()) {
            listOf("Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс").forEach { label ->
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { Muted(label) }
            }
        }
        val first = month.atDay(1).dayOfWeek.value - 1
        val rows = (first + month.lengthOfMonth() + 6) / 7
        repeat(rows) { week ->
            Row(Modifier.fillMaxWidth()) {
                repeat(7) { dayOfWeek ->
                    val day = week * 7 + dayOfWeek - first + 1
                    val inMonth = day in 1..month.lengthOfMonth()
                    val selected = selectedDay == day && inMonth
                    val colors = MaterialTheme.colorScheme
                    Box(
                        Modifier.weight(1f).height(42.dp).clip(RoundedCornerShape(10.dp))
                            .background(if (selected) colors.primaryContainer else colors.surfaceContainer)
                            .clickable(enabled = inMonth) { selectedDay = if (selected) 0 else day },
                        contentAlignment = Alignment.Center
                    ) {
                        if (inMonth) Text(day.toString(), color = if (day in days) colors.primary else colors.onSurface,
                            style = if (day in days) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium)
                        if (day in days) Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 3.dp).size(4.dp)
                            .clip(RoundedCornerShape(2.dp)).background(colors.primary))
                    }
                }
            }
        }
    }
    Toggle("Включить прошедшие события", past) { past = it }
    val shown = if (selectedDay == 0) days.values.flatten() else days[selectedDay].orEmpty()
    if (selectedDay != 0) TextButton({ selectedDay = 0 }) { Text("Показать весь месяц") }
    if (shown.isEmpty()) Empty("В выбранном периоде событий нет. Дату можно задать в карточке партии.")
    shown.groupBy { dateLabel(checkNotNull(it.reminder)) }.forEach { (day, items) ->
        Section(day)
        items.forEach {
            val time = dateLabel(checkNotNull(it.reminder), true).substringAfter(' ')
            ActionRow(it.reminderText.ifBlank { it.title }, "$time · ${it.title}") { go("project/${it.id}") }
        }
    }
}

@Composable
fun ProjectPage(
    state: MutableState<Project>, existing: Boolean, linked: List<History>, tariffs: List<Tariff>, settings: Settings,
    model: AppModel, go: (String) -> Unit, back: () -> Unit
) = Screen {
    var draft by state
    val initial = draft
    val form = rememberForm(mapOf("title" to initial.title, "batch" to initial.batch, "material" to initial.material,
        "planned" to numeric(initial.plannedLiters), "output" to numeric(initial.outputLiters), "strength" to numeric(initial.strength),
        "days" to numeric(initial.fermentationDays), "rating" to numeric(initial.rating), "notes" to initial.notes, "event" to initial.reminderText))
    var statusName by rememberSaveable { mutableStateOf(initial.status.name) }
    var created by rememberSaveable { mutableLongStateOf(initial.created) }
    var reminder by rememberSaveable { mutableStateOf(initial.reminder) }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var error by rememberSaveable { mutableStateOf("") }
    var delete by rememberSaveable { mutableStateOf(false) }
    val tabs = listOf("Партия", "Дневник", "Этапы", "Затраты")

    fun read(): Project {
        val status = Status.valueOf(statusName)
        return draft.copy(
            title = form.required("title", "Название партии"),
            batch = form.text("batch"), material = form.text("material"), status = status, created = created,
            plannedLiters = form.number("planned", "Плановый объём"), outputLiters = form.number("output", "Итоговый объём"),
            strength = form.number("strength", "Итоговая крепость", max = 100.0), fermentationDays = form.number("days", "Длительность брожения"),
            rating = form.rating(), notes = form.text("notes"), reminder = reminder, reminderText = form.text("event"),
            completed = when (status) {
                Status.DONE -> initial.completed ?: now()
                Status.ARCHIVED -> initial.completed
                else -> null
            }
        )
    }

    Heading(if (existing) initial.title else "Новая партия")
    Actions {
        tabs.forEachIndexed { index, label -> FilterChip(tab == index, { tab = index }, { Text(label) }) }
    }
    when (tab) {
        0 -> {
            FormField(form, "title", "Название партии")
            FormField(form, "batch", "Номер партии")
            FormField(form, "material", "Тип сырья")
            Choice("Статус", Status.valueOf(statusName), Status.entries, { it.label }) { statusName = it.name }
            DateControl("Дата создания", created, { if (it != null) created = it })
            FormField(form, "planned", "Плановый объём", "л", number = true)
            FormField(form, "output", "Итоговый объём", "л", number = true)
            FormField(form, "strength", "Итоговая крепость при 20 °C", "% об.", number = true)
            FormField(form, "days", "Длительность брожения", "дн.", number = true)
            FormField(form, "rating", "Дегустационная оценка", "из 5", number = true)
            FormField(form, "notes", "Заметки о партии", multiline = true)
            ItemsEditor("Ингредиенты", "Добавить ингредиент", draft.ingredients, { draft = draft.copy(ingredients = it) },
                { it.name to "${formatted(it.quantity, 4)} ${it.unit}" }, editor = { previous, dismiss, save, remove ->
                    IngredientEditor(previous, dismiss, save, remove)
                })
            PhotoSection(draft.photos, model) { draft = draft.copy(photos = it) }
        }
        1 -> {
            ItemsEditor("Измерения и заметки", "Добавить запись", draft.observations,
                { draft = draft.copy(observations = it) }, { observation ->
                    val values = listOfNotNull(dateLabel(observation.date, true),
                        observation.temperature?.let { "${formatted(it, 2)} °C" }, observation.gravity?.let { "${formatted(it, 4)} SG" },
                        observation.note.takeIf(String::isNotBlank))
                    observation.title to values.joinToString(" · ")
                }, limit = 250, editor = { previous, dismiss, save, remove -> ObservationEditor(previous, dismiss, save, remove) })
            Section("Событие календаря")
            FormField(form, "event", "Описание события")
            DateControl("Дата и время", reminder, { reminder = it }, withTime = true)
            Muted(if (settings.notifications) "Система может доставить напоминание позже указанного времени."
                else "Включите напоминания в настройках для получения уведомлений.")
            if (linked.isNotEmpty()) {
                Section("Расчёты партии")
                linked.forEach { ActionRow(it.title, dateLabel(it.created)) { go("calc/${it.calculatorId}/${it.id}") } }
            }
        }
        2 -> {
            Section("Перегонки")
            listOf(Status.FIRST, Status.SECOND).forEach { stage ->
                val run = draft.runs.find { it.stage == stage }
                var editing by rememberSaveable(stage) { mutableStateOf(false) }
                Panel {
                    Text(stage.label, style = MaterialTheme.typography.titleMedium)
                    if (run == null) Muted("Внесите измеренные параметры этапа.")
                    else {
                        Text("Выход ${formatted(run.outputLiters, 3)} л · баланс АС ${formatted(run.lossAlcohol, 3)} л")
                        val plan = run.plannedLiters
                        if (plan != null) Muted("План ${formatted(plan, 3)} л · отклонение ${formatted(run.outputLiters - plan, 3)} л")
                        run.fractions.forEach { Muted("${it.name} · ${formatted(it.liters, 3)} л · ${formatted(it.strength, 2)} % об.") }
                    }
                    TextButton({ editing = true }) { Text(if (run == null) "Добавить этап" else "Редактировать этап") }
                }
                if (editing) RunEditor(stage, run, { editing = false }, { next ->
                    draft = draft.copy(runs = draft.runs.filterNot { it.stage == stage } + next)
                }, if (run != null) ({ draft = draft.copy(runs = draft.runs.filterNot { it.stage == stage }) }) else null)
            }
            Muted("Крепость и учёт фракций не определяют содержание метанола и других опасных примесей.")
        }
        3 -> {
            val output = decimal(form.text("output"))
            val strength = decimal(form.text("strength"))
            val total = draft.cost.toDouble()
            Panel {
                ResultNumber("${formatted(total, 2)} ${settings.currency}", "Затраты партии")
                if (output != null && output > 0) {
                    Text("${formatted(total / output, 2)} ${settings.currency}/л готового продукта")
                    if (strength != null && strength > 0 && strength <= 100) {
                        Text("${formatted(total * 100 / (output * strength), 2)} ${settings.currency}/л АС")
                    }
                } else Muted("Укажите итоговый объём партии для расчёта себестоимости.")
            }
            ItemsEditor("Расходы", "Добавить расход", draft.expenses, { draft = draft.copy(expenses = it) }, {
                it.name to "${it.kind.label} · ${formatted(it.quantity, 4)} ${it.unit} · ${formatted(it.amount.toDouble(), 2)} ${settings.currency}"
            }, editor = { previous, dismiss, save, remove -> ExpenseEditor(previous, tariffs, settings.currency, dismiss, save, remove) })
            TextButton({ go("tariffs") }) { Text("Справочник тарифов") }
        }
    }
    if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error)
    Actions {
        Button({
            try { model.save(read(), back) } catch (failure: IllegalArgumentException) {
                error = failure.message ?: "Проверьте данные."
            }
        }) { Text("Сохранить партию") }
        if (existing) {
            OutlinedButton({
                try {
                    val source = read()
                    model.save(source.copy(id = newId(), created = now(), title = source.title.take(190) + " (копия)",
                        status = Status.PLANNED, reminder = null, completed = null), back)
                } catch (failure: IllegalArgumentException) { error = failure.message.orEmpty() }
            }) { Text("Копировать партию") }
            TextButton({ delete = true }) { Text("Удалить") }
        }
    }
    if (existing) ReportButtons(model, "partiya", selection = setOf(initial.id), json = false)
    if (delete) Confirm("Удалить партию?", "Записи о партии будут удалены. Связанные расчёты останутся в истории.", "Удалить", { delete = false }) {
        model.delete(initial, back)
    }
}

@Composable
private fun ExpenseEditor(previous: Expense?, tariffs: List<Tariff>, currency: String, dismiss: () -> Unit,
                          save: (Expense) -> Unit, remove: (() -> Unit)?) {
    val form = rememberForm(mapOf("name" to previous?.name.orEmpty(), "quantity" to numeric(previous?.quantity),
        "unit" to previous?.unit.orEmpty(), "rate" to numeric(previous?.rate)))
    var kind by rememberSaveable { mutableStateOf(previous?.kind?.name ?: CostKind.OTHER.name) }
    var date by rememberSaveable { mutableLongStateOf(previous?.date ?: now()) }
    var tariffId by rememberSaveable { mutableStateOf("") }
    EditDialog("Расход", dismiss, save, {
        Expense(form.required("name", "Наименование"), CostKind.valueOf(kind),
            checkNotNull(form.number("quantity", "Количество", required = true)), form.required("unit", "Единица"),
            checkNotNull(form.number("rate", "Цена за единицу", required = true)), date)
    }, remove) {
        if (tariffs.isNotEmpty()) Choice("Подставить тариф", tariffId, listOf("") + tariffs.map { it.id },
            { id -> tariffs.find { it.id == id }?.title ?: "Ввести вручную" }) { id ->
            tariffId = id
            tariffs.find { it.id == id }?.let {
                form.fields["name"] = it.title
                form.fields["unit"] = it.unit
                form.fields["rate"] = numeric(it.rate)
                kind = it.kind.name
            }
        }
        Choice("Категория", CostKind.valueOf(kind), CostKind.entries, { it.label }) { item ->
            if (kind != item.name) {
                form.changeCostUnit(CostKind.valueOf(kind), item)
                tariffId = ""
                kind = item.name
            }
        }
        FormField(form, "name", "Наименование")
        FormField(form, "quantity", "Количество", form.text("unit"), number = true)
        FormField(form, "unit", "Единица")
        FormField(form, "rate", "Цена за единицу", form.rateUnit(currency), number = true)
        DateControl("Дата расхода", date, { if (it != null) date = it })
    }
}

@Composable
private fun RunEditor(stage: Status, previous: ProcessRun?, dismiss: () -> Unit, save: (ProcessRun) -> Unit,
                      remove: (() -> Unit)?) {
    val form = rememberForm(mapOf("input" to numeric(previous?.inputLiters), "strength" to numeric(previous?.inputStrength),
        "plan" to numeric(previous?.plannedLiters), "time" to numeric(previous?.minutes),
        "water" to numeric(previous?.coolingLiters), "energy" to numeric(previous?.electricityKwh)))
    var fractions by remember { mutableStateOf(previous?.fractions.orEmpty()) }
    EditDialog(stage.label, dismiss, { run -> save(run); dismiss() }, {
        ProcessRun(stage, checkNotNull(form.number("input", "Входной объём", min = 1e-9, required = true)),
            checkNotNull(form.number("strength", "Крепость входа", max = 100.0, required = true)),
            form.number("plan", "Плановый выход"), form.number("time", "Продолжительность"),
            form.number("water", "Расход воды"), form.number("energy", "Электричество"), fractions)
    }, remove) {
        FormField(form, "input", "Входной объём", "л", number = true)
        FormField(form, "strength", "Крепость входа", "% об.", number = true)
        FormField(form, "plan", "Плановый выход", "л", number = true)
        FormField(form, "time", "Продолжительность", "мин", number = true)
        FormField(form, "water", "Расход воды", "л", number = true)
        FormField(form, "energy", "Электричество", "кВт·ч", number = true)
        ItemsEditor("Фракции", "Добавить фракцию", fractions, { fractions = it }, {
            it.name to "${formatted(it.liters, 3)} л · ${formatted(it.strength, 2)} % об."
        }, limit = 30, editor = { old, close, commit, delete ->
            val fields = rememberForm(mapOf("name" to old?.name.orEmpty(), "output" to numeric(old?.liters), "strength" to numeric(old?.strength)))
            EditDialog("Фракция", close, commit, {
                Fraction(fields.required("name", "Название"),
                    checkNotNull(fields.number("output", "Объём", required = true)),
                    checkNotNull(fields.number("strength", "Крепость", max = 100.0, required = true)))
            }, delete) {
                FormField(fields, "name", "Название")
                FormField(fields, "output", "Объём", "л", number = true)
                FormField(fields, "strength", "Крепость", "% об.", number = true)
            }
        })
    }
}
