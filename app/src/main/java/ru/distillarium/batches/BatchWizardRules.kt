package ru.distillarium.batches

import java.util.Locale
import kotlin.math.ceil
import ru.distillarium.calculators.CalcMath
import ru.distillarium.recipes.RecipeGuide
import ru.distillarium.recipes.RecipeStep
import ru.distillarium.recipes.YeastProduct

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

    /** Группа фасовки турбо-дрожжей по количеству сахара. */
    fun sugarGroup(sugarKg: Double): String = when {
        sugarKg <= 7.0 -> "6"
        sugarKg <= 12.0 -> "8-10"
        sugarKg <= 30.0 -> "25"
        else -> "50"
    }

    fun recommendedProducts(
        guide: RecipeGuide,
        sugarKg: Double,
        yeastId: String?,
    ): List<YeastProduct> {
        if (yeastId == null) return emptyList()
        val group = sugarGroup(sugarKg)
        return guide.yeastProducts.filter { it.yeastId == yeastId && it.group == group }
    }

    /**
     * Подставляет параметры и выбранные дрожжи в шаги рецепта.
     * Для каждого шага берётся самый конкретный вариант из guide.stepVariants.
     */
    fun resolveSteps(
        recipeGuide: RecipeGuide?,
        steps: List<RecipeStep>,
        plan: SugarWashPlan?,
        yeastId: String?,
        productName: String?,
    ): List<RecipeStep> {
        if (recipeGuide == null || plan == null) return steps
        val headroom = if (yeastId == "turbo") 1.15 else 1.30
        val vessel = ceil(plan.totalVolumeL * headroom / 5.0) * 5.0
        val replacements = mapOf(
            "{sugar}" to compact(plan.sugarKg),
            "{water}" to compact(plan.waterL),
            "{total}" to compact(plan.totalVolumeL),
            "{vessel}" to compact(vessel),
            "{product}" to (productName?.takeIf { it.isNotBlank() } ?: "сухие турбо-дрожжи"),
        )
        fun apply(text: String): String =
            replacements.entries.fold(text) { value, (key, replacement) ->
                value.replace(key, replacement)
            }
        return steps.map { step ->
            val key = step.key ?: return@map step
            val variants = recipeGuide.stepVariants.filter { it.stepKey == key }
            if (variants.isEmpty()) return@map step
            val specific = variants.firstOrNull { yeastId != null && yeastId in it.yeastIds }
            val generic = variants.firstOrNull { it.yeastIds.isEmpty() }
            val chosen = specific ?: generic ?: return@map step
            step.copy(
                title = chosen.title?.let(::apply) ?: step.title,
                description = chosen.description?.let(::apply) ?: step.description,
            )
        }
    }

    private fun compact(value: Double): String {
        val text = String.format(Locale.forLanguageTag("ru"), "%.2f", value)
        return text.trimEnd('0').trimEnd(',')
    }
}
