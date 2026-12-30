package ru.distillarium.recipes

import ru.distillarium.batches.BatchKind

data class RecipeIngredient(
    val name: String,
    val amount: String,
)

data class RecipeExpected(
    val volume: Double? = null,
    val abv: Double? = null,
    val note: String? = null,
)

data class RecipeStep(
    val title: String,
    val afterDays: Int = 0,
    val wikiId: String? = null,
    val description: String? = null,
    val key: String? = null,
)

data class RecipeTip(
    val title: String,
    val text: String,
)

data class YeastOption(
    val id: String,
    val title: String,
    val short: String,
    val description: String,
    val temperature: String,
    val attenuation: Double = 75.0,
)

data class YeastProduct(
    val name: String,
    val yeastId: String,
    val group: String,
    val note: String,
)

data class RecipeStepVariant(
    val stepKey: String,
    val yeastIds: List<String> = emptyList(),
    val styles: List<String> = emptyList(),
    val baseModes: List<String> = emptyList(),
    val schemes: List<String> = emptyList(),
    val presets: List<String> = emptyList(),
    val onSkins: Boolean? = null,
    val hidden: Boolean = false,
    val title: String? = null,
    val description: String? = null,
)

data class WineBase(
    val id: String,
    val title: String,
    val group: String,
    val mode: String,
    val sugarPct: Double,
    val yieldLPerKg: Double,
    val skins: Boolean,
    val defaultOnSkins: Boolean,
    val wildYeast: Boolean,
    val note: String,
)

data class WineStyle(
    val id: String,
    val title: String,
    val short: String,
    val description: String,
    val residualSugar: String,
    val sweetenSugarGPerL: Double = 0.0,
    val fortifyTargetAbv: Double? = null,
    val carbonationSugarGPerL: Double = 0.0,
)

data class WineGuide(
    val bases: List<WineBase>,
    val defaultBase: String,
    val targetPlatos: List<Double>,
    val defaultTargetPlato: Double,
    val defaultAmountKg: Double,
    val concentrateDefaultKg: Double,
    val concentrateDefaultPlato: Double,
    val styles: List<WineStyle>,
    val defaultStyle: String,
    val spiritAbv: Double = 40.0,
)

data class GrainItem(
    val id: String,
    val title: String,
    val group: String,
    val starchPct: Double,
    val note: String,
)

data class GrainScheme(
    val id: String,
    val title: String,
    val short: String,
    val description: String,
    val temperature: String,
)

data class GrainGuide(
    val grains: List<GrainItem>,
    val defaultGrain: String,
    val defaultAmountKg: Double,
    val hydromodules: List<Double>,
    val defaultHydromodule: Double,
    val schemes: List<GrainScheme>,
    val defaultScheme: String,
)

data class BeerMalt(
    val id: String,
    val title: String,
    val group: String,
    val potential: Double,
    val colorEbc: Double,
    val note: String,
)

data class BeerHop(
    val id: String,
    val title: String,
    val group: String,
    val alphaPct: Double,
    val note: String,
)

data class BeerMaltAmount(
    val maltId: String,
    val kg: Double,
)

data class BeerHopAddition(
    val hopId: String,
    val grams: Double,
    val minutes: Int,
)

data class BeerPreset(
    val id: String,
    val title: String,
    val short: String,
    val description: String,
    val style: String,
    val malts: List<BeerMaltAmount>,
    val hops: List<BeerHopAddition>,
    val defaultYeast: String?,
)

data class BeerGuide(
    val malts: List<BeerMalt>,
    val hops: List<BeerHop>,
    val presets: List<BeerPreset>,
    val defaultPreset: String,
    val defaultVolumeL: Double,
    val defaultEfficiency: Double,
)

/**
 * Интерактивный помощник постановки партии: сахарная брага, вино/сидр,
 * зерновая брага или пиво.
 */
data class RecipeGuide(
    val kind: String,
    val sugarDefaultKg: Double = 0.0,
    val sugarMinKg: Double = 0.0,
    val sugarMaxKg: Double = 0.0,
    val hydromodules: List<Double> = emptyList(),
    val defaultHydromodule: Double = 0.0,
    val tips: List<RecipeTip> = emptyList(),
    val defaultYeast: String? = null,
    val yeasts: List<YeastOption> = emptyList(),
    val yeastProducts: List<YeastProduct> = emptyList(),
    val stepVariants: List<RecipeStepVariant> = emptyList(),
    val wine: WineGuide? = null,
    val grain: GrainGuide? = null,
    val beer: BeerGuide? = null,
)

/**
 * Шаблон рецепта из контент-пакета. При создании партии значения копируются:
 * последующее обновление шаблона не меняет историю пользователя.
 */
data class RecipeTemplate(
    val id: String,
    val title: String,
    val short: String,
    val kind: BatchKind,
    val volume: Double,
    val expected: RecipeExpected = RecipeExpected(),
    val ingredients: List<RecipeIngredient> = emptyList(),
    val steps: List<RecipeStep> = emptyList(),
    val guide: RecipeGuide? = null,
)
