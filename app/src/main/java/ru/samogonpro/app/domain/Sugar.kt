package ru.samogonpro.app.domain

import kotlin.math.floor

object Sugar {
    // Emmerich / ICUMSA, 20 °C column as published by Endress+Hauser, BA036D, p. 114.
    private val at20 = doubleArrayOf(998.20, 1017.79, 1038.10, 1059.15, 1080.97, 1103.59, 1127.03)

    fun density(brix: Double): Double {
        require(brix in 0.0..30.0)
        val lower = floor(brix / 5).toInt().coerceAtMost(at20.lastIndex - 1)
        return at20[lower] + (at20[lower + 1] - at20[lower]) * (brix / 5 - lower)
    }

    fun brix(density: Double): Double {
        require(density in at20.first()..at20.last()) { "Плотность за пределами таблицы для 0–30 °Bx." }
        val lower = at20.indexOfLast { it <= density }.coerceAtMost(at20.lastIndex - 1)
        return 5 * (lower + (density - at20[lower]) / (at20[lower + 1] - at20[lower]))
    }
}
