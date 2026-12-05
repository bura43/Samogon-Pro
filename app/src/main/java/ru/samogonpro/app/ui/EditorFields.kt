package ru.samogonpro.app.ui

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import android.view.ContextThemeWrapper
import androidx.compose.ui.unit.dp
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import ru.samogonpro.app.data.MAX_PHOTOS
import ru.samogonpro.app.domain.*

class FormValues(initial: Map<String, String>) {
    val fields = mutableStateMapOf<String, String>().apply { putAll(initial) }

    fun text(key: String): String = fields[key].orEmpty().trim()
    fun required(key: String, label: String): String =
        text(key).also { require(it.isNotEmpty()) { "Заполните поле «$label»." } }

    fun number(key: String, label: String, min: Double = 0.0, max: Double = 1e9, required: Boolean = false): Double? {
        val text = text(key)
        if (!required && text.isEmpty()) return null
        return decimal(text)?.takeIf { it in min..max }
            ?: throw IllegalArgumentException("«$label» — число от ${plain(min)} до ${plain(max)}.")
    }

    fun rating(): Int? {
        val value = text("rating")
        if (value.isBlank()) return null
        return value.toIntOrNull()?.takeIf { it in 1..5 }
            ?: throw IllegalArgumentException("Введите целую оценку от 1 до 5.")
    }
}

@Composable
fun rememberForm(initial: Map<String, String> = emptyMap()): FormValues = rememberSaveable(
    saver = androidx.compose.runtime.saveable.Saver(
        save = { form -> HashMap(form.fields) },
        restore = { FormValues(it) }
    )
) { FormValues(initial) }

fun numeric(value: Number?): String = when (value) {
    null -> ""
    is Double -> plain(value)
    else -> value.toString()
}

@Composable
fun FormField(form: FormValues, key: String, label: String, unit: String = "", number: Boolean = false,
              signed: Boolean = false, multiline: Boolean = false) {
    val limit = if (number) 32 else if (multiline) 10_000 else 200
    Entry(label, form.fields[key].orEmpty(), { form.fields[key] = it.take(limit) },
        numeric = number, unit = unit, signed = signed, multiline = multiline)
}

@Composable
fun DateControl(label: String, date: Long?, update: (Long?) -> Unit, withTime: Boolean = false) {
    val context = ContextThemeWrapper(LocalContext.current,
        if (MaterialTheme.colorScheme.background.luminance() > 0.45f)
            android.R.style.Theme_Material_Light_Dialog_Alert else android.R.style.Theme_Material_Dialog_Alert)
    Actions {
        OutlinedButton({
            val initial = localDateTime(date ?: now())
            DatePickerDialog(context, { _, year, month, day ->
                fun apply(hour: Int, minute: Int) {
                    val next = LocalDateTime.of(year, month + 1, day, hour, minute)
                    update(next.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli())
                }
                if (withTime) TimePickerDialog(context, { _, hour, min -> apply(hour, min) },
                    initial.hour, initial.minute, true).show()
                else apply(12, 0)
            }, initial.year, initial.monthValue - 1, initial.dayOfMonth).show()
        }) { Text(if (date == null) label else "$label · ${dateLabel(date, withTime)}") }
        if (date != null) TextButton({ update(null) }) { Text("Убрать дату") }
    }
}

@Composable
fun PhotoSection(items: List<String>, model: AppModel, change: (List<String>) -> Unit) {
    var pending by remember { mutableStateOf(false) }
    val current by rememberUpdatedState(items)
    val onChange by rememberUpdatedState(change)
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        pending = false
        if (uri != null) model.readPhoto(uri) { photo ->
            if (current.size < MAX_PHOTOS) onChange(current + photo)
        }
    }
    Section("Фотографии")
    items.forEachIndexed { index, encoded ->
        key(encoded, index) {
            var bitmap by remember(encoded) { mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null) }
            LaunchedEffect(encoded) {
                bitmap = withContext(Dispatchers.Default) {
                    runCatching {
                        val bytes = Base64.getDecoder().decode(encoded)
                        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
                        if (options.outWidth !in 1..1000 || options.outHeight !in 1..1000) return@runCatching null
                        options.inJustDecodeBounds = false
                        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)?.asImageBitmap()
                    }.getOrNull()
                }
            }
            Panel {
                bitmap?.let {
                    Image(it, "Фото ${index + 1}", Modifier.fillMaxWidth().heightIn(max = 250.dp),
                        contentScale = ContentScale.Fit)
                } ?: Muted("Фото ${index + 1}")
                TextButton({ change(items.filterIndexed { i, _ -> i != index }) }) { Text("Удалить фото") }
            }
        }
    }
    if (items.size < MAX_PHOTOS) OutlinedButton({ pending = true; launcher.launch(arrayOf("image/*")) }, enabled = !pending) {
        Text("Добавить фотографию")
    }
}

