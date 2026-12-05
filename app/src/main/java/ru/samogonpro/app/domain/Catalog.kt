package ru.samogonpro.app.domain

import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.pow
import kotlin.math.sqrt
import ru.samogonpro.app.domain.Category.*

object Catalog {
    private const val OIML = "OIML R 22 (1975), стр. 5–6, 12–13"
    private const val NIST = "NIST SP 811, приложение B"
    private const val MASS = "Определение массовой доли. Закон сохранения массы"
    private const val HYDRO_NOTE = "1 : M означает M литров добавленной воды на 1 кг сахара, зерна или фруктов. Для сахара объём сусла ≈ объём воды + 0,6 л на каждый кг сахара."

    private fun sugarWort(mass: Double, water: Double) =
        Quantity("Объём сусла, если сырьё — сахар (примерно)", water + 0.6 * mass, "л")
    private const val BINARY = "Чистая смесь воды и этанола. Крепость указана при 20 °C. Сахар и другие примеси меняют плотность."
    private const val PROCESS_LIMIT = "Сравнивайте измерения при 20 °C. Учёт крепости и фракций не определяет содержание метанола и других опасных примесей."
    private const val BREW = "Приближённая модель для пивного сусла. Состав и температура измерений влияют на результат."
    private const val GEOMETRY = "Внутренние размеры ёмкости. Модель не учитывает толщину стенок, скругления и арматуру."

