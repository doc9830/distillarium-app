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
    val title: String? = null,
    val description: String? = null,
)

/**
 * Интерактивный помощник постановки партии. Пока поддерживается только
 * сахарная брага: приложение считает воду по сахару и гидромодулю,
 * подбирает дрожжи и подставляет их в шаги.
 */
data class RecipeGuide(
    val kind: String,
    val sugarDefaultKg: Double,
    val sugarMinKg: Double,
    val sugarMaxKg: Double,
    val hydromodules: List<Double>,
    val defaultHydromodule: Double,
    val tips: List<RecipeTip> = emptyList(),
    val defaultYeast: String? = null,
    val yeasts: List<YeastOption> = emptyList(),
    val yeastProducts: List<YeastProduct> = emptyList(),
    val stepVariants: List<RecipeStepVariant> = emptyList(),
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
