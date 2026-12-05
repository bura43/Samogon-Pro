package ru.samogonpro.app.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import androidx.exifinterface.media.ExifInterface
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.ByteArrayOutputStream
import java.io.OutputStream
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Base64
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import ru.samogonpro.app.domain.*

enum class ExportFormat(val mime: String, val extension: String) {
    JSON("application/json", "json"), CSV("text/csv", "csv"), PDF("application/pdf", "pdf")
}

class Files @Inject constructor(@ApplicationContext context: Context) {
    private val resolver = context.contentResolver

    suspend fun read(uri: Uri, recipes: Boolean): List<Record> = withContext(Dispatchers.IO) {
        resolver.openInputStream(uri)?.use { Backup.decode(it, recipes) } ?: error("Файл недоступен.")
    }

    suspend fun write(uri: Uri, records: List<Record>, format: ExportFormat, currency: String, recipes: Boolean) =
        withContext(Dispatchers.IO) {
            val json = if (format == ExportFormat.JSON) Backup.encode(records, recipes) else null
            resolver.openOutputStream(uri, "wt")?.use { output ->
                when (format) {
                    ExportFormat.JSON -> output.write(checkNotNull(json))
                    ExportFormat.CSV -> csv(output, records, currency)
                    ExportFormat.PDF -> pdf(output, records, currency)
                }
            } ?: error("Файл недоступен для записи.")
        }

    suspend fun photo(uri: Uri): String = withContext(Dispatchers.IO) {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
        require(options.outWidth > 0 && options.outHeight > 0) { "Формат изображения не поддерживается." }
        val maxSide = maxOf(options.outWidth, options.outHeight)
        options.inJustDecodeBounds = false
        options.inSampleSize = 1
        while (maxSide / options.inSampleSize > 1000) options.inSampleSize *= 2
        val image = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
            ?: error("Изображение недоступно.")
        val orientation = runCatching {
            resolver.openInputStream(uri)?.use {
                ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
            }
        }.getOrNull()
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.setScale(-1f, 1f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.setRotate(180f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.setScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> { matrix.setRotate(90f); matrix.postScale(-1f, 1f) }
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.setRotate(90f)
            ExifInterface.ORIENTATION_TRANSVERSE -> { matrix.setRotate(270f); matrix.postScale(-1f, 1f) }
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.setRotate(270f)
        }
        val normalized = if (matrix.isIdentity) image else Bitmap.createBitmap(image, 0, 0, image.width, image.height, matrix, true)
        val output = ByteArrayOutputStream()
        try {
            for (quality in 85 downTo 35 step 10) {
                output.reset()
                check(normalized.compress(Bitmap.CompressFormat.JPEG, quality, output))
                if (output.size() <= MAX_PHOTO_BYTES) return@withContext Base64.getEncoder().encodeToString(output.toByteArray())
            }
            error("Выберите фотографию меньшего размера.")
        } finally {
            if (normalized !== image) normalized.recycle()
            image.recycle()
        }
    }

    private fun csv(output: OutputStream, records: List<Record>, currency: String) {
        val writer = output.bufferedWriter(Charsets.UTF_8)
        writer.append('\uFEFF')
        writer.appendLine("Тип;Название;Дата;Показатель;Значение;Единица")
        records.forEach { record ->
            details(record, currency).ifEmpty { listOf(Detail("Запись", "")) }.forEach { detail ->
                writer.appendLine(listOf(kind(record), record.title, date(record.created), detail.label, detail.value, detail.unit)
                    .joinToString(";") { cell(it) })
            }
        }
        writer.flush()
    }

    private fun cell(value: String): String {
        val first = value.trimStart().firstOrNull()
        val printable = if ((first != null && first in "=+-@" && value.toDoubleOrNull() == null) ||
            value.firstOrNull() in listOf('\t', '\r', '\n')) "'$value" else value
        return "\"" + printable.replace("\"", "\"\"") + "\""
    }

    private fun pdf(output: OutputStream, records: List<Record>, currency: String) {
        val doc = PdfDocument()
        try {
            var pageNumber = 1
            var page = doc.startPage(PdfDocument.PageInfo.Builder(595, 842, pageNumber).create())
            var y = 48f
            val paint = TextPaint().apply { color = Color.rgb(37, 29, 28); isAntiAlias = true }
            fun canvas(): Canvas = page.canvas
            fun write(text: String, size: Float = 11f, bold: Boolean = false) {
                paint.textSize = size
                paint.typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, 499).setAlignment(Layout.Alignment.ALIGN_NORMAL).build()
                for (index in 0 until layout.lineCount) {
                    val lineHeight = (layout.getLineBottom(index) - layout.getLineTop(index)).toFloat()
                    if (y + lineHeight > 794f) {
                        doc.finishPage(page)
                        page = doc.startPage(PdfDocument.PageInfo.Builder(595, 842, ++pageNumber).create())
                        y = 48f
                    }
                    val line = text.substring(layout.getLineStart(index), layout.getLineEnd(index)).trimEnd()
                    canvas().drawText(line, 48f, y - paint.ascent(), paint)
                    y += lineHeight
                }
                y += 5f
            }
            write("Самогон PRO", 23f, true)
            write("Отчёт · ${date(now())}")
            if (records.isEmpty()) write("Записей пока нет.")
            records.forEach { record ->
                y += 10
                write("${kind(record)} · ${record.title}", 14f, true)
                write(date(record.created))
                details(record, currency).forEach { write("${it.label} — ${it.value} ${it.unit}".trim()) }
            }
            doc.finishPage(page)
            doc.writeTo(output)
        } finally {
            doc.close()
        }
    }

