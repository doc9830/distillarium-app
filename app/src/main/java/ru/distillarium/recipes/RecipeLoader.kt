package ru.distillarium.recipes

import java.io.File
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import ru.distillarium.batches.BatchKind

/** Загружает шаблоны рецептов из content/recipes установленного пакета. */
object RecipeLoader {
    private val json = Json { ignoreUnknownKeys = true }

    fun load(contentDir: File): List<RecipeTemplate> {
        val directory = File(contentDir, "recipes")
        if (!directory.isDirectory) return emptyList()
        val recipes = directory.walkTopDown()
            .filter { it.isFile && it.extension.equals("json", ignoreCase = true) }
            .sortedBy { it.path }
            .map(::parse)
            .toList()
        val duplicates = recipes.groupBy { it.id }.filterValues { it.size > 1 }.keys
        require(duplicates.isEmpty()) { "Дубли id рецептов: ${duplicates.joinToString()}" }
        return recipes.sortedBy { it.title.lowercase() }
    }

    fun parse(file: File): RecipeTemplate {
        val root = try {
            json.parseToJsonElement(file.readText()).jsonObject
        } catch (error: Exception) {
            throw IllegalArgumentException(
                "Не удалось разобрать рецепт ${file.name}: ${error.message}",
                error,
            )
        }
        val id = root.string("id") ?: file.nameWithoutExtension
        val title = root.string("title")
            ?: throw IllegalArgumentException("В рецепте ${file.name} нет title")
        val short = root.string("short")
            ?: throw IllegalArgumentException("В рецепте ${file.name} нет short")
        val volume = root.number("volume")
            ?: throw IllegalArgumentException("В рецепте ${file.name} нет volume")
        require(volume > 0) { "В рецепте ${file.name} volume должен быть больше нуля" }
        val steps = root.array("steps").mapIndexed { index, element ->
            val step = element as? JsonObject
                ?: throw IllegalArgumentException(
                    "В рецепте ${file.name} шаг ${index + 1} не объект",
                )
            val stepTitle = step.string("title")
                ?: throw IllegalArgumentException(
                    "В рецепте ${file.name} у шага ${index + 1} нет title",
                )
            val afterDays = step.int("afterDays") ?: 0
            require(afterDays >= 0) {
                "В рецепте ${file.name} afterDays шага ${index + 1} отрицательный"
            }
            RecipeStep(
                title = stepTitle,
                afterDays = afterDays,
                wikiId = step.string("wikiId"),
                description = step.string("description"),
                key = step.string("key"),
            )
        }
        require(steps.isNotEmpty()) { "В рецепте ${file.name} нет шагов" }
        return RecipeTemplate(
            id = id,
            title = title,
            short = short,
            kind = BatchKind.fromStorage(root.string("type")),
            volume = volume,
            expected = root.objectOrNull("expected")?.let { expected ->
                RecipeExpected(
                    volume = expected.number("volume"),
                    abv = expected.number("abv"),
                    note = expected.string("note"),
                )
            } ?: RecipeExpected(),
            ingredients = root.array("ingredients").mapNotNull { element ->
                val item = element as? JsonObject ?: return@mapNotNull null
                val name = item.string("name") ?: return@mapNotNull null
                val amount = item.string("amount") ?: return@mapNotNull null
                RecipeIngredient(name, amount)
            },
            steps = steps,
            guide = root.objectOrNull("guide")?.let { parseGuide(it, file.name, steps) },
        )
    }

