package ru.samogonpro.app.domain

import org.junit.Assert.*
import org.junit.Test

class BoundaryTest {
    @Test fun hydromoduleAndSugarVolume() {
        val result = calculate("hydromodule", "6", "25")
        assertEquals(25.0 / 6, result[0], 1e-9)
        assertEquals(28.6, result[1], 1e-9)
        for (m in 3..5) {
            val water = calculate("hydromodule-water", "6", m.toString())
            assertEquals(6.0 * m, water[0], 1e-9)
            val mass = calculate("hydromodule-mass", water[0].toString(), m.toString())
            assertEquals(6.0, mass[0], 1e-9)
            assertEquals(water[0] + 3.6, mass[1], 1e-9)
            assertEquals(mass[1], water[1], 1e-9)
        }
    }

    @Test fun everyCalculatorHasNumericalReference() {
        val referenceIds = CalculatorCasesTest.cases().map { it[0] }
        assertEquals(referenceIds.size, referenceIds.distinct().size)
        assertEquals(referenceIds.toSet(), Catalog.all.map { it.id }.toSet())
    }

    @Test fun oimlEndpointsAndRoundTrips() {
        assertEquals(998.20, Alcoholometry.density(0.0), 0.01)
        assertEquals(789.24, Alcoholometry.density(1.0), 0.01)
        for (t in 0..40 step 5) {
            for (abv in 0..100 step 2) {
                val p = Alcoholometry.massFraction(abv.toDouble())
                val density = Alcoholometry.density(p, t.toDouble())
                val fromDensity = Alcoholometry.massFractionAtDensity(density, t.toDouble())
                assertEquals(abv.toDouble(), Alcoholometry.strength(fromDensity), 1e-7)
            }
        }
    }

    @Test fun oimlAndGostPublishedValues() {
        assertEquals(948.05, Alcoholometry.density(Alcoholometry.massFraction(40.0)), 0.01)
        // ГОСТ 3639-79, example A.3 uses 0.85932 g/cm³ at 80 % vol.
        assertEquals(859.32, Alcoholometry.density(Alcoholometry.massFraction(80.0)), 0.3)
        assertEquals(991.06, Alcoholometry.density(Alcoholometry.massFraction(5.0)), 0.02)
        assertEquals(0.0, Alcoholometry.correctedStrength(0.0, 20.0, 25e-6), 1e-7)
        assertEquals(100.0, Alcoholometry.correctedStrength(100.0, 20.0, 25e-6), 1e-7)
    }

    @Test fun dilutionAndMixConserveMassAndEthanol() {
        val dilution = calculate("dilute", "5", "96", "40")
        val (water, waterMass, final, contraction) = dilution
        val mixture = calculate("mix", "5", "96", plain(water), "0")
        assertTrue(contraction > 0)
        assertEquals(12.0, final, 1e-8)
        assertEquals(40.0, mixture[0], 1e-8)
        assertEquals(final, mixture[1], 1e-8)
        assertEquals(contraction, mixture[2], 1e-8)
        assertEquals(waterMass, water * Alcoholometry.waterDensity / 1000, 1e-8)
        assertEquals(0.0, calculate("dilute", "5", "40", "40")[0], 1e-8)
    }

    @Test fun rejectsImpossibleCombinations() {
        listOf(
            "dilute" to listOf("1", "40", "80"),
            "dilute" to listOf("1", "40", "0"),
            "absolute" to listOf("-1", "40"),
            "absolute" to listOf("1", "101"),
            "final-strength" to listOf("2", "80", "1"),
            "density" to listOf("40", "41"),
            "density-strength" to listOf("600", "20"),
            "hydromodule" to listOf("0", "4"),
            "ferment-abv" to listOf("1.010", "1.050"),
            "sg-brix" to listOf("0.95"),
            "fill" to listOf("2", "3"),
            "horizontal" to listOf("20", "10", "21"),
            "batch-cost" to listOf("1", "0", "40"),
            "equipment-cost" to listOf("100", "120", "1000", "180")
        ).forEach { (id, args) ->
            assertTrue(id, Catalog.all.single { it.id == id }.evaluate(args) is Evaluation.Invalid)
        }
    }

    @Test fun fractionsAndTemperatureAtTheEdges() {
        assertEquals(0.0, calculate("horizontal", "20", "10", "0")[0], 1e-9)
        assertEquals(Math.PI, calculate("horizontal", "20", "10", "20")[0], 1e-9)
        assertEquals(0.0, calculate("temperature-f", "-459.67")[1], 1e-9)
        assertEquals(30.0, Sugar.brix(Sugar.density(30.0)), 1e-9)
        assertEquals(12.5, Sugar.brix(Sugar.density(12.5)), 1e-9)
    }

    private fun calculate(id: String, vararg args: String) =
        (Catalog.all.single { it.id == id }.evaluate(args.toList()) as Evaluation.Success).quantities.map { it.value }
}
