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

/**
 * Интерактивный помощник постановки партии: сахарная брага или вино.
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