    private data class Detail(val label: String, val value: String, val unit: String = "")

    private fun details(record: Record, currency: String): List<Detail> = buildList {
        fun text(label: String, value: String) { if (value.isNotBlank()) add(Detail(label, value)) }
        fun number(label: String, value: Number?, unit: String = "") {
            if (value != null) add(Detail(label, if (value is Double) plain(value) else value.toString(), unit))
        }
        fun ingredients(values: List<Ingredient>) {
            values.forEach { number("Ингредиент · ${it.name}", it.quantity, it.unit) }
        }
        fun observations(values: List<Observation>) {
            values.forEach { entry ->
                text(entry.title, listOf(date(entry.date), entry.note).filter(String::isNotBlank).joinToString(" · "))
                number("Температура", entry.temperature, "°C")
                number("Плотность", entry.gravity, "SG")
            }
        }
        when (record) {
            is Project -> {
                text("Номер партии", record.batch)
                text("Сырьё", record.material)
                text("Статус", record.status.label)
                number("Плановый объём", record.plannedLiters, "л")
                number("Итоговый объём", record.outputLiters, "л")
                number("Крепость", record.strength, "% об.")
                number("Брожение", record.fermentationDays, "дн.")
                number("Дегустационная оценка", record.rating, "/ 5")
                number("Расходы", record.cost, currency)
                number("Цена литра", record.costLiter, "$currency/л")
                number("Цена литра АС", record.costAbsolute, "$currency/л АС")
                ingredients(record.ingredients)
                record.expenses.forEach { number("${it.kind.label} · ${it.name}", it.amount, currency) }
                observations(record.observations)
                record.runs.forEach { run ->
                    number("${run.stage.label} · вход", run.inputLiters, "л")
                    number("Крепость входа", run.inputStrength, "% об.")
                    number("Длительность", run.minutes, "мин")
                    number("Охлаждение", run.coolingLiters, "л")
                    number("Электричество", run.electricityKwh, "кВт·ч")
                    run.fractions.forEach {
                        number("${it.name} · объём", it.liters, "л")
                        number("${it.name} · крепость", it.strength, "% об.")
                    }
                }
                record.reminder?.let { text("Событие", "${date(it)} ${record.reminderText}".trim()) }
                text("Заметки", record.notes)
            }
            is Recipe -> {
                text("Категория", record.category)
                number("Выход", record.liters, "л")
                number("Оценка", record.rating, "/ 5")
                ingredients(record.ingredients)
                text("Заметки", record.notes)
            }
            is Equipment -> {
                text("Тип", record.type)
                text("Производитель", record.maker)
                text("Модель", record.model)
                number("Объём", record.liters, "л")
                number("Мощность", record.watts, "Вт")
                number("Стоимость", record.price, currency)
                record.purchased?.let { text("Покупка", date(it)) }
                text("Характеристики", record.specs)
                text("Заметки", record.notes)
                observations(record.service)
            }
            is Tariff -> {
                text("Категория", record.kind.label)
                number("Тариф", record.rate, "$currency/${record.unit}")
            }
            is History -> {
                val calculator = Catalog.all.find { it.id == record.calculatorId }
                calculator?.fields?.zip(record.inputs)?.forEach { (field, value) -> add(Detail(field.label, value, field.unit)) }
                if (calculator == null) text("Входные значения", record.inputs.joinToString(" · "))
                val result = calculator?.evaluate(record.inputs) as? Evaluation.Success
                result?.quantities?.forEach {
                    if (it.ratio) text(it.label, it.display(plain(it.value).replace('.', ',')))
                    else number(it.label, it.value, it.unit.replace("вал.", currency))
                }
                record.projectId?.let { text("Код проекта", it) }
            }
        }
    }

    private fun kind(record: Record): String = when (record) {
        is Project -> "Партия"
        is Recipe -> "Рецепт"
        is Equipment -> "Оборудование"
        is Tariff -> "Тариф"
        is History -> "Расчёт"
    }

    private fun date(value: Long): String = Instant.ofEpochMilli(value).atZone(ZoneId.systemDefault())
        .format(DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm"))
}
