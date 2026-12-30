package ru.distillarium.batches

import java.util.Locale
import kotlin.math.ceil
import kotlin.math.max
import ru.distillarium.calculators.CalcMath
import ru.distillarium.recipes.RecipeGuide
import ru.distillarium.recipes.RecipeStep
import ru.distillarium.recipes.RecipeStepVariant
import ru.distillarium.recipes.WineBase
import ru.distillarium.recipes.WineGuide
import ru.distillarium.recipes.WineStyle
import ru.distillarium.recipes.YeastProduct

/**
 * Расчёты пошаговых мастеров партии. Чистые функции без Android:
 * сахарная брага и вино проверяются обычными unit-тестами.
 */
object BatchWizardRules {
    private const val SUGAR_VOLUME_L_PER_KG = 0.62
    private const val ALCOHOL_L_PER_KG = 0.6
    private const val WATER_DENSITY = 0.9982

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

    data class WinePlan(
        val base: WineBase,
        val amountKg: Double,
        val juiceL: Double,
        val measuredPlato: Double,
        val targetPlato: Double,
        val addedSugarKg: Double,
        val addedWaterL: Double,
        val finalVolumeL: Double,
        val sugarKg: Double,
        val expectedAbv: Double,
        val estimatedGravity: Double,
        val estimatedPlato: Double,
        val onSkins: Boolean,
        val style: WineStyle,
        val sweetenSugarKg: Double,
        val fortifySpiritL: Double?,
        val fortifyTargetAbv: Double?,
        val vesselL: Double,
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

    /**
     * Расчёт винного сусла: приводит сок или концентрированное сусло
     * к целевой плотности 24–25 °Plato сахаром либо водой.
     */
    fun wine(
        guide: WineGuide,
        baseId: String,
        amountKg: Double,
        measuredPlato: Double,
        targetPlato: Double,
        onSkins: Boolean,
        styleId: String,
    ): WinePlan {
        val base = guide.bases.firstOrNull { it.id == baseId }
            ?: throw IllegalArgumentException("Основа не выбрана")
        val style = guide.styles.firstOrNull { it.id == styleId }
            ?: throw IllegalArgumentException("Стиль вина не выбран")
        require(amountKg.isFinite() && amountKg > 0) { "Количество сырья должно быть больше нуля" }
        require(measuredPlato.isFinite() && measuredPlato in 0.0..90.0) {
            "Плотность должна быть в пределах 0–90 °Plato"
        }
        require(targetPlato.isFinite() && targetPlato > 0 && targetPlato < 90.0) {
            "Целевая плотность некорректна"
        }
        require(targetPlato in guide.targetPlatos) { "Целевая плотность не поддерживается" }

        val targetGravity = gravityFromPlato(targetPlato)
        val juiceL: Double
        val addedSugarKg: Double
        val addedWaterL: Double
        val finalVolumeL: Double
        val finalSugarKg: Double
        if (base.mode == "concentrate") {
            juiceL = 0.0
            val sugar = amountKg * measuredPlato / 100.0
            require(sugar > 0) { "В концентрированном сусле должен быть сахар" }
            val targetMass = sugar / (targetPlato / 100.0)
            val addedMass = max(0.0, targetMass - amountKg)
            addedSugarKg = 0.0
            addedWaterL = addedMass / WATER_DENSITY
            finalVolumeL = targetMass / targetGravity
            finalSugarKg = sugar
        } else {
            juiceL = amountKg * base.yieldLPerKg
            val measuredGravity = gravityFromPlato(measuredPlato)
            val mustMass = juiceL * measuredGravity
            val initialSugar = mustMass * measuredPlato / 100.0
            val waterMass = mustMass - initialSugar
            if (measuredPlato < targetPlato) {
                val targetSugar = waterMass * targetPlato / (100.0 - targetPlato)
                addedSugarKg = max(0.0, targetSugar - initialSugar)
                addedWaterL = 0.0
                finalSugarKg = targetSugar
                finalVolumeL = (waterMass + targetSugar) / targetGravity
            } else if (measuredPlato > targetPlato) {
                val targetMass = initialSugar / (targetPlato / 100.0)
                val addedWaterKg = max(0.0, targetMass - mustMass)
                addedSugarKg = 0.0
                addedWaterL = addedWaterKg / WATER_DENSITY
                finalSugarKg = initialSugar
                finalVolumeL = targetMass / targetGravity
            } else {
                addedSugarKg = 0.0
                addedWaterL = 0.0
                finalSugarKg = initialSugar
                finalVolumeL = juiceL
            }
        }

        val expectedAbv = finalSugarKg * ALCOHOL_L_PER_KG / finalVolumeL * 100.0
        val sweetenSugarKg = finalVolumeL * style.sweetenSugarGPerL / 1000.0
        val fortifyTarget = style.fortifyTargetAbv
        val fortifySpiritL = fortifyTarget?.let { target ->
            require(guide.spiritAbv > target) { "Крепость спирта для крепления слишком низкая" }
            max(0.0, finalVolumeL * (target - expectedAbv) / (guide.spiritAbv - target))
        }
        val headroom = if (onSkins) 1.30 else 1.15
        val vesselL = ceil(finalVolumeL * headroom / 5.0) * 5.0
        return WinePlan(
            base = base,
            amountKg = amountKg,
            juiceL = juiceL,
            measuredPlato = measuredPlato,
            targetPlato = targetPlato,
            addedSugarKg = addedSugarKg,
            addedWaterL = addedWaterL,
            finalVolumeL = finalVolumeL,
            sugarKg = finalSugarKg,
            expectedAbv = expectedAbv,
            estimatedGravity = targetGravity,
            estimatedPlato = plato(targetGravity),
            onSkins = onSkins,
            style = style,
            sweetenSugarKg = sweetenSugarKg,
            fortifySpiritL = fortifySpiritL,
            fortifyTargetAbv = fortifyTarget,
            vesselL = vesselL,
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

    fun productsForYeast(guide: RecipeGuide, yeastId: String?): List<YeastProduct> {
        if (yeastId == null) return emptyList()
        return guide.yeastProducts.filter { it.yeastId == yeastId }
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
        return resolve(
            guide = recipeGuide,
            steps = steps,
            replacements = replacements,
            yeastId = yeastId,
            styleId = null,
            baseMode = null,
            onSkins = null,
        )
    }

    fun resolveWineSteps(
        guide: RecipeGuide?,
        steps: List<RecipeStep>,
        plan: WinePlan?,
        yeastId: String?,
        productName: String?,
    ): List<RecipeStep> {
        if (guide == null || plan == null) return steps
        val adjust = when {
            plan.addedSugarKg > 0.005 ->
                "добавьте ${compact(plan.addedSugarKg)} кг сахара"
            plan.addedWaterL > 0.005 ->
                "добавьте ${compact(plan.addedWaterL)} л воды"
            else -> "ничего добавлять не нужно"
        }
        val replacements = mapOf(
            "{base}" to plan.base.title,
            "{baseAmount}" to compact(plan.amountKg),
            "{juice}" to compact(plan.juiceL),
            "{measuredPlato}" to compact(plan.measuredPlato),
            "{water}" to compact(plan.addedWaterL),
            "{sugar}" to compact(plan.addedSugarKg),
            "{adjust}" to adjust,
            "{targetPlato}" to compact(plan.targetPlato),
            "{targetSG}" to decimal(plan.estimatedGravity, 3),
            "{expectedAbv}" to decimal(plan.expectedAbv, 1),
            "{style}" to plan.style.title,
            "{residualSugar}" to plan.style.residualSugar,
            "{vessel}" to compact(plan.vesselL),
            "{sweetenSugar}" to compact(plan.sweetenSugarKg),
            "{fortifySpirit}" to compact(plan.fortifySpiritL ?: 0.0),
            "{fortifyTarget}" to compact(plan.fortifyTargetAbv ?: 0.0),
            "{product}" to (productName?.takeIf { it.isNotBlank() } ?: "выбранные винные дрожжи"),
        )
        return resolve(
            guide = guide,
            steps = steps,
            replacements = replacements,
            yeastId = yeastId,
            styleId = plan.style.id,
            baseMode = plan.base.mode,
            onSkins = plan.onSkins,
        )
    }

    private fun resolve(
        guide: RecipeGuide,
        steps: List<RecipeStep>,
        replacements: Map<String, String>,
        yeastId: String?,
        styleId: String?,
        baseMode: String?,
        onSkins: Boolean?,
    ): List<RecipeStep> {
        fun apply(text: String): String =
            replacements.entries.fold(text) { value, (key, replacement) ->
                value.replace(key, replacement)
            }
        return steps.mapNotNull { step ->
            val key = step.key ?: return@mapNotNull step
            val variants = guide.stepVariants.filter { it.stepKey == key }
            if (variants.isEmpty()) return@mapNotNull step
            val chosen = variants
                .filter { matches(it, yeastId, styleId, baseMode, onSkins) }
                .maxByOrNull { specificity(it) }
                ?: return@mapNotNull step
            if (chosen.hidden) return@mapNotNull null
            step.copy(
                title = chosen.title?.let(::apply) ?: step.title,
                description = chosen.description?.let(::apply) ?: step.description,
            )
        }
    }

    private fun matches(
        variant: RecipeStepVariant,
        yeastId: String?,
        styleId: String?,
        baseMode: String?,
        onSkins: Boolean?,
    ): Boolean {
        if (variant.yeastIds.isNotEmpty() && yeastId !in variant.yeastIds) return false
        if (variant.styles.isNotEmpty() && styleId !in variant.styles) return false
        if (variant.baseModes.isNotEmpty() && baseMode !in variant.baseModes) return false
        if (variant.onSkins != null && variant.onSkins != onSkins) return false
        return true
    }

    private fun specificity(variant: RecipeStepVariant): Int =
        (if (variant.yeastIds.isNotEmpty()) 1 else 0) +
            (if (variant.styles.isNotEmpty()) 1 else 0) +
            (if (variant.baseModes.isNotEmpty()) 1 else 0) +
            (if (variant.onSkins != null) 1 else 0)

    private fun compact(value: Double): String {
        val text = String.format(Locale.forLanguageTag("ru"), "%.2f", value)
        return text.trimEnd('0').trimEnd(',')
    }

    private fun decimal(value: Double, digits: Int): String =
        String.format(Locale.forLanguageTag("ru"), "%.${digits}f", value)
}