    val all: List<Calculator> = listOf(
        calc("dilute", "Разбавление водой", SOLUTIONS, listOf(volume(), strength("Начальная крепость"), strength("Целевая крепость", true)),
            "V₂ = V₁q₁/q₂ · m воды = ρ₂V₂ − ρ₁V₁", OIML, BINARY) { (v, q1, q2) ->
            require(q2 <= q1) { "Целевая крепость должна быть не выше начальной." }
            val final = v * q1 / q2
            val water = (final * rho(q2) - v * rho(q1)).coerceAtLeast(0.0)
            val waterVolume = water / rho(0.0)
            listOf(q("Объём воды для добавления", waterVolume, "л"), q("Масса воды", water, "кг"),
                q("Итоговый объём", final, "л"), q("Контракция", (v + waterVolume - final).coerceAtLeast(0.0), "л"))
        },
        calc("mix", "Смешивание растворов", SOLUTIONS, listOf(volume("Объём первого"), strength("Крепость первого"), volume("Объём второго"), strength("Крепость второго")),
            "p = (m₁p₁ + m₂p₂)/(m₁ + m₂) · V = m/ρ", OIML, BINARY) { (v1, q1, v2, q2) ->
            val p1 = Alcoholometry.massFraction(q1)
            val p2 = Alcoholometry.massFraction(q2)
            val m1 = v1 * Alcoholometry.density(p1) / 1000
            val m2 = v2 * Alcoholometry.density(p2) / 1000
            val mass = m1 + m2
            val p = ((m1 * p1 + m2 * p2) / mass).coerceIn(0.0, 1.0)
            val v = mass * 1000 / Alcoholometry.density(p)
            listOf(q("Итоговая крепость", Alcoholometry.strength(p), "% об."), q("Итоговый объём", v, "л"),
                q("Контракция", (v1 + v2 - v).coerceAtLeast(0.0), "л"), q("Масса", mass, "кг"))
        },
        calc("target-volume", "Раствор заданного объёма", SOLUTIONS, listOf(volume("Итоговый объём"), strength("Исходная крепость", true), strength("Целевая крепость")),
            "V₁ = V₂q₂/q₁ · m воды = V₂ρ₂ − V₁ρ₁", OIML, BINARY) { (v, q1, q2) ->
            require(q2 <= q1) { "Целевая крепость должна быть не выше начальной." }
            val base = v * q2 / q1
            val water = (v * rho(q2) - base * rho(q1)).coerceAtLeast(0.0)
            listOf(q("Исходный раствор", base, "л"), q("Объём воды", water / rho(0.0), "л"), q("Масса воды", water, "кг"))
        },
        calc("absolute", "Абсолютный спирт", SOLUTIONS, listOf(volume(), strength()), "VАС = Vq/100", OIML, PROCESS_LIMIT) { (v, s) ->
            listOf(q("Абсолютный спирт", v * s / 100, "л"))
        },
        calc("final-strength", "Крепость по итоговому объёму", SOLUTIONS,
            listOf(volume("Исходный объём"), strength("Исходная крепость"), volume("Измеренный итоговый объём")),
            "q₂ = V₁q₁/V₂", OIML, "Только при сохранении количества этанола. Оба объёма приведены к 20 °C.") { (v, s, end) ->
            val result = v * s / end
            require(result <= 100.0) { "Введённый итоговый объём несовместим с количеством спирта." }
            listOf(q("Итоговая крепость", result, "% об."))
        },
        calc("density", "Плотность раствора", SOLUTIONS, listOf(strength(), temperature()), "ρ = ρ(p,t)", OIML, BINARY) { (s, t) ->
            val p = Alcoholometry.massFraction(s)
            listOf(q("Плотность", Alcoholometry.density(p, t), "кг/м³"), q("Массовая доля", p * 100, "% масс."))
        },
        calc("density-strength", "Крепость по плотности", SOLUTIONS,
            listOf(pos("Измеренная плотность", "кг/м³"), temperature()),
            "p = ρ⁻¹(ρ,t) · q = 100pρ₂₀/ρ этанола", OIML, BINARY) { (d, t) ->
            listOf(q("Крепость при 20 °C", Alcoholometry.strength(Alcoholometry.massFractionAtDensity(d, t)), "% об."))
        },
        calc("mass-to-volume", "Масса → объём", SOLUTIONS, listOf(pos("Масса раствора", "кг"), strength(), temperature()),
            "V = m/ρ(t)", OIML, BINARY) { (m, s, t) -> listOf(q("Объём при введённой температуре", m / rho(s, t), "л")) },
        calc("volume-to-mass", "Объём → масса", SOLUTIONS, listOf(volume(), strength(), temperature()),
            "m = Vρ(t)", OIML, BINARY) { (v, s, t) -> listOf(q("Масса раствора", v * rho(s, t), "кг")) },
        calc("mass-strength", "Массовая → объёмная крепость", SOLUTIONS, listOf(Field("Массовая доля этанола", "% масс.", max = 100.0)),
            "q = 100pρ₂₀/ρ этанола", OIML, BINARY) { (m) -> listOf(q("Крепость при 20 °C", Alcoholometry.strength(m / 100), "% об.")) },

        calc("sugar-fraction", "Концентрация сахара", FERMENTATION, listOf(Field("Масса сахара", "кг"), pos("Масса воды", "кг")),
            "w = 100m сахара/(m воды + m сахара)", MASS, "Массовая доля растворённого сахара. Формула не проверяет растворимость.") { (s, w) ->
            listOf(q("Массовая доля", 100 * s / (s + w), "%"), q("Масса раствора", s + w, "кг"))
        },
        calc("sugar-solution", "Сахарный раствор по массе", FERMENTATION, listOf(pos("Масса раствора", "кг"), Field("Массовая доля сахара", "%", max = 65.0)),
            "m сахара = m раствора × w/100", MASS, "Заданная доля 0–65%. Растворимость зависит от температуры.") { (m, p) ->
            listOf(q("Масса сахара", m * p / 100, "кг"), q("Масса воды", m * (1 - p / 100), "кг"))
        },
        calc("glucose", "Сахар и декстроза", FERMENTATION, listOf(pos("Масса сахарозы", "кг")),
            "m декстрозы = 2m сахарозы × M декстрозы/M сахарозы", "PubChem, молярные массы", "Теоретическая эквивалентность по числу молей ферментируемых гексоз. Для сиропов учитывайте долю сухих веществ.") { (m) ->
            listOf(q("Безводная декстроза", m * 2 * 180.156 / 342.297, "кг"), q("Декстроза-моногидрат", m * 2 * 198.171 / 342.297, "кг"))
        },
        calc("glucose-reverse", "Декстроза → сахароза", FERMENTATION, listOf(pos("Масса декстрозы", "кг")),
            "m сахарозы = m декстрозы × M сахарозы/(2M декстрозы)", "PubChem, молярные массы",
            "Подставьте массу порошка. Выберите результат для формы, указанной производителем.") { (m) ->
            listOf(q("Из безводной формы", m * 342.297 / (2 * 180.156), "кг"), q("Из моногидрата", m * 342.297 / (2 * 198.171), "кг"))
        },
        calc("hydromodule", "Гидромодуль", FERMENTATION, listOf(pos("Масса сырья", "кг"), volume("Объём воды")),
            "M = V воды / m сырья", "Определение гидромодуля", HYDRO_NOTE) { (m, v) ->
            listOf(Quantity("Гидромодуль", v / m, "л/кг", ratio = true), sugarWort(m, v))
        },
        calc("hydromodule-water", "Вода по гидромодулю", FERMENTATION, listOf(pos("Масса сырья", "кг"), pos("M в пропорции 1 : M", "л/кг")),
            "V воды = m сырья × M", "Определение гидромодуля", HYDRO_NOTE) { (m, h) ->
            val water = m * h
            listOf(q("Объём воды", water, "л"), sugarWort(m, water))
        },
        calc("hydromodule-mass", "Масса сырья по гидромодулю", FERMENTATION, listOf(volume("Объём воды"), pos("M в пропорции 1 : M", "л/кг")),
            "m сырья = V воды / M", "Определение гидромодуля", HYDRO_NOTE) { (v, h) ->
            val mass = v / h
            listOf(q("Масса сырья", mass, "кг"), sugarWort(mass, v))
        },
        calc("ingredient-volume", "Объём ингредиента", FERMENTATION, listOf(pos("Масса ингредиента", "кг"), pos("Плотность", "кг/л")),
            "V = m/ρ", "Определение плотности", "Для сыпучих продуктов нужна насыпная плотность конкретной партии.") { (m, d) ->
            listOf(q("Объём", m / d, "л"))
        },
        calc("brix-sg", "Brix и Plato → SG", FERMENTATION, listOf(Field("Экстракт", "°Bx / °P", max = 30.0)),
            "SG = ρ раствора / ρ воды · ρ по таблице ICUMSA", "ICUMSA / Emmerich, таблица сахарозы при 20 °C",
            "Применимо к раствору сахарозы до брожения. Для раствора сахарозы Brix и Plato выражают одинаковую массовую долю.") { (b) ->
            listOf(q("Относительная плотность", Sugar.density(b) / Sugar.density(0.0), "SG"))
        },
        calc("sg-brix", "SG → Brix и Plato", FERMENTATION, listOf(Field("Относительная плотность 20/20", "SG", 1.0, 1.13)),
            "ρ = SG × ρ воды · массовая доля по таблице ICUMSA", "ICUMSA / Emmerich, таблица сахарозы при 20 °C",
            "До 30 °Bx для сахарозы до брожения. Для напитка со спиртом это не содержание остаточного сахара.") { (s) ->
            val b = Sugar.brix(s * Sugar.density(0.0))
            listOf(q("Массовая доля по Brix", b, "°Bx"), q("Эквивалент Plato", b, "°P"))
        },
        calc("ferment-abv", "Крепость после брожения", FERMENTATION, listOf(sg("Начальная плотность (OG)"), sg("Конечная плотность (FG)")),
            "ABV ≈ 131,25 × (OG − FG)", "Приближение по разности SG; см. FORMULAS.md", BREW) { (og, fg) ->
            require(og >= 1.0 && fg <= og) { "Начальная плотность должна быть не ниже 1,000 и конечного значения." }
            listOf(q("Оценка крепости", (og - fg) * 131.25, "% об."))
        },
        calc("attenuation", "Видимое сбраживание", FERMENTATION, listOf(Field("Начальная плотность (OG)", "SG", 1.0, 1.15, true), sg("Конечная плотность (FG)")),
            "A ≈ 100(OG − FG)/(OG − 1)", "Приближение по разности пунктов SG", BREW) { (og, fg) ->
            require(fg <= og) { "Конечная плотность должна быть не выше начальной." }
            listOf(q("Видимая степень сбраживания", (og - fg) / (og - 1) * 100, "%"))
        },

        calc("alcoholometer", "Поправка спиртометра", INSTRUMENTS, listOf(strength("Показание при измерении"), temperature()),
            "ρₜ = ρ шкалы × [1 − 0,000025(t − 20)]", OIML,
            "Стеклянный спиртометр из натрий-кальциевого стекла, градуированный в % об. при 20 °C. Поверхностное натяжение и погрешность прибора отдельно не учтены. $BINARY") { (s, t) ->
            listOf(q("Крепость при 20 °C", Alcoholometry.correctedStrength(s, t, 25e-6), "% об."))
        },
        calc("hydrometer", "Поправка ареометра", INSTRUMENTS,
            listOf(pos("Показание шкалы плотности", "кг/м³"), temperature(), Field("Коэффициент из паспорта", "10⁻⁶/°C", max = 100.0)),
            "ρₜ = ρ шкалы × [1 − α(t − 20)]", OIML,
            "Коррекция стекла ареометра, градуированного на 20 °C. Результат — плотность жидкости при фактической температуре; для этанола можно дополнительно применить расчёт крепости по плотности.") { (d, t, a) ->
            listOf(q("Исправленная плотность", d * (1 - a * 1e-6 * (t - 20)), "кг/м³"))
        },
        calc("refractometer", "Поправка рефрактометра", INSTRUMENTS,
            listOf(Field("Начальное показание", "°Bx", 8.0, 25.0), Field("Текущее показание", "°Bx", 3.0, 16.0), Field("Поправочный коэффициент сусла", "", 0.9, 1.2)),
            "FG = 1 − 0,0044993x + 0,011774y + 0,00027581x² − 0,0012717y² − 0,00000728x³ + 0,000063293y³",
            "Sean Terrill, Refractometer FG Results (2011)",
            "Эмпирическая оценка вблизи конца брожения пивного сусла. x и y — оба показания, делённые на измеренный коэффициент прибора. Пределы ввода приложения — 8–25 и 3–16 °Bx.") { (a, b, f) ->
            require(b < a) { "Текущее показание должно быть ниже начального." }
            val x = a / f
            val y = b / f
            val fg = 1 - 0.0044993 * x + 0.011774 * y + 0.00027581 * x * x -
                0.0012717 * y * y - 0.00000728 * x.pow(3) + 0.000063293 * y.pow(3)
            listOf(q("Оценка конечной плотности", fg, "SG"))
        },
        calc("temperature-c", "Температура из °C", INSTRUMENTS, listOf(Field("Температура", "°C", -273.15, 1e6)),
            "°F = 1,8 × °C + 32 · K = °C + 273,15", NIST) { (x) -> listOf(q("Фаренгейт", x * 1.8 + 32, "°F"), q("Кельвин", x + 273.15, "K")) },
        calc("temperature-f", "Температура из °F", INSTRUMENTS, listOf(Field("Температура", "°F", -459.67, 1e6)),
            "°C = (°F − 32)/1,8 · K = °C + 273,15", NIST) { (x) ->
            val c = (x - 32) / 1.8
            listOf(q("Цельсий", c, "°C"), q("Кельвин", (c + 273.15).coerceAtLeast(0.0), "K"))
        },
        calc("temperature-k", "Температура из K", INSTRUMENTS, listOf(Field("Температура", "K", max = 1e6)),
            "°C = K − 273,15 · °F = 1,8 × °C + 32", NIST) { (x) ->
            listOf(q("Цельсий", x - 273.15, "°C"), q("Фаренгейт", x * 1.8 - 459.67, "°F"))
        },
        calc("pressure", "Единицы давления", INSTRUMENTS, listOf(Field("Давление", "кПа")),
            "1 бар = 100 кПа · 1 атм = 101,325 кПа · 1 Torr = 1/760 атм", NIST,
            "Перевод единиц сохраняет выбранный ноль давления. Torr и мм рт. ст. практически совпадают для бытовых расчётов.") { (p) ->
            listOf(q("Бар", p / 100, "бар"), q("Атмосфера", p / 101.325, "атм"), q("Торр", p * 760 / 101.325, "Torr"))
        },
        calc("uncertainty", "Погрешность двух измерений", INSTRUMENTS,
            listOf(Field("Стандартная неопределённость 1", "ед."), Field("Стандартная неопределённость 2", "ед.")),
            "u = √(u₁² + u₂²)", "JCGM 100:2008, §5.1",
            "Для независимых входов с одинаковыми единицами при сложении или вычитании. Систематические ошибки сюда не включены.") { (a, b) ->
            listOf(q("Комбинированная неопределённость", sqrt(a * a + b * b), "ед."))
        },

        calc("balance", "Материальный баланс по массе", PROCESS, listOf(pos("Входная масса", "кг"), Field("Масса продукта", "кг"), Field("Масса остатка", "кг")),
            "Δm = m входа − m продукта − m остатка", MASS, "Отрицательный остаток указывает на расхождение измерений или неполный учёт потоков.") { (a, b, c) ->
            listOf(q("Неучтённая масса", a - b - c, "кг"), q("Доля неучтённого входа", (a - b - c) / a * 100, "%"))
        },
        calc("fraction", "Учёт измеренной фракции", PROCESS, listOf(volume("Объём фракции"), strength("Крепость фракции"), volume("Объём входа"), strength("Крепость входа", true)),
            "VАС = Vq/100 · доля = 100VАС фракции/VАС входа", OIML, PROCESS_LIMIT) { (v, s, total, start) ->
            listOf(q("Абсолютный спирт фракции", v * s / 100, "л"), q("Доля от входа", 100 * v * s / (total * start), "%"))
        },
        calc("loss", "Баланс абсолютного спирта", PROCESS, listOf(volume("Объём входа"), strength("Крепость входа", true), Field("Объём выхода", "л"), strength("Крепость выхода")),
            "Потери = (V входа × q входа − V выхода × q выхода)/100", OIML, PROCESS_LIMIT) { (a, b, c, d) ->
            val initial = a * b / 100
            val final = c * d / 100
            listOf(q("Разность входа и выхода", initial - final, "л АС"), q("Доля выхода", final / initial * 100, "%"))
        },
        calc("plan", "План и факт", PROCESS, listOf(pos("Плановое значение", "ед."), Field("Фактическое значение", "ед.")),
            "Δ = факт − план · Δ% = 100Δ/план", "Определение относительного отклонения") { (p, f) ->
            listOf(q("Абсолютное отклонение", f - p, "ед."), q("Относительное отклонение", (f - p) / p * 100, "%"))
        },
        calc("flow", "Скорость отбора", PROCESS, listOf(Field("Измеренный объём", "л"), pos("Продолжительность", "мин")),
            "Q = V/t", "Определение объёмного расхода", "Средний расход за интервал измерения.") { (v, m) ->
            listOf(q("Средняя скорость", v * 60 / m, "л/ч"), q("В минуту", v * 1000 / m, "мл/мин"))
        },
        calc("process-time", "Продолжительность процесса", PROCESS, listOf(volume("Объём"), pos("Средняя скорость", "л/ч")),
            "t = V/Q", "Определение объёмного расхода", "Прогноз при постоянной скорости; изменение расхода меняет длительность.") { (v, rate) ->
            listOf(q("Продолжительность", v / rate, "ч"), q("Продолжительность", v / rate * 60, "мин"))
        },
        calc("cooling", "Расход охлаждающей воды", PROCESS, listOf(Field("Средний расход", "л/мин"), Field("Продолжительность", "мин")),
            "V = Q × t", "Определение объёмного расхода", "Расчёт суммарного расхода по измеренному среднему значению.") { (rate, time) ->
            listOf(q("Расход воды", rate * time, "л"), q("Расход воды", rate * time / 1000, "м³"))
        },
        calc("energy", "Расход электроэнергии", PROCESS, listOf(Field("Средняя мощность", "кВт"), Field("Продолжительность", "ч")),
            "E = P × t", "Определение средней мощности", "Для переменной мощности используйте измеренное среднее либо показания счётчика.") { (p, t) ->
            listOf(q("Электроэнергия", p * t, "кВт·ч"))
        },

        calc("syrup", "Пропорции сахарного сиропа", WORKSHOP, listOf(pos("Масса сахара", "кг"), Field("Целевая доля сахара", "%", 0.0, 65.0, true)),
            "m воды = m сахара × (100/w − 1)", MASS, "Расчёт массы без испарения. Максимум 65% сахара в рамках калькулятора.") { (s, c) ->
            listOf(q("Масса воды для добавления", s * (100 / c - 1), "кг"), q("Масса сиропа", s * 100 / c, "кг"))
        },
        calc("scale", "Масштабирование ингредиента", WORKSHOP,
            listOf(Field("Исходное количество", "ед."), volume("Исходный выход"), volume("Новый выход")),
            "m₂ = m₁V₂/V₁", "Прямая пропорция", "Единицы ингредиента сохраняются. Нелинейные потери при масштабировании не учтены.") { (a, b, c) ->
            listOf(q("Новое количество", a * c / b, "ед."), q("Коэффициент", c / b, "×"))
        },
        calc("concentration", "Массовая концентрация", WORKSHOP, listOf(Field("Масса компонента", "г"), volume("Объём готового раствора")),
            "c = m/V", "Определение массовой концентрации", "Используйте измеренный окончательный объём раствора.") { (m, v) -> listOf(q("Концентрация", m / v, "г/л")) },
        calc("cylinder", "Цилиндрическая ёмкость", WORKSHOP, listOf(pos("Диаметр", "см"), pos("Высота", "см")),
            "V = πd²h/4", "Геометрия прямого кругового цилиндра", GEOMETRY) { (d, h) -> listOf(q("Объём", PI * d * d * h / 4000, "л")) },
        calc("box", "Прямоугольная ёмкость", WORKSHOP, listOf(pos("Длина", "см"), pos("Ширина", "см"), pos("Высота", "см")),
            "V = a × b × h", "Геометрия прямоугольного параллелепипеда", GEOMETRY) { (a, b, h) -> listOf(q("Объём", a * b * h / 1000, "л")) },
        calc("fill", "Заполнение ёмкости", WORKSHOP, listOf(volume("Полная вместимость"), Field("Занятый объём", "л")),
            "Заполнение = 100 × V жидкости/V ёмкости", "Определение объёмной доли", GEOMETRY) { (total, used) ->
            require(used <= total) { "Занятый объём больше вместимости." }
            listOf(q("Заполнение", used / total * 100, "%"), q("Свободный объём", total - used, "л"))
        },
        calc("horizontal", "Лежащий цилиндр", WORKSHOP, listOf(pos("Диаметр", "см"), pos("Длина", "см"), Field("Высота жидкости", "см")),
            "V = L × [r² arccos((r − h)/r) − (r − h) √(2rh − h²)]", "Площадь кругового сегмента", GEOMETRY) { (d, l, h) ->
            require(h <= d) { "Высота жидкости не может превышать диаметр." }
            val r = d / 2
            val area = r * r * acos((r - h) / r) - (r - h) * sqrt((h * (2 * r - h)).coerceAtLeast(0.0))
            listOf(q("Занятый объём", area * l / 1000, "л"))
        },
        calc("volume-units", "Единицы объёма", WORKSHOP, listOf(Field("Объём", "л")),
            "1 л = 1000 мл = 0,001 м³", NIST) { (v) -> listOf(q("Миллилитры", v * 1000, "мл"), q("Кубометры", v / 1000, "м³")) },
        calc("mass-units", "Единицы массы", WORKSHOP, listOf(Field("Масса", "кг")),
            "1 кг = 1000 г · 1 фунт = 0,45359237 кг", NIST) { (w) -> listOf(q("Граммы", w * 1000, "г"), q("Фунты", w / 0.45359237, "lb")) },

        calc("ingredient-cost", "Стоимость ингредиента", COSTS, listOf(Field("Количество", "ед."), Field("Цена единицы", "вал./ед.")),
            "Стоимость = количество × цена", "Арифметика сметы") { (amount, rate) -> listOf(q("Стоимость", amount * rate, "вал.")) },
        calc("batch-cost", "Себестоимость партии", COSTS, listOf(Field("Затраты всего", "вал."), volume("Готовый объём"), strength("Крепость продукта", true)),
            "Цена литра = C/V · цена литра АС = 100C/(Vq)", "Арифметика сметы и определение абсолютного спирта",
            "Учитываются внесённые расходы. Введите итоговый объём и крепость при 20 °C.") { (cost, v, s) ->
            listOf(q("Себестоимость литра", cost / v, "вал./л"), q("Себестоимость литра АС", cost * 100 / (v * s), "вал./л АС"))
        },
        calc("equipment-cost", "Амортизация оборудования", COSTS,
            listOf(Field("Цена покупки", "вал."), Field("Остаточная стоимость", "вал."), pos("Расчётный ресурс", "ч"), Field("Использование в партии", "ч")),
            "C партии = (C покупки − C остатка) × t партии/t ресурса", "Линейное распределение стоимости по времени",
            "Оценка для внутреннего учёта. Стоимость ремонта вводится отдельно.") { (a, b, life, hours) ->
            require(a >= b && life >= hours) { "Проверьте остаточную стоимость и длительность использования." }
            listOf(q("Расход на партию", (a - b) * hours / life, "вал."), q("Расход за час", (a - b) / life, "вал./ч"))
        }
    )

    private fun calc(
        id: String, title: String, category: Category, fields: List<Field>, formula: String, source: String,
        limitation: String = "Результат зависит от точности исходных данных. Округление применяется при отображении.",
        compute: (DoubleArray) -> List<Quantity>
    ) = Calculator(id, title, category, fields, formula, source, limitation, compute)

    private fun pos(label: String, unit: String) = Field(label, unit, exclusiveMin = true)
    private fun volume(label: String = "Объём") = pos(label, "л")
    private fun strength(label: String = "Крепость при 20 °C", positive: Boolean = false) =
        Field(label, "% об.", max = 100.0, exclusiveMin = positive)
    private fun temperature() = Field("Температура", "°C", max = 40.0)
    private fun sg(label: String) = Field(label, "SG", 0.98, 1.15)
    private fun q(label: String, value: Double, unit: String) = Quantity(label, value, unit)
    private fun rho(strength: Double, temperature: Double = 20.0): Double =
        Alcoholometry.density(Alcoholometry.massFraction(strength), temperature) / 1000
}