    private fun parseGuide(
        raw: JsonObject,
        fileName: String,
        steps: List<RecipeStep>,
    ): RecipeGuide? {
        val kind = raw.string("kind")
            ?: throw IllegalArgumentException("В рецепте $fileName у guide нет kind")
        if (kind != "sugar-wash") return null
        val sugar = raw.objectOrNull("sugar")
            ?: throw IllegalArgumentException("В рецепте $fileName у guide нет sugar")
        val sugarDefault = sugar.number("default")
            ?: throw IllegalArgumentException("В рецепте $fileName нет guide.sugar.default")
        val sugarMin = sugar.number("min")
            ?: throw IllegalArgumentException("В рецепте $fileName нет guide.sugar.min")
        val sugarMax = sugar.number("max")
            ?: throw IllegalArgumentException("В рецепте $fileName нет guide.sugar.max")
        require(sugarMin > 0 && sugarMax >= sugarMin && sugarDefault in sugarMin..sugarMax) {
            "В рецепте $fileName некорректный диапазон guide.sugar"
        }
        val hydromodules = raw.array("hydromodules").mapNotNull { element ->
            (element as? JsonPrimitive)?.doubleOrNull
        }
        require(hydromodules.isNotEmpty() && hydromodules.all { it > 0 }) {
            "В рецепте $fileName guide.hydromodules должен содержать положительные числа"
        }
        val defaultHydromodule = raw.number("defaultHydromodule")
            ?: throw IllegalArgumentException("В рецепте $fileName нет guide.defaultHydromodule")
        require(defaultHydromodule in hydromodules) {
            "В рецепте $fileName guide.defaultHydromodule не входит в hydromodules"
        }
        val tips = raw.array("tips").mapIndexed { index, element ->
            val tip = element as? JsonObject
                ?: throw IllegalArgumentException("В рецепте $fileName guide.tips[$index] не объект")
            val tipTitle = tip.string("title")
                ?: throw IllegalArgumentException("В рецепте $fileName у совета ${index + 1} нет title")
            val tipText = tip.string("text")
                ?: throw IllegalArgumentException("В рецепте $fileName у совета ${index + 1} нет text")
            RecipeTip(tipTitle, tipText)
        }
        val yeasts = raw.array("yeasts").mapIndexed { index, element ->
            val item = element as? JsonObject
                ?: throw IllegalArgumentException("В рецепте $fileName guide.yeasts[$index] не объект")
            val yeastId = item.string("id")
                ?: throw IllegalArgumentException("В рецепте $fileName у дрожжей ${index + 1} нет id")
            YeastOption(
                id = yeastId,
                title = item.string("title")
                    ?: throw IllegalArgumentException("В рецепте $fileName у дрожжей $yeastId нет title"),
                short = item.string("short")
                    ?: throw IllegalArgumentException("В рецепте $fileName у дрожжей $yeastId нет short"),
                description = item.string("description")
                    ?: throw IllegalArgumentException("В рецепте $fileName у дрожжей $yeastId нет description"),
                temperature = item.string("temperature")
                    ?: throw IllegalArgumentException("В рецепте $fileName у дрожжей $yeastId нет temperature"),
            )
        }
        val yeastIds = yeasts.map { it.id }
        require(yeastIds.size == yeastIds.toSet().size) {
            "В рецепте $fileName повторяются id дрожжей"
        }
        val defaultYeast = raw.string("defaultYeast")
        if (defaultYeast != null) {
            require(defaultYeast in yeastIds) {
                "В рецепте $fileName defaultYeast не найден среди yeasts"
            }
        }
        val yeastProducts = raw.array("yeastProducts").mapIndexed { index, element ->
            val item = element as? JsonObject
                ?: throw IllegalArgumentException("В рецепте $fileName guide.yeastProducts[$index] не объект")
            val productYeast = item.string("yeastId")
            require(productYeast != null && productYeast in yeastIds) {
                "В рецепте $fileName yeastProducts[$index] ссылается на неизвестные дрожжи"
            }
            val group = item.string("group")
            require(group in setOf("6", "8-10", "25", "50")) {
                "В рецепте $fileName yeastProducts[$index] содержит неизвестную группу"
            }
            YeastProduct(
                name = item.string("name")
                    ?: throw IllegalArgumentException("В рецепте $fileName у продукта ${index + 1} нет name"),
                yeastId = productYeast,
                group = group!!,
                note = item.string("note").orEmpty(),
            )
        }
        val stepKeys = steps.mapNotNull { it.key }.toSet()
        val stepVariants = raw.array("stepVariants").mapIndexed { index, element ->
            val item = element as? JsonObject
                ?: throw IllegalArgumentException("В рецепте $fileName guide.stepVariants[$index] не объект")
            val stepKey = item.string("stepKey")
            require(stepKey != null && stepKey in stepKeys) {
                "В рецепте $fileName stepVariants[$index] ссылается на неизвестный шаг"
            }
            val variantYeasts = item.array("yeasts").mapNotNull { yeast ->
                (yeast as? JsonPrimitive)?.contentOrNull
            }
            require(variantYeasts.all { it in yeastIds }) {
                "В рецепте $fileName stepVariants[$index] ссылается на неизвестные дрожжи"
            }
            val title = item.string("title")
            val description = item.string("description")
            require(title != null || description != null) {
                "В рецепте $fileName stepVariants[$index] пустой вариант шага"
            }
            RecipeStepVariant(
                stepKey = stepKey!!,
                yeastIds = variantYeasts,
                title = title,
                description = description,
            )
        }
        return RecipeGuide(
            kind = kind,
            sugarDefaultKg = sugarDefault,
            sugarMinKg = sugarMin,
            sugarMaxKg = sugarMax,
            hydromodules = hydromodules.distinct(),
            defaultHydromodule = defaultHydromodule,
            tips = tips,
            defaultYeast = defaultYeast,
            yeasts = yeasts,
            yeastProducts = yeastProducts,
            stepVariants = stepVariants,
        )
    }

    private fun JsonObject.string(key: String): String? =
        (this[key] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }

    private fun JsonObject.number(key: String): Double? =
        (this[key] as? JsonPrimitive)?.doubleOrNull

    private fun JsonObject.int(key: String): Int? =
        (this[key] as? JsonPrimitive)?.intOrNull

    private fun JsonObject.objectOrNull(key: String): JsonObject? =
        this[key] as? JsonObject

    private fun JsonObject.array(key: String): JsonArray =
        (this[key] as? JsonArray) ?: JsonArray(emptyList())
}
