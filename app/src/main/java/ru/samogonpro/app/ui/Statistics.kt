package ru.samogonpro.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.atan2
import kotlin.math.PI
import kotlin.math.roundToInt
import ru.samogonpro.app.data.Settings
import ru.samogonpro.app.domain.*

private enum class Graph(val label: String) {
    MONTHLY("Расходы по месяцам"), BATCH("Себестоимость партий"), VOLUME("Объём готового продукта"),
    TEMPERATURE("Температура"), GRAVITY("Плотность"), TIME("Длительность брожения"),
    INGREDIENTS("Расход ингредиентов"), ENERGY("Электроэнергия"), COSTS("Структура расходов")
}

private data class Point(val label: String, val value: Double)
private enum class Shape { BARS, LINE, PIE }

@Composable
fun StatisticsPage(projects: List<Project>, settings: Settings) = Screen {
    var graphName by rememberSaveable { mutableStateOf(Graph.MONTHLY.name) }
    var projectId by rememberSaveable { mutableStateOf("") }
    var secondId by rememberSaveable { mutableStateOf("") }
    var ingredientUnit by rememberSaveable { mutableStateOf("") }
    var selection by rememberSaveable(graphName, projectId, ingredientUnit) { mutableIntStateOf(-1) }
    val graph = Graph.valueOf(graphName)
    val chronological = projects.sortedBy { it.completed ?: it.created }
    val eligible = if (graph in listOf(Graph.TEMPERATURE, Graph.GRAVITY)) chronological.filter { it.observations.isNotEmpty() }
        else chronological
    val needsProject = graph in listOf(Graph.TEMPERATURE, Graph.GRAVITY)
    val project = eligible.find { it.id == projectId } ?: eligible.lastOrNull()
    val currency = settings.currency
    val expenses = chronological.flatMap { it.expenses }
    val projectUnits = chronological.flatMap { p -> p.ingredients.map { it.unit } }.distinct().sorted()
    val selectedUnit = ingredientUnit.takeIf { it in projectUnits } ?: projectUnits.firstOrNull().orEmpty()

    Heading("Статистика партий")
    if (chronological.isEmpty()) {
        Empty("Графики появятся после внесения партий, расходов и измерений.")
        return@Screen
    }
    Panel {
        ResultNumber("${formatted(expenses.sumOf { it.amount.toDouble() }, 2)} $currency", "Общие расходы")
        Muted("${chronological.size} партий · ${formatted(chronological.sumOf { it.outputLiters ?: 0.0 }, 2)} л готового продукта")
    }
    Choice("Показатель", graph, Graph.entries, { it.label }) { graphName = it.name }
    if (needsProject && project != null) {
        Choice("Партия с измерениями", project, eligible, { it.title }) { projectId = it.id }
    }
    if (graph == Graph.INGREDIENTS && projectUnits.isNotEmpty()) {
        Choice("Единица ингредиентов", selectedUnit, projectUnits, { it }) { ingredientUnit = it }
    }
    val monthFormat = DateTimeFormatter.ofPattern("LLLL yyyy", Locale.forLanguageTag("ru-RU"))
    val observations = project?.observations.orEmpty().sortedBy { it.date }
    val (series, unit, shape) = when (graph) {
        Graph.MONTHLY -> Triple(expenses.groupBy { YearMonth.from(localDateTime(it.date)) }.toSortedMap().map { (month, list) ->
            Point(month.format(monthFormat), list.sumOf { it.amount.toDouble() })
        }, currency, Shape.BARS)
        Graph.BATCH -> Triple(chronological.mapNotNull { p -> p.costLiter?.let { Point(p.title, it) } }, "$currency/л", Shape.BARS)
        Graph.VOLUME -> Triple(chronological.mapNotNull { p -> p.outputLiters?.let { Point(p.title, it) } }, "л", Shape.BARS)
        Graph.TEMPERATURE -> Triple(observations.mapNotNull { o -> o.temperature?.let { Point("${o.title} · ${dateLabel(o.date, true)}", it) } }, "°C", Shape.LINE)
        Graph.GRAVITY -> Triple(observations.mapNotNull { o -> o.gravity?.let { Point("${o.title} · ${dateLabel(o.date, true)}", it) } }, "SG", Shape.LINE)
        Graph.TIME -> Triple(chronological.mapNotNull { p -> p.fermentationDays?.let { Point(p.title, it) } }, "дн.", Shape.BARS)
        Graph.INGREDIENTS -> Triple(chronological.flatMap { it.ingredients }.filter { it.unit == selectedUnit }
            .groupBy { it.name.trim().lowercase(Locale.ROOT) }.values.map { list ->
                Point(list.first().name, list.sumOf { it.quantity })
            }.sortedBy { it.value }, selectedUnit, Shape.BARS)
        Graph.ENERGY -> Triple(chronological.mapNotNull { p -> p.energy?.let { Point(p.title, it) } }, "кВт·ч", Shape.BARS)
        Graph.COSTS -> Triple(expenses.groupBy { it.kind }.map { (kind, values) ->
            Point(kind.label, values.sumOf { it.amount.toDouble() })
        }.filter { it.value > 0 }, currency, Shape.PIE)
    }
    if (series.isEmpty()) {
        Empty("Для этого показателя пока нет записей.")
    } else {
        val points = series.takeLast(24)
        val index = selection.takeIf { it in points.indices } ?: points.lastIndex
        val selected = points[index]
        Panel {
            Chart(points, index, shape, { selection = it })
            if (series.size > points.size) Muted("Показано 24 из ${series.size} значений.")
            ResultNumber("${formatted(selected.value, if (unit == "SG") 4 else 2)} $unit", selected.label)
            if (points.size > 1) Choice("Отметка на графике", index, points.indices.toList(), { i -> points[i].label }) {
                selection = it
            }
        }
    }

    if (chronological.size > 1) {
        Section("Сравнить партии")
        val first = chronological.find { it.id == projectId } ?: chronological.last()
        val other = chronological.filterNot { it.id == first.id }
        val second = other.find { it.id == secondId } ?: other.last()
        Choice("Первая партия", first, chronological, { it.title }) { projectId = it.id }
        Choice("Вторая партия", second, other, { it.title }) { secondId = it.id }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(first, second).forEach { p ->
                Panel(Modifier.weight(1f)) {
                    Text(p.title, style = MaterialTheme.typography.titleMedium)
                    Muted("Расходы · ${formatted(p.cost.toDouble(), 2)} $currency")
                    p.outputLiters?.let { Muted("Выход · ${formatted(it, 2)} л") }
                    p.costLiter?.let { Muted("Литр · ${formatted(it, 2)} $currency") }
                    p.costAbsolute?.let { Muted("Литр АС · ${formatted(it, 2)} $currency") }
                    p.energy?.let { Muted("Энергия · ${formatted(it, 2)} кВт·ч") }
                }
            }
        }
    }
}

