package ru.samogonpro.app.domain

import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized

@RunWith(Parameterized::class)
class CalculatorCasesTest(private val id: String, private val inputs: String, private val primary: Double, private val tolerance: Double) {
    @Test fun expectedValue() {
        val tool = Catalog.all.single { it.id == id }
        val result = tool.evaluate(inputs.split(' '))
        assertTrue("$id: $result", result is Evaluation.Success)
        val quantities = (result as Evaluation.Success).quantities
        assertEquals(id, primary, quantities.first().value, tolerance)
        assertTrue(quantities.all { it.value.isFinite() })
    }

    @Test fun invalidAndIncompleteInputs() {
        val tool = Catalog.all.single { it.id == id }
        val valid = inputs.split(' ')
        assertEquals(Evaluation.Incomplete, tool.evaluate(valid.map { "" }))
        assertTrue(tool.evaluate(listOf("NaN") + valid.drop(1)) is Evaluation.Invalid)
        assertTrue(tool.evaluate(listOf("1,2.3") + valid.drop(1)) is Evaluation.Invalid)
        assertTrue(tool.evaluate(listOf("-9999999999") + valid.drop(1)) is Evaluation.Invalid)
    }

    companion object {
        @JvmStatic @Parameterized.Parameters(name = "{0}")
        fun cases(): List<Array<Any>> = listOf(
            case("dilute", "1 100 40", 1.58373, 0.00003),
            case("mix", "1 100 1 0", 51.83351, 0.0001),
            case("target-volume", "10 80 40", 5.0),
            case("absolute", "2,5 40", 1.0),
            case("final-strength", "1 80 2", 40.0),
            case("density", "40 20", 948.05, 0.01),
            case("density-strength", "948.05 20", 40.0, 0.02),
            case("mass-to-volume", "0,94805 40 20", 1.0, 0.00002),
            case("volume-to-mass", "1 40 20", 0.94805, 0.00002),
            case("mass-strength", "50", 57.88934, 0.001),
            case("sugar-fraction", "2 8", 20.0),
            case("sugar-solution", "10 20", 2.0),
            case("glucose", "1", 1.05263, 0.00003),
            case("glucose-reverse", "2", 1.9, 0.00003),
            case("hydromodule", "2 8", 4.0),
            case("hydromodule-water", "2 4", 8.0),
            case("hydromodule-mass", "25 4", 6.25),
            case("ingredient-volume", "3 1,5", 2.0),
            case("brix-sg", "10", 1.0399719495),
            case("sg-brix", "1.0399719495", 10.0, 0.000001),
            case("ferment-abv", "1.050 1.010", 5.25),
            case("attenuation", "1.050 1.010", 80.0),
            case("alcoholometer", "40 20", 40.0),
            case("hydrometer", "900 30 25", 899.775),
            case("refractometer", "20 8 1.04", 1.00783013),
            case("temperature-c", "100", 212.0),
            case("temperature-f", "32", 0.0),
            case("temperature-k", "273,15", 0.0),
            case("pressure", "100", 1.0),
            case("uncertainty", "3 4", 5.0),
            case("balance", "10 2 6", 2.0),
            case("fraction", "1 40 5 20", 0.4),
            case("loss", "5 20 1 40", 0.6),
            case("plan", "10 8", -2.0),
            case("flow", "1,5 30", 3.0),
            case("process-time", "10 4", 2.5),
            case("cooling", "2 30", 60.0),
            case("energy", "2 3", 6.0),
            case("syrup", "2 50", 2.0),
            case("scale", "9 3 2", 6.0),
            case("concentration", "50 2", 25.0),
            case("cylinder", "20 10", Math.PI),
            case("box", "10 20 30", 6.0),
            case("fill", "30 15", 50.0),
            case("horizontal", "20 10 10", Math.PI / 2),
            case("volume-units", "1,5", 1500.0),
            case("mass-units", "1", 1000.0),
            case("ingredient-cost", "2,5 40", 100.0),
            case("batch-cost", "100 5 40", 20.0),
            case("equipment-cost", "1000 100 300 10", 30.0)
        )

        private fun case(id: String, inputs: String, result: Double, tolerance: Double = 1e-7): Array<Any> =
            arrayOf(id, inputs, result, tolerance)
    }
}
