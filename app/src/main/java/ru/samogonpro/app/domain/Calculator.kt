package ru.samogonpro.app.domain

import kotlin.math.abs

enum class Category(val label: String) {
    SOLUTIONS("Спиртовые растворы"),
    FERMENTATION("Брожение и ингредиенты"),
    INSTRUMENTS("Измерения"),
    PROCESS("Учёт процесса"),
    WORKSHOP("Ёмкости и рецепты"),
    COSTS("Затраты")
}

data class Field(
    val label: String,
    val unit: String,
    val min: Double = 0.0,
    val max: Double = 1e9,
    val exclusiveMin: Boolean = false
) {
    fun rangeMessage(symbol: String = unit, factor: Double = 1.0): String {
        val bound = if (exclusiveMin) "больше" else "от"
        return "$label — введите число $bound ${plain(min * factor)} до ${plain(max * factor)} $symbol".trim()
    }

    fun accepts(value: Double) = value.isFinite() && value in min..max && (!exclusiveMin || value > min)
}

data class Quantity(val label: String, val value: Double, val unit: String, val ratio: Boolean = false) {
    fun display(number: String, symbol: String = unit) =
        if (ratio) "1 : $number" else "$number $symbol".trimEnd()
}

sealed interface Evaluation {
    data object Incomplete : Evaluation
    data class Invalid(val message: String, val field: Int? = null) : Evaluation
    data class Success(val quantities: List<Quantity>) : Evaluation
}

data class Calculator(
    val id: String,
    val title: String,
    val category: Category,
    val fields: List<Field>,
    val formula: String,
    val source: String,
    val limitation: String,
    val compute: (DoubleArray) -> List<Quantity>
) {
    fun evaluate(inputs: List<String>): Evaluation {
        if (inputs.size != fields.size) return Evaluation.Incomplete
        val values = DoubleArray(fields.size)
        var incomplete = false
        fields.forEachIndexed { index, field ->
            val input = inputs[index]
            if (input.isBlank()) {
                incomplete = true
            } else {
                val value = decimal(input)
                if (value == null || !field.accepts(value)) {
                    return Evaluation.Invalid(field.rangeMessage(), index)
                }
                values[index] = value
            }
        }
        if (incomplete) return Evaluation.Incomplete
        return try {
            val quantities = compute(values)
            if (quantities.any { !it.value.isFinite() }) Evaluation.Invalid("Проверьте диапазон исходных данных.")
            else Evaluation.Success(quantities)
        } catch (error: IllegalArgumentException) {
            Evaluation.Invalid(error.message ?: "Проверьте исходные данные.")
        }
    }
}

private val decimalPattern = Regex("[+-]?(?:[0-9]+(?:[.,][0-9]*)?|[.,][0-9]+)")

fun decimal(input: String): Double? {
    val cleaned = input.trim()
    return cleaned.takeIf { it.length <= 32 && decimalPattern.matches(it) }
        ?.replace(',', '.')?.toDoubleOrNull()?.takeIf(Double::isFinite)
}

fun plain(value: Double): String =
    java.math.BigDecimal.valueOf(if (abs(value) == 0.0) 0.0 else value).stripTrailingZeros().toPlainString()