@Composable
private fun Chart(points: List<Point>, selected: Int, shape: Shape, pick: (Int) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val accent = colors.primary
    val palette = listOf(accent, colors.tertiary, Color(0xFF6FA498), Color(0xFFBD82A7), Color(0xFF799BC1),
        Color(0xFFCF9C58), Color(0xFF819B57), Color(0xFFB28373), Color(0xFF9285BB))
    val total = if (shape == Shape.PIE) points.sumOf { it.value } else 1.0
    val currentPick by rememberUpdatedState(pick)
    Canvas(Modifier.fillMaxWidth().height(174.dp).pointerInput(points, shape) {
        detectTapGestures { position ->
            if (shape == Shape.PIE) {
                val dx = position.x - size.width / 2f
                val dy = position.y - size.height / 2f
                if (dx * dx + dy * dy > (minOf(size.width, size.height) * 0.48f).let { it * it }) return@detectTapGestures
                val angle = (atan2(dy, dx) * 180.0 / PI + 450.0) % 360.0
                var sum = 0.0
                val idx = points.indexOfFirst { point ->
                    sum += point.value / total * 360.0
                    angle <= sum
                }
                currentPick(idx.coerceAtLeast(0))
            } else {
                val index = if (shape == Shape.LINE) (position.x / size.width * (points.size - 1)).roundToInt()
                    else (position.x / size.width * points.size).toInt()
                currentPick(index.coerceIn(points.indices))
            }
        }
    }) {
        if (shape == Shape.PIE) {
            val diameter = minOf(size.width, size.height) * 0.94f
            val corner = Offset((size.width - diameter) / 2f, (size.height - diameter) / 2f)
            var start = -90f
            points.forEachIndexed { i, point ->
                val sweep = (point.value / total * 360.0).toFloat()
                val color = palette[i % palette.size].copy(alpha = if (i == selected) 1f else 0.62f)
                drawArc(color, start, sweep, true, corner, Size(diameter, diameter))
                start += sweep
            }
            return@Canvas
        }
        val min = points.minOf { it.value }.let { if (shape == Shape.LINE) it else minOf(0.0, it) }
        val max = points.maxOf { it.value }.let { if (shape == Shape.LINE) it else maxOf(0.0, it) }
        val range = (max - min).takeIf { it > 0 } ?: 1.0
        val top = 7.dp.toPx()
        val height = size.height - top * 2
        fun y(value: Double) = top + ((max - value) / range).toFloat() * height
        repeat(5) {
            val row = top + it * height / 4f
            drawLine(colors.outlineVariant, Offset(0f, row), Offset(size.width, row), 1.dp.toPx())
        }
        if (shape == Shape.BARS) {
            val step = size.width / points.size
            val bar = step * 0.64f
            points.forEachIndexed { i, point ->
                val end = y(point.value)
                val base = y(0.0)
                drawRect(if (i == selected) accent else colors.tertiary.copy(alpha = 0.55f),
                    Offset(step * i + (step - bar) / 2, minOf(end, base)), Size(bar, maxOf(1f, kotlin.math.abs(end - base))))
            }
        } else {
            val inset = 7.dp.toPx()
            val positions = points.mapIndexed { i, point ->
                val x = if (points.size == 1) size.width / 2 else inset + (size.width - inset * 2) * i / points.lastIndex
                Offset(x, if (max == min) size.height / 2 else y(point.value))
            }
            positions.zipWithNext().forEach { (a, b) -> drawLine(accent, a, b, 2.dp.toPx()) }
            positions.forEachIndexed { i, offset ->
                drawCircle(if (i == selected) accent else colors.tertiary, if (i == selected) 5.dp.toPx() else 3.dp.toPx(), offset)
            }
        }
    }
}
