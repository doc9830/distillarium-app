package ru.distillarium.batches

import ru.distillarium.calculators.CalcMath

/**
 * Расчёты пошагового мастера партии. Чистые функции без Android:
 * сахарную брагу можно проверить обычными unit-тестами.
 */
object BatchWizardRules {
    private const val SUGAR_VOLUME_L_PER_KG = 0.62
    private const val ALCOHOL_L_PER_KG = 0.6

    data class SugarWashPlan(
        val sugarKg: Double,
        val hydromodule: Double,
        val waterL: Double,
        val totalVolumeL: Double,
        val alcoholL: Double,
        val expectedAbv: Double,
        val estimatedGravity: Double,
        val estimatedPlato: Double,
    )

    fun sugarWash(sugarKg: Double, hydromodule: Double): SugarWashPlan {
        require(sugarKg.isFinite() && sugarKg > 0) { "Масса сахара должна быть больше нуля" }
        require(hydromodule.isFinite() && hydromodule > 0) { "Гидромодуль должен быть больше нуля" }
        val water = sugarKg * hydromodule
        val total = water + sugarKg * SUGAR_VOLUME_L_PER_KG
        val alcohol = sugarKg * ALCOHOL_L_PER_KG
        // Массовая доля сахара в сусле — практическая оценка начального °Plato.
        val theoreticalPlato = sugarKg / (water + sugarKg) * 100.0
        val gravity = CalcMath.sgFromPlato(theoreticalPlato)
        return SugarWashPlan(
            sugarKg = sugarKg,
            hydromodule = hydromodule,
            waterL = water,
            totalVolumeL = total,
            alcoholL = alcohol,
            expectedAbv = alcohol / total * 100.0,
            estimatedGravity = gravity,
            estimatedPlato = plato(gravity),
        )
    }

    fun plato(gravity: Double): Double = CalcMath.platoFromSg(gravity)

    fun gravityFromPlato(plato: Double): Double = CalcMath.sgFromPlato(plato)
}