@Composable
fun <T> ItemsEditor(
    label: String, add: String, values: List<T>, change: (List<T>) -> Unit,
    summary: (T) -> Pair<String, String>, limit: Int = 100,
    editor: @Composable (T?, () -> Unit, (T) -> Unit, (() -> Unit)?) -> Unit
) {
    var editing by rememberSaveable { mutableIntStateOf(-2) }
    Section(label)
    values.forEachIndexed { index, item ->
        val (title, detail) = summary(item)
        ActionRow(title, detail) { editing = index }
    }
    if (values.size < limit) OutlinedButton({ editing = -1 }) { Text(add) }
    if (editing != -2) {
        val index = editing
        editor(values.getOrNull(index), { editing = -2 }, { item ->
            change(if (index == -1) values + item else values.mapIndexed { i, old -> if (i == index) item else old })
            editing = -2
        }, if (index >= 0) ({ change(values.filterIndexed { i, _ -> i != index }) }) else null)
    }
}

@Composable
fun <T> EditDialog(
    title: String, dismiss: () -> Unit, save: (T) -> Unit, parse: () -> T,
    remove: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit
) {
    var error by rememberSaveable { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = dismiss, title = { Text(title) },
        text = {
            Column(Modifier.fillMaxWidth().heightIn(max = 480.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                content()
                if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error)
            }
        },
        confirmButton = {
            TextButton({
                try { save(parse()) } catch (failure: IllegalArgumentException) {
                    error = failure.message ?: "Проверьте поля формы."
                }
            }) { Text("Применить") }
        },
        dismissButton = {
            if (remove != null) TextButton({ remove(); dismiss() }) { Text("Удалить") }
            TextButton(dismiss) { Text("Отмена") }
        }
    )
}

internal fun FormValues.changeCostUnit(previous: CostKind, next: CostKind) {
    if (text("unit").isEmpty() || text("unit") == previous.defaultUnit) fields["unit"] = next.defaultUnit
}

internal fun FormValues.rateUnit(currency: String) = text("unit").let { if (it.isBlank()) currency else "$currency/$it" }

@Composable
fun IngredientEditor(previous: Ingredient?, dismiss: () -> Unit, save: (Ingredient) -> Unit, remove: (() -> Unit)?) {
    val form = rememberForm(mapOf("name" to previous?.name.orEmpty(), "amount" to numeric(previous?.quantity), "unit" to previous?.unit.orEmpty()))
    EditDialog("Ингредиент", dismiss, save, {
        Ingredient(form.required("name", "Название"), checkNotNull(form.number("amount", "Количество", required = true)), form.required("unit", "Единица"))
    }, remove) {
        FormField(form, "name", "Название")
        FormField(form, "amount", "Количество", form.text("unit"), number = true)
        FormField(form, "unit", "Единица (кг, г, л и др.)")
    }
}

@Composable
fun ObservationEditor(previous: Observation?, dismiss: () -> Unit, save: (Observation) -> Unit, remove: (() -> Unit)?,
                      measurement: Boolean = true) {
    val form = rememberForm(mapOf("name" to previous?.title.orEmpty(), "temp" to numeric(previous?.temperature),
        "sg" to numeric(previous?.gravity), "notes" to previous?.note.orEmpty()))
    var date by rememberSaveable { mutableStateOf(previous?.date ?: now()) }
    EditDialog(if (measurement) "Запись дневника" else "Обслуживание", dismiss, save, {
        Observation(form.required("name", "Заголовок"), date, form.number("temp", "Температура", -273.15, 1000.0),
            form.number("sg", "Плотность", 0.0, 3.0), form.text("notes").also { require(it.length <= 2000) { "Заметка превышает 2000 символов." } })
    }, remove) {
        FormField(form, "name", "Заголовок")
        DateControl("Дата", date, { date = it ?: now() }, withTime = true)
        if (measurement) {
            FormField(form, "temp", "Температура", "°C", number = true, signed = true)
            FormField(form, "sg", "Плотность", "SG", number = true)
        }
        FormField(form, "notes", "Заметка", multiline = true)
    }
}
