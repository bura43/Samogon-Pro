package ru.samogonpro.app.domain

import java.math.BigDecimal
import java.math.RoundingMode
import java.util.UUID
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

fun newId(): String = UUID.randomUUID().toString()
fun now(): Long = System.currentTimeMillis()

@Serializable
enum class Status(val label: String) {
    PLANNED("Запланирован"), PREP("Подготовка"), FERMENT("Брожение"),
    FIRST("Первая перегонка"), SECOND("Вторая перегонка"), AGE("Выдержка"),
    DONE("Завершён"), ARCHIVED("Архив")
}

@Serializable
enum class CostKind(val label: String, val defaultUnit: String = "") {
    SUGAR("Сахар", "кг"), YEAST("Дрожжи", "г"), MATERIAL("Сырьё"), WATER("Вода", "м³"), ELECTRICITY("Электричество", "кВт·ч"),
    GAS("Газ", "м³"), SUPPLIES("Расходные материалы"), DEPRECIATION("Амортизация"), OTHER("Прочее")
}

@Serializable
data class Ingredient(val name: String, val quantity: Double, val unit: String)

@Serializable
data class Expense(val name: String, val kind: CostKind, val quantity: Double, val unit: String, val rate: Double, val date: Long = now()) {
    val amount: BigDecimal get() = BigDecimal.valueOf(quantity).multiply(BigDecimal.valueOf(rate)).setScale(2, RoundingMode.HALF_UP)
}

@Serializable
data class Observation(
    val title: String,
    val date: Long = now(),
    val temperature: Double? = null,
    val gravity: Double? = null,
    val note: String = ""
)

@Serializable
data class Fraction(val name: String, val liters: Double, val strength: Double) {
    val alcohol: Double get() = liters * strength / 100
}

@Serializable
data class ProcessRun(
    val stage: Status,
    val inputLiters: Double,
    val inputStrength: Double,
    val plannedLiters: Double?,
    val minutes: Double?,
    val coolingLiters: Double?,
    val electricityKwh: Double?,
    val fractions: List<Fraction> = emptyList()
) {
    val outputLiters: Double get() = fractions.sumOf { it.liters }
    val lossAlcohol: Double get() = inputLiters * inputStrength / 100 - fractions.sumOf { it.alcohol }
}

@Serializable
sealed interface Record {
    val id: String
    val title: String
    val created: Long
}

@Serializable
@SerialName("project")
data class Project(
    override val id: String = newId(), override val title: String, override val created: Long = now(),
    val batch: String = "", val material: String = "", val status: Status = Status.PLANNED,
    val plannedLiters: Double? = null, val outputLiters: Double? = null, val strength: Double? = null,
    val fermentationDays: Double? = null, val rating: Int? = null, val notes: String = "",
    val ingredients: List<Ingredient> = emptyList(), val expenses: List<Expense> = emptyList(),
    val observations: List<Observation> = emptyList(), val runs: List<ProcessRun> = emptyList(),
    val photos: List<String> = emptyList(), val reminder: Long? = null, val reminderText: String = "",
    val completed: Long? = null
) : Record {
    val cost: BigDecimal get() = expenses.fold(BigDecimal.ZERO) { sum, expense -> sum + expense.amount }
    val costLiter: Double? get() = outputLiters?.takeIf { it > 0 }?.let { cost.toDouble() / it }
    val costAbsolute: Double? get() = strength?.takeIf { it > 0 }?.let { s -> costLiter?.times(100 / s) }
    val energy: Double? get() {
        val measured = runs.mapNotNull { it.electricityKwh }
        return measured.takeIf { it.isNotEmpty() }?.sum()
            ?: expenses.filter { it.kind == CostKind.ELECTRICITY && it.unit == "кВт·ч" }
                .takeIf { it.isNotEmpty() }?.sumOf { it.quantity }
    }
}

@Serializable
@SerialName("recipe")
data class Recipe(
    override val id: String = newId(), override val title: String, override val created: Long = now(),
    val category: String = "", val liters: Double? = null, val notes: String = "", val rating: Int? = null,
    val favorite: Boolean = false, val ingredients: List<Ingredient> = emptyList(), val photos: List<String> = emptyList()
) : Record {
    fun scaled(target: Double): List<Ingredient> {
        require(target.isFinite() && target > 0 && liters != null && liters > 0)
        return ingredients.map { it.copy(quantity = it.quantity * target / liters) }
    }
}

@Serializable
@SerialName("equipment")
data class Equipment(
    override val id: String = newId(), override val title: String, override val created: Long = now(),
    val type: String = "", val maker: String = "", val model: String = "",
    val liters: Double? = null, val watts: Double? = null, val purchased: Long? = null,
    val price: Double? = null, val specs: String = "", val notes: String = "",
    val service: List<Observation> = emptyList(), val photos: List<String> = emptyList()
) : Record

@Serializable
@SerialName("tariff")
data class Tariff(
    override val id: String = newId(), override val title: String, override val created: Long = now(),
    val kind: CostKind, val unit: String, val rate: Double
) : Record

@Serializable
@SerialName("history")
data class History(
    override val id: String = newId(), override val title: String, override val created: Long = now(),
    val calculatorId: String, val inputs: List<String>, val favorite: Boolean = false,
    val projectId: String? = null
) : Record
