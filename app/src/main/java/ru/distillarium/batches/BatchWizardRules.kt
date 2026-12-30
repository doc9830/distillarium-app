package ru.distillarium.batches

import java.util.Locale
import kotlin.math.ceil
import kotlin.math.max
import ru.distillarium.calculators.CalcMath
import ru.distillarium.recipes.BeerGuide
import ru.distillarium.recipes.BeerHopAddition
import ru.distillarium.recipes.BeerMaltAmount
import ru.distillarium.recipes.BeerPreset
import ru.distillarium.recipes.GrainGuide
import ru.distillarium.recipes.GrainItem
import ru.distillarium.recipes.GrainScheme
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
        val carbonationSugarKg: Double,
        val sparkling: Boolean,
        val vesselL: Double,
    )

    data class GrainPlan(
        val grain: GrainItem,
        val amountKg: Double,
        val hydromodule: Double,
        val waterL: Double,
        val totalVolumeL: Double,
        val starchKg: Double,
        val sugarKg: Double,
        val expectedAbv: Double,
        val estimatedGravity: Double,
        val estimatedPlato: Double,
        val vesselL: Double,
        val scheme: GrainScheme,
    )

    data class BeerPlan(
        val preset: BeerPreset,
        val volumeL: Double,
        val efficiencyPct: Double,
        val attenuationPct: Double,
        val totalMaltKg: Double,
        val totalHopGrams: Double,
        val og: Double,
        val fg: Double,
        val expectedAbv: Double,
        val srm: Double,
        val ebc: Double,
        val ibu: Double,
        val mashWaterL: Double,
        val spargeWaterL: Double,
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
        val carbonationSugarKg = finalVolumeL * style.carbonationSugarGPerL / 1000.0
        val sparkling = style.carbonationSugarGPerL > 0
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
            carbonationSugarKg = carbonationSugarKg,
            sparkling = sparkling,
            vesselL = vesselL,
        )
    }

    fun grain(
        guide: GrainGuide,
        grainId: String,
        amountKg: Double,
        hydromodule: Double,
        schemeId: String,
    ): GrainPlan {
        val grain = guide.grains.firstOrNull { it.id == grainId }
            ?: throw IllegalArgumentException("Зерно не выбрано")
        val scheme = guide.schemes.firstOrNull { it.id == schemeId }
            ?: throw IllegalArgumentException("Схема затора не выбрана")
        require(amountKg.isFinite() && amountKg > 0) { "Масса зерна должна быть больше нуля" }
        require(hydromodule.isFinite() && hydromodule > 0) { "Гидромодуль должен быть больше нуля" }
        val water = amountKg * hydromodule
        val total = water + amountKg * 0.35
        val starch = amountKg * grain.starchPct / 100.0
        val sugar = starch * 1.05
        val theoreticalPlato = sugar / (water + sugar) * 100.0
        val gravity = gravityFromPlato(theoreticalPlato)
        val vessel = ceil(total * 1.25 / 5.0) * 5.0
        return GrainPlan(
            grain = grain,
            amountKg = amountKg,
            hydromodule = hydromodule,
            waterL = water,
            totalVolumeL = total,
            starchKg = starch,
            sugarKg = sugar,
            expectedAbv = sugar * ALCOHOL_L_PER_KG / total * 100.0,
            estimatedGravity = gravity,
            estimatedPlato = plato(gravity),
            vesselL = vessel,
            scheme = scheme,
        )
    }

    fun beer(
        guide: BeerGuide,
        presetId: String,
        maltAmounts: Map<String, Double>,
        hopAdditions: List<BeerHopAddition>,
        volumeL: Double,
        efficiencyPct: Double,
        attenuationPct: Double,
    ): BeerPlan {
        val preset = guide.presets.firstOrNull { it.id == presetId }
            ?: throw IllegalArgumentException("Стиль пива не выбран")
        require(volumeL.isFinite() && volumeL > 0) { "Объём должен быть больше нуля" }
        require(efficiencyPct.isFinite() && efficiencyPct in 30.0..100.0) {
            "КПД должен быть в пределах 30–100 %"
        }
        require(attenuationPct.isFinite() && attenuationPct in 30.0..100.0) {
            "Сбраживаемость должна быть в пределах 30–100 %"
        }
        val malts = maltAmounts.filterValues { it > 0.0 }
        val totalMaltKg = malts.values.sum()
        require(totalMaltKg > 0) { "Нужен хотя бы один солод" }
        var points = 0.0
        var colorWeighted = 0.0
        malts.forEach { (maltId, kg) ->
            val malt = guide.malts.firstOrNull { it.id == maltId }
                ?: throw IllegalArgumentException("Неизвестный солод: $maltId")
            points += kg * malt.potential
            colorWeighted += kg * malt.colorEbc
        }
        val og = 1.0 + points * 8.3454 * efficiencyPct / 100.0 / volumeL / 1000.0
        val fg = 1.0 + (og - 1.0) * (1.0 - attenuationPct / 100.0)
        val abv = (og - fg) * 131.25
        val mcu = colorWeighted / volumeL * 4.2362
        val srm = if (mcu > 0) 1.4922 * Math.pow(mcu, 0.6859) else 0.0
        val ebc = srm * 1.97
        var ibu = 0.0
        hopAdditions.filter { it.grams > 0 && it.minutes >= 0 }.forEach { addition ->
            val hop = guide.hops.firstOrNull { it.id == addition.hopId }
                ?: throw IllegalArgumentException("Неизвестный хмель: ${addition.hopId}")
            val bigness = 1.65 * Math.pow(0.000125, og - 1.0)
            val utilization = (1.0 - Math.exp(-0.04 * addition.minutes)) / 4.15 * bigness
            ibu += addition.grams * hop.alphaPct / 100.0 * utilization * 1000.0 / volumeL
        }
        val mashWater = totalMaltKg * 3.0
        val sparge = max(0.0, volumeL * 1.1 + totalMaltKg * 0.8 - mashWater)
        return BeerPlan(
            preset = preset,
            volumeL = volumeL,
            efficiencyPct = efficiencyPct,
            attenuationPct = attenuationPct,
            totalMaltKg = totalMaltKg,
            totalHopGrams = hopAdditions.sumOf { it.grams },
            og = og,
            fg = fg,
            expectedAbv = abv,
            srm = srm,
            ebc = ebc,
            ibu = ibu,
            mashWaterL = mashWater,
            spargeWaterL = sparge,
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
            schemeId = null,
            presetId = null,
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
            "{carbonationSugar}" to compact(plan.carbonationSugarKg),
            "{product}" to (productName?.takeIf { it.isNotBlank() } ?: "выбранные винные дрожжи"),
        )
        return resolve(
            guide = guide,
            steps = steps,
            replacements = replacements,
            yeastId = yeastId,
            styleId = plan.style.id,
            baseMode = plan.base.mode,
            schemeId = null,
            presetId = null,
            onSkins = plan.onSkins,
        )
    }

    fun resolveGrainSteps(
        guide: RecipeGuide?,
        steps: List<RecipeStep>,
        plan: GrainPlan?,
        yeastId: String?,
        productName: String?,
    ): List<RecipeStep> {
        if (guide == null || plan == null) return steps
        val replacements = mapOf(
            "{grain}" to plan.grain.title,
            "{grainAmount}" to compact(plan.amountKg),
            "{hydromodule}" to compact(plan.hydromodule),
            "{water}" to compact(plan.waterL),
            "{total}" to compact(plan.totalVolumeL),
            "{vessel}" to compact(plan.vesselL),
            "{scheme}" to plan.scheme.title,
            "{product}" to (productName?.takeIf { it.isNotBlank() } ?: "выбранные дрожжи"),
        )
        return resolve(
            guide = guide,
            steps = steps,
            replacements = replacements,
            yeastId = yeastId,
            styleId = null,
            baseMode = null,
            schemeId = plan.scheme.id,
            presetId = null,
            onSkins = null,
        )
    }

    fun resolveBeerSteps(
        guide: RecipeGuide?,
        steps: List<RecipeStep>,
        plan: BeerPlan?,
        yeastId: String?,
        productName: String?,
    ): List<RecipeStep> {
        if (guide == null || plan == null) return steps
        val replacements = mapOf(
            "{preset}" to plan.preset.title,
            "{volume}" to compact(plan.volumeL),
            "{malt}" to compact(plan.totalMaltKg),
            "{og}" to decimal(plan.og, 3),
            "{fg}" to decimal(plan.fg, 3),
            "{abv}" to decimal(plan.expectedAbv, 1),
            "{ebc}" to decimal(plan.ebc, 0),
            "{srm}" to decimal(plan.srm, 0),
            "{ibu}" to decimal(plan.ibu, 0),
            "{attenuation}" to compact(plan.attenuationPct),
            "{mashWater}" to compact(plan.mashWaterL),
            "{spargeWater}" to compact(plan.spargeWaterL),
            "{product}" to (productName?.takeIf { it.isNotBlank() } ?: "выбранные пивные дрожжи"),
        )
        return resolve(
            guide = guide,
            steps = steps,
            replacements = replacements,
            yeastId = yeastId,
            styleId = null,
            baseMode = null,
            schemeId = null,
            presetId = plan.preset.id,
            onSkins = null,
        )
    }

    private fun resolve(
        guide: RecipeGuide,
        steps: List<RecipeStep>,
        replacements: Map<String, String>,
        yeastId: String?,
        styleId: String?,
        baseMode: String?,
        schemeId: String?,
        presetId: String?,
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
                .filter { matches(it, yeastId, styleId, baseMode, schemeId, presetId, onSkins) }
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
        schemeId: String?,
        presetId: String?,
        onSkins: Boolean?,
    ): Boolean {
        if (variant.yeastIds.isNotEmpty() && yeastId !in variant.yeastIds) return false
        if (variant.styles.isNotEmpty() && styleId !in variant.styles) return false
        if (variant.baseModes.isNotEmpty() && baseMode !in variant.baseModes) return false
        if (variant.schemes.isNotEmpty() && schemeId !in variant.schemes) return false
        if (variant.presets.isNotEmpty() && presetId !in variant.presets) return false
        if (variant.onSkins != null && variant.onSkins != onSkins) return false
        return true
    }

    private fun specificity(variant: RecipeStepVariant): Int =
        (if (variant.yeastIds.isNotEmpty()) 1 else 0) +
            (if (variant.styles.isNotEmpty()) 1 else 0) +
            (if (variant.baseModes.isNotEmpty()) 1 else 0) +
            (if (variant.schemes.isNotEmpty()) 1 else 0) +
            (if (variant.presets.isNotEmpty()) 1 else 0) +
            (if (variant.onSkins != null) 1 else 0)

    private fun compact(value: Double): String {
        val text = String.format(Locale.forLanguageTag("ru"), "%.2f", value)
        return text.trimEnd('0').trimEnd(',')
    }

    private fun decimal(value: Double, digits: Int): String =
        String.format(Locale.forLanguageTag("ru"), "%.${digits}f", value)
}
