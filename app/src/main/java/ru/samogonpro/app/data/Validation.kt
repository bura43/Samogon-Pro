package ru.samogonpro.app.data

import ru.samogonpro.app.domain.*

internal const val MAX_PHOTOS = 4
internal const val MAX_PHOTO_BYTES = 150_000

internal fun validateCollection(records: List<Record>) {
    require(records.size <= 10_000) { "Слишком много записей в файле." }
    require(records.map { it.id }.toSet().size == records.size) { "Обнаружены повторяющиеся идентификаторы." }
    val projectIds = records.filterIsInstance<Project>().map { it.id }.toSet()
    records.forEach { record ->
        validateRecord(record)
        if (record is History) require(record.projectId == null || record.projectId in projectIds) {
            "Расчёт ссылается на отсутствующую партию."
        }
    }
}

internal fun validateRecord(record: Record) {
    require(record.id.matches(Regex("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}"))) {
        "Некорректный идентификатор записи."
    }
    requiredText(record.title)
    date(record.created)
    when (record) {
        is Project -> {
            optionalText(record.batch)
            optionalText(record.material)
            listOf(record.plannedLiters, record.outputLiters, record.fermentationDays).forEach { number(it) }
            number(record.strength, 100.0)
            rating(record.rating)
            optionalText(record.notes, 10_000)
            ingredients(record.ingredients)
            require(record.expenses.size <= 100)
            record.expenses.forEach { expense ->
                requiredText(expense.name)
                requiredText(expense.unit)
                number(expense.quantity)
                number(expense.rate)
                date(expense.date)
            }
            observations(record.observations)
            require(record.runs.size <= 2 && record.runs.map { it.stage }.distinct().size == record.runs.size)
            record.runs.forEach { run ->
                require(run.stage == Status.FIRST || run.stage == Status.SECOND)
                require(run.inputLiters > 0.0)
                listOf(run.inputLiters, run.plannedLiters, run.minutes, run.coolingLiters, run.electricityKwh).forEach { number(it) }
                number(run.inputStrength, 100.0)
                require(run.fractions.size <= 30)
                run.fractions.forEach { fraction ->
                    requiredText(fraction.name)
                    number(fraction.liters)
                    number(fraction.strength, 100.0)
                }
            }
            photos(record.photos)
            record.reminder?.let(::date)
            optionalText(record.reminderText, 256)
            record.completed?.let(::date)
        }
        is Recipe -> {
            optionalText(record.category)
            number(record.liters)
            require(record.liters == null || record.liters > 0)
            optionalText(record.notes, 10_000)
            rating(record.rating)
            ingredients(record.ingredients)
            photos(record.photos)
        }
        is Equipment -> {
            listOf(record.type, record.maker, record.model).forEach { optionalText(it) }
            listOf(record.liters, record.watts, record.price).forEach { number(it) }
            record.purchased?.let(::date)
            optionalText(record.specs, 10_000)
            optionalText(record.notes, 10_000)
            observations(record.service)
            photos(record.photos)
        }
        is Tariff -> {
            requiredText(record.unit)
            number(record.rate)
        }
        is History -> {
            val calculator = Catalog.all.find { it.id == record.calculatorId }
            require(record.calculatorId.length <= 80 && record.inputs.size in 1..20 && record.inputs.all { decimal(it) != null }) {
                "Некорректные параметры сохранённого расчёта."
            }
            if (calculator != null) require(calculator.evaluate(record.inputs) is Evaluation.Success) {
                "Сохранённые параметры вне диапазона калькулятора."
            }
        }
    }
}

private fun date(value: Long) {
    require(value in 0L..4_102_444_799_999L) { "Дата должна находиться между 1970 и 2099 годом." }
}

private fun number(value: Double?, max: Double = 1e9) {
    require(value == null || value.isFinite() && value in 0.0..max) { "Числовое значение вне допустимого диапазона." }
}
private fun rating(value: Int?) { require(value == null || value in 1..5) { "Оценка должна быть от 1 до 5." } }
private fun requiredText(value: String) {
    require(value.isNotBlank()) { "Заполните обязательные поля." }
    optionalText(value)
}
private fun optionalText(value: String, max: Int = 200) {
    require(value.length <= max) { "Текст превышает $max символов." }
}

private fun ingredients(values: List<Ingredient>) {
    require(values.size <= 100)
    values.forEach {
        requiredText(it.name)
        requiredText(it.unit)
        number(it.quantity)
    }
}

private fun observations(values: List<Observation>) {
    require(values.size <= 250)
    values.forEach {
        requiredText(it.title)
        date(it.date)
        require(it.temperature == null || it.temperature in -273.15..1000.0)
        number(it.gravity, 3.0)
        optionalText(it.note, 2000)
    }
}

private fun photos(values: List<String>) {
    require(values.size <= MAX_PHOTOS)
    values.forEach {
        require(it.length <= MAX_PHOTO_BYTES * 4 / 3 + 4) { "Изображение превышает допустимый размер." }
        val bytes = java.util.Base64.getDecoder().decode(it)
        require(bytes.size in 4..MAX_PHOTO_BYTES && bytes[0] == 0xff.toByte() && bytes[1] == 0xd8.toByte()) {
            "Изображение в копии повреждено."
        }
    }
}
