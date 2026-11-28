package ru.samogonpro.app.domain

/** OIML R 22 (1975), pp. 12–13. Mass fractions are ratios, not percentages. */
object Alcoholometry {
    private val a = doubleArrayOf(
        998.2012300, -192.9769495, 389.1238958, -1668.103923, 13522.15441,
        -88292.78388, 306287.4042, -613838.1234, 747017.2998, -547846.1354,
        223446.0334, -39032.85426
    )
    private val b = doubleArrayOf(
        -0.20618513, -0.0052682542, 3.6130013e-5, -3.8957702e-7, 7.1693540e-9, -9.9739231e-11
    )
    private val c = arrayOf(
        doubleArrayOf(
            0.1693443461530087, -10.46914743455169, 71.96353469546523, -704.7478054272792,
            3924.090430035045, -12101.64659068747, 22486.46550400788, -26055.62982188164,
            18523.73922069467, -7420.201433430137, 1285.617841998974
        ),
        doubleArrayOf(
            -0.01193013005057010, 0.2517399633803461, -2.170575700536993, 13.53034988843029,
            -50.29988758547014, 109.6355666577570, -142.2753946421155, 108.0435942856230,
            -44.14153236817392, 7.442971530188783
        ),
        doubleArrayOf(
            -0.0006802995733503803, 0.01876837790289664, -0.2002561813734156, 1.022992966719220,
            -2.895696483903638, 4.810060584300675, -4.672147440794683, 2.458043105903461,
            -0.5411227621436812
        ),
        doubleArrayOf(4.075376675622027e-6, -8.763058573471110e-6, 6.515031360099368e-6, -1.515784836987210e-6),
        doubleArrayOf(-2.788074354782409e-8, 1.345612883493354e-8)
    )

    private fun polynomial(x: Double, coefficients: DoubleArray): Double =
        coefficients.foldRight(0.0) { coefficient, value -> coefficient + x * value }

    fun density(massFraction: Double, temperature: Double = 20.0): Double {
        require(massFraction in 0.0..1.0 && temperature in 0.0..40.0)
        val offset = temperature - 20.0
        var result = polynomial(massFraction, a) + offset * polynomial(offset, b)
        var temperaturePower = offset
        for (coefficients in c) {
            result += temperaturePower * massFraction * polynomial(massFraction, coefficients)
            temperaturePower *= offset
        }
        return result
    }

    val ethanolDensity = density(1.0)
    val waterDensity = density(0.0)

    fun strength(massFraction: Double): Double = 100 * massFraction * density(massFraction) / ethanolDensity

    fun massFraction(strength: Double): Double {
        require(strength in 0.0..100.0)
        return invert(strength, ::strength)
    }

    fun massFractionAtDensity(density: Double, temperature: Double): Double =
        invert(-density) { -density(it, temperature) }

    fun correctedStrength(reading: Double, temperature: Double, glassExpansion: Double): Double {
        val apparentDensity = density(massFraction(reading))
        val actualDensity = apparentDensity * (1 - glassExpansion * (temperature - 20.0))
        return strength(massFractionAtDensity(actualDensity, temperature))
    }

    private fun invert(target: Double, increasing: (Double) -> Double): Double {
        val start = increasing(0.0)
        val end = increasing(1.0)
        require(target in (start - 1e-8)..(end + 1e-8)) {
            "Показание выходит за физический диапазон водно-спиртовой смеси."
        }
        if (target <= start) return 0.0
        if (target >= end) return 1.0
        var lower = 0.0
        var upper = 1.0
        repeat(48) {
            val midpoint = (lower + upper) / 2
            if (increasing(midpoint) < target) lower = midpoint else upper = midpoint
        }
        return (lower + upper) / 2
    }
}
