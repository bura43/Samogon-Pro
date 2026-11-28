package ru.samogonpro.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import ru.samogonpro.app.domain.*

@Composable
fun ReferencePage(go: (String) -> Unit) = Screen {
    var tab by rememberSaveable { mutableStateOf("Безопасность") }
    val tabs = listOf("Безопасность", "Плотность", "Приборы", "Термины", "Формулы")
    Choice("Раздел", tab, tabs, { it }) { tab = it }
    when (tab) {
        "Безопасность" -> {
            Section("Спиртовые пары и пожар")
            Panel {
                Text("Пары этанола легко воспламеняются.", style = MaterialTheme.typography.titleMedium)
                Muted("Обеспечьте вентиляцию. Держите спирт и пары вдали от открытого огня, искр и источников нагрева. Не оставляйте нагреваемое оборудование без присмотра.")
                Muted("Не нагревайте герметично закрытую систему. Следите за свободным отводом пара и соблюдайте ограничения и порядок остановки, указанные изготовителем.")
                Muted("Расчёты крепости и объёма фракций не определяют содержание метанола и других опасных примесей.")
                Muted("Источник свойств этанола: CDC/NIOSH Pocket Guide, Ethyl alcohol.")
            }
        }
        "Плотность" -> {
            var temperature by rememberSaveable { mutableIntStateOf(20) }
            Section("Вода и этанол")
            Choice("Температура плотности", temperature, (0..40 step 5).toList(), { "$it °C" }) { temperature = it }
            Muted("Крепость приведена к 20 °C. Значения рассчитаны по OIML R 22.")
            Panel {
                TableRow("Крепость, % об.", "Доля, % масс.", "кг/м³")
                (0..100 step 5).forEach { strength ->
                    val fraction = Alcoholometry.massFraction(strength.toDouble())
                    TableRow(strength.toString(), formatted(fraction * 100, 2), formatted(Alcoholometry.density(fraction, temperature.toDouble()), 2))
                }
            }
            Section("Сахароза в воде при 20 °C")
            Panel {
                TableRow("°Bx", "SG 20/20", "кг/м³")
                (0..30 step 5).forEach { brix ->
                    val density = Sugar.density(brix.toDouble())
                    TableRow("$brix", formatted(density / Sugar.density(0.0), 4), formatted(density, 2))
                }
                Muted("Источник: Emmerich / ICUMSA. Между узлами используется линейная интерполяция.")
            }
        }
        "Приборы" -> {
            Panel {
                Text("Спиртометр", style = MaterialTheme.typography.titleMedium)
                Muted("Измеряет крепость по плотности бинарной смеси. Учитывайте температуру градуировки, диапазон и материал стекла.")
                TextButton({ go("calc/alcoholometer") }) { Text("Пересчитать показание") }
            }
            Panel {
                Text("Ареометр", style = MaterialTheme.typography.titleMedium)
                Muted("Измеряет плотность по плавучести. Пока прибор касается стенки или на нём есть пузырьки, показание искажается. Для SG учитывайте условия калибровки.")
                TextButton({ go("calc/hydrometer") }) { Text("Поправка на расширение стекла") }
            }
            Panel {
                Text("Рефрактометр", style = MaterialTheme.typography.titleMedium)
                Muted("Измеряет преломление света. После появления этанола прямое чтение °Bx для оценки остаточного сахара неприменимо.")
                TextButton({ go("calc/refractometer") }) { Text("Оценить конечную плотность пива") }
            }
        }
        "Термины" -> {
            Panel {
                Text("Объёмная крепость и абсолютный спирт", style = MaterialTheme.typography.titleMedium)
                Muted("Объёмная крепость — доля объёма чистого этанола в растворе, приведённая к 20 °C. Литр абсолютного спирта — единица количества этанола при этой температуре.")
                Text("Контракция", style = MaterialTheme.typography.titleMedium)
                Muted("Уменьшение суммарного объёма при смешивании воды и этанола. Суммарная масса при этом сохраняется.")
                Text("SG, Brix и Plato", style = MaterialTheme.typography.titleMedium)
                Muted("SG — относительная плотность. Brix и Plato выражают эквивалент массовой доли сахарозы. SG 20/20 сравнивает жидкость и воду при 20 °C.")
                Text("Единицы", style = MaterialTheme.typography.titleMedium)
                Muted("1 л = 1000 мл · 1 кг = 1000 г · 1 бар = 100 кПа · 0 °C = 273,15 K.")
            }
        }
        "Формулы" -> {
            Catalog.all.groupBy { it.category }.forEach { (category, calculators) ->
                Section(category.label)
                calculators.forEach { ActionRow(it.title, it.source) { go("calc/${it.id}") } }
            }
        }
    }
}

@Composable
private fun TableRow(first: String, second: String, third: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(first, Modifier.weight(1f))
        Text(second, Modifier.weight(1f))
        Text(third, Modifier.weight(1f))
    }
}
