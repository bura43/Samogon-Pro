package ru.samogonpro.app.ui

import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import ru.samogonpro.app.data.Settings
import ru.samogonpro.app.domain.*

@Composable
fun EquipmentPage(equipment: List<Equipment>, go: (String) -> Unit) = Screen {
    var query by rememberSaveable { mutableStateOf("") }
    Button({ go("gear/new") }) { Text("Добавить оборудование") }
    Entry("Поиск по оборудованию", query, { query = it })
    val shown = equipment.filter { listOf(it.title, it.type, it.maker, it.model).any { field -> field.contains(query.trim(), true) } }
    if (shown.isEmpty()) Empty(if (equipment.isEmpty()) "Добавьте оборудование, чтобы вести историю обслуживания." else "Оборудование не найдено.")
    shown.forEach {
        ActionRow(it.title, listOf(it.type, it.maker, it.model).filter(String::isNotBlank).joinToString(" · ")) { go("gear/${it.id}") }
    }
}

@Composable
fun EquipmentEditor(state: MutableState<Equipment>, existing: Boolean, settings: Settings, model: AppModel, back: () -> Unit) = Screen {
    var draft by state
    val form = rememberForm(mapOf("title" to draft.title, "type" to draft.type, "maker" to draft.maker, "model" to draft.model,
        "liters" to numeric(draft.liters), "watts" to numeric(draft.watts), "price" to numeric(draft.price),
        "specs" to draft.specs, "notes" to draft.notes))
    var purchased by rememberSaveable { mutableStateOf(draft.purchased) }
    var deletion by rememberSaveable { mutableStateOf(false) }
    var error by rememberSaveable { mutableStateOf("") }

    Heading(if (existing) draft.title else "Новое оборудование")
    FormField(form, "title", "Название")
    FormField(form, "type", "Тип")
    FormField(form, "maker", "Производитель")
    FormField(form, "model", "Модель")
    FormField(form, "liters", "Объём", "л", number = true)
    FormField(form, "watts", "Мощность", "Вт", number = true)
    DateControl("Дата покупки", purchased, { purchased = it })
    FormField(form, "price", "Стоимость", settings.currency, number = true)
    FormField(form, "specs", "Характеристики", multiline = true)
    FormField(form, "notes", "Заметки", multiline = true)
    ItemsEditor("Обслуживание", "Добавить обслуживание", draft.service,
        { draft = draft.copy(service = it) }, { it.title to "${dateLabel(it.date)} · ${it.note}".trimEnd(' ', '·') },
        limit = 250, editor = { entry, dismiss, save, remove -> ObservationEditor(entry, dismiss, save, remove, measurement = false) })
    PhotoSection(draft.photos, model) { draft = draft.copy(photos = it) }
    if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error)
    Actions {
        Button({
            try {
                model.save(draft.copy(title = form.required("title", "Название"), type = form.text("type"),
                    maker = form.text("maker"), model = form.text("model"), liters = form.number("liters", "Объём"),
                    watts = form.number("watts", "Мощность"), purchased = purchased, price = form.number("price", "Стоимость"),
                    specs = form.text("specs"), notes = form.text("notes")), back)
            } catch (failure: IllegalArgumentException) { error = failure.message.orEmpty() }
        }) { Text("Сохранить оборудование") }
        if (existing) TextButton({ deletion = true }) { Text("Удалить") }
    }
    if (deletion) Confirm("Удалить оборудование?", draft.title, "Удалить", { deletion = false }) { model.delete(draft, back) }
}
