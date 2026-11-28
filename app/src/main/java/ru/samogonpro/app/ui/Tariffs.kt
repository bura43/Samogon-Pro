package ru.samogonpro.app.ui

import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import ru.samogonpro.app.data.Settings
import ru.samogonpro.app.domain.*

@Composable
fun TariffsPage(tariffs: List<Tariff>, settings: Settings, go: (String) -> Unit) = Screen {
    Heading("Справочник цен", "Тариф можно подставить в расход партии. Уже внесённые позиции сохраняют свою цену.")
    Button({ go("tariff/new") }) { Text("Новый тариф") }
    if (tariffs.isEmpty()) Empty("Пока нет тарифов.")
    tariffs.groupBy { it.kind }.forEach { (kind, items) ->
        Section(kind.label)
        items.forEach { ActionRow(it.title, "${formatted(it.rate, 4)} ${settings.currency}/${it.unit}") { go("tariff/${it.id}") } }
    }
}

@Composable
fun TariffEditor(initial: Tariff, existing: Boolean, settings: Settings, model: AppModel, back: () -> Unit) = Screen {
    val form = rememberForm(mapOf("title" to initial.title, "unit" to initial.unit, "rate" to if (existing) numeric(initial.rate) else ""))
    var selected by rememberSaveable { mutableStateOf(initial.kind.name) }
    var deletion by rememberSaveable { mutableStateOf(false) }
    var error by rememberSaveable { mutableStateOf("") }
    Heading(if (existing) initial.title else "Новый тариф")
    Choice("Категория", CostKind.valueOf(selected), CostKind.entries, { it.label }) { item ->
        selected = item.name
        if (form.text("unit").isEmpty()) form.fields["unit"] = when (item) {
            CostKind.ELECTRICITY -> "кВт·ч"
            CostKind.WATER, CostKind.GAS -> "м³"
            CostKind.SUGAR -> "кг"
            CostKind.YEAST -> "г"
            else -> ""
        }
    }
    FormField(form, "title", "Наименование")
    FormField(form, "unit", "Единица")
    FormField(form, "rate", "Цена за единицу", settings.currency, number = true)
    if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error)
    Actions {
        Button({
            try {
                model.save(initial.copy(title = form.required("title", "Наименование"), kind = CostKind.valueOf(selected),
                    unit = form.required("unit", "Единица"), rate = checkNotNull(form.number("rate", "Цена", required = true))), back)
            } catch (failure: IllegalArgumentException) { error = failure.message.orEmpty() }
        }) { Text("Сохранить тариф") }
        if (existing) TextButton({ deletion = true }) { Text("Удалить") }
    }
    if (deletion) Confirm("Удалить тариф?", initial.title, "Удалить", { deletion = false }) { model.delete(initial, back) }
}
