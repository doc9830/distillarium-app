package ru.distillarium.batches

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.distillarium.recipes.RecipeGuide
import ru.distillarium.recipes.RecipeStep
import ru.distillarium.recipes.RecipeStepVariant
import ru.distillarium.recipes.WineBase
import ru.distillarium.recipes.WineGuide
import ru.distillarium.recipes.WineStyle
import ru.distillarium.recipes.YeastOption
import ru.distillarium.recipes.YeastProduct

class BatchWizardRulesTest {
    @Test
    fun sugarWashCalculatesWaterVolumeStrengthAndPlato() {
        val plan = BatchWizardRules.sugarWash(sugarKg = 6.0, hydromodule = 3.5)

        assertEquals(21.0, plan.waterL, 1e-9)
        assertEquals(24.72, plan.totalVolumeL, 1e-9)
        assertEquals(3.6, plan.alcoholL, 1e-9)
        assertEquals(14.563, plan.expectedAbv, 0.01)
        assertEquals(22.22, plan.estimatedPlato, 0.05)
        assertTrue(plan.estimatedGravity in 1.085..1.100)
    }

    @Test
    fun hydromoduleChangesWaterAndStrength() {
        val rich = BatchWizardRules.sugarWash(6.0, 3.0)
        val light = BatchWizardRules.sugarWash(6.0, 4.0)

        assertEquals(18.0, rich.waterL, 1e-9)
        assertEquals(24.0, light.waterL, 1e-9)
        assertTrue(rich.expectedAbv > light.expectedAbv)
        assertTrue(rich.estimatedGravity > light.estimatedGravity)
    }

    @Test
    fun platoAndGravityConvertBothWays() {
        val gravity = BatchWizardRules.gravityFromPlato(22.2)
        assertEquals(1.09, gravity, 0.005)
        assertEquals(22.2, BatchWizardRules.plato(gravity), 0.05)
    }

    @Test
    fun turboProductsMatchSugarGroup() {
        val guide = guideFixture()
        val plan6 = BatchWizardRules.sugarWash(6.0, 3.5)
        val plan25 = BatchWizardRules.sugarWash(25.0, 3.5)

        assertEquals("6", BatchWizardRules.sugarGroup(6.0))
        assertEquals("8-10", BatchWizardRules.sugarGroup(9.0))
        assertEquals("25", BatchWizardRules.sugarGroup(25.0))
        assertEquals("50", BatchWizardRules.sugarGroup(50.0))
        assertEquals(
            listOf("Product 6"),
            BatchWizardRules.recommendedProducts(guide, plan6.sugarKg, "turbo").map { it.name },
        )
        assertEquals(
            listOf("Product 25"),
            BatchWizardRules.recommendedProducts(guide, plan25.sugarKg, "turbo").map { it.name },
        )
        assertTrue(BatchWizardRules.recommendedProducts(guide, plan6.sugarKg, "spirit").isEmpty())
    }

    @Test
    fun resolvedStepsDependOnYeastAndFillPlaceholders() {
        val guide = guideFixture()
        val plan = BatchWizardRules.sugarWash(6.0, 3.5)
        val steps = listOf(
            RecipeStep("Подготовить", key = "prepare", description = "Ёмкость {vessel} л"),
            RecipeStep("Внести дрожжи", key = "yeast", description = "Базовый текст"),
            RecipeStep("Замер", key = "measure"),
        )

        val turbo = BatchWizardRules.resolveSteps(guide, steps, plan, "turbo", "Product 6")
        val spirit = BatchWizardRules.resolveSteps(guide, steps, plan, "spirit", null)

        assertEquals("Ёмкость 30 л", turbo[0].description)
        assertEquals("Всыпьте Product 6. Пены мало.", turbo[1].description)
        assertTrue(spirit[0].description!!.contains("35 л"))
        assertEquals("Активируйте дрожжи.", spirit[1].description)
        assertNull(spirit[2].description)
    }

    @Test
    fun wineFruitJuiceIsAdjustedWithSugarOrWaterToTargetPlato() {
        val guide = wineGuideFixture().wine!!
        val sweet = BatchWizardRules.wine(
            guide = guide,
            baseId = "grapes",
            amountKg = 20.0,
            measuredPlato = 21.0,
            targetPlato = 24.0,
            onSkins = true,
            styleId = "dry",
        )
        assertEquals(14.0, sweet.juiceL, 1e-9)
        assertTrue(sweet.addedSugarKg > 0.0)
        assertEquals(0.0, sweet.addedWaterL, 1e-9)
        assertEquals(24.0, sweet.estimatedPlato, 0.05)
        assertTrue(sweet.expectedAbv in 14.0..16.0)
        assertTrue(sweet.vesselL >= 20.0)

        val diluted = BatchWizardRules.wine(
            guide = guide,
            baseId = "grapes",
            amountKg = 20.0,
            measuredPlato = 26.0,
            targetPlato = 24.0,
            onSkins = false,
            styleId = "dry",
        )
        assertEquals(0.0, diluted.addedSugarKg, 1e-9)
        assertTrue(diluted.addedWaterL > 0.0)
        assertTrue(diluted.estimatedGravity in 1.095..1.105)
    }

    @Test
    fun wineConcentrateIsDilutedWithWaterAndProducesVolume() {
        val plan = BatchWizardRules.wine(
            guide = wineGuideFixture().wine!!,
            baseId = "concentrate",
            amountKg = 8.0,
            measuredPlato = 65.0,
            targetPlato = 24.0,
            onSkins = false,
            styleId = "dry",
        )
        assertEquals(0.0, plan.juiceL, 1e-9)
        assertEquals(0.0, plan.addedSugarKg, 1e-9)
        assertTrue(plan.addedWaterL > 13.0)
        assertTrue(plan.finalVolumeL in 19.0..21.0)
        assertTrue(plan.expectedAbv in 15.0..17.0)
    }

    @Test
    fun wineStyleCalculatesSweeteningAndFortification() {
        val sweet = BatchWizardRules.wine(
            guide = wineGuideFixture().wine!!,
            baseId = "grapes",
            amountKg = 20.0,
            measuredPlato = 21.0,
            targetPlato = 24.0,
            onSkins = true,
            styleId = "sweet",
        )
        assertTrue(sweet.sweetenSugarKg > 0.0)
        assertEquals(null, sweet.fortifySpiritL)

        val fortified = BatchWizardRules.wine(
            guide = wineGuideFixture().wine!!,
            baseId = "grapes",
            amountKg = 20.0,
            measuredPlato = 21.0,
            targetPlato = 24.0,
            onSkins = true,
            styleId = "fortified",
        )
        assertEquals(18.0, fortified.fortifyTargetAbv!!, 1e-9)
        assertTrue((fortified.fortifySpiritL ?: 0.0) > 1.0)
    }

    @Test
    fun wineStepVariantsUseStyleSkinsBaseModeAndPlaceholders() {
        val recipeGuide = wineGuideFixture()
        val guide = recipeGuide.wine!!
        val steps = listOf(
            RecipeStep("Подготовить", key = "prepare"),
            RecipeStep("Дробить", key = "crush"),
            RecipeStep("Довести", key = "adjust"),
            RecipeStep("Подсластить", key = "backsweeten"),
        )
        val sweet = BatchWizardRules.wine(
            guide = guide,
            baseId = "grapes",
            amountKg = 20.0,
            measuredPlato = 21.0,
            targetPlato = 24.0,
            onSkins = true,
            styleId = "sweet",
        )
        val resolvedSweet = BatchWizardRules.resolveWineSteps(recipeGuide, steps, sweet, "universal", "Test Yeast")
        assertEquals("Ёмкость 20 л с мезгой", resolvedSweet[0].description)
        assertEquals("Дробить Test Yeast", resolvedSweet[1].title)
        assertTrue(resolvedSweet[2].description!!.contains("кг сахара"))
        assertTrue(resolvedSweet[3].description!!.contains("Сахар:"))

        val dry = BatchWizardRules.wine(
            guide = guide,
            baseId = "grapes",
            amountKg = 20.0,
            measuredPlato = 21.0,
            targetPlato = 24.0,
            onSkins = false,
            styleId = "dry",
        )
        val resolvedDry = BatchWizardRules.resolveWineSteps(recipeGuide, steps, dry, "universal", null)
        assertTrue(resolvedDry.none { it.key == "backsweeten" })
        assertTrue(resolvedDry[0].description!!.contains("без мезги"))
    }

    @Test
    fun rejectsInvalidInput() {
        assertThrows(IllegalArgumentException::class.java) {
            BatchWizardRules.sugarWash(0.0, 3.5)
        }
        assertThrows(IllegalArgumentException::class.java) {
            BatchWizardRules.sugarWash(6.0, 0.0)
        }
    }

    private fun wineGuideFixture(): RecipeGuide = RecipeGuide(
        kind = "wine",
        defaultYeast = "universal",
        yeasts = listOf(
            YeastOption("wild", "Дикие", "short", "desc", "18–24 °C"),
            YeastOption("universal", "Универсальные", "short", "desc", "18–25 °C"),
        ),
        wine = WineGuide(
            bases = listOf(
                WineBase(
                    id = "grapes",
                    title = "Виноград",
                    group = "Виноград",
                    mode = "juice",
                    sugarPct = 21.0,
                    yieldLPerKg = 0.7,
                    skins = true,
                    defaultOnSkins = true,
                    wildYeast = true,
                    note = "",
                ),
                WineBase(
                    id = "concentrate",
                    title = "Концентрат",
                    group = "Концентрат",
                    mode = "concentrate",
                    sugarPct = 65.0,
                    yieldLPerKg = 0.0,
                    skins = false,
                    defaultOnSkins = false,
                    wildYeast = false,
                    note = "",
                ),
            ),
            defaultBase = "grapes",
            targetPlatos = listOf(24.0, 25.0),
            defaultTargetPlato = 24.0,
            defaultAmountKg = 20.0,
            concentrateDefaultKg = 8.0,
            concentrateDefaultPlato = 65.0,
            styles = listOf(
                WineStyle("dry", "Сухое", "short", "desc", "до 3 г/л"),
                WineStyle("sweet", "Сладкое", "short", "desc", "45–100 г/л", 30.0),
                WineStyle("fortified", "Креплёное", "short", "desc", "20 г/л", 0.0, 18.0),
            ),
            defaultStyle = "dry",
            spiritAbv = 40.0,
        ),
        stepVariants = listOf(
            RecipeStepVariant(
                stepKey = "prepare",
                onSkins = true,
                description = "Ёмкость {vessel} л с мезгой",
            ),
            RecipeStepVariant(
                stepKey = "prepare",
                onSkins = false,
                description = "Ёмкость {vessel} л без мезги",
            ),
            RecipeStepVariant(
                stepKey = "crush",
                baseModes = listOf("juice"),
                title = "Дробить {product}",
            ),
            RecipeStepVariant(
                stepKey = "adjust",
                description = "{adjust}",
            ),
            RecipeStepVariant(
                stepKey = "backsweeten",
                styles = listOf("dry"),
                hidden = true,
            ),
            RecipeStepVariant(
                stepKey = "backsweeten",
                styles = listOf("sweet"),
                description = "Сахар: {sweetenSugar} кг",
            ),
        ),
    )

    private fun guideFixture(): RecipeGuide = RecipeGuide(
        kind = "sugar-wash",
        sugarDefaultKg = 6.0,
        sugarMinKg = 0.5,
        sugarMaxKg = 100.0,
        hydromodules = listOf(3.0, 3.5, 4.0),
        defaultHydromodule = 3.5,
        defaultYeast = "spirit",
        yeasts = listOf(
            YeastOption("spirit", "Спиртовые", "short", "desc", "20–28 °C"),
            YeastOption("turbo", "Турбо", "short", "desc", "20–30 °C"),
        ),
        yeastProducts = listOf(
            YeastProduct("Product 6", "turbo", "6", "note"),
            YeastProduct("Product 25", "turbo", "25", "note"),
        ),
        stepVariants = listOf(
            RecipeStepVariant("prepare", listOf("spirit"), description = "Ёмкость {vessel} л"),
            RecipeStepVariant("prepare", listOf("turbo"), description = "Ёмкость {vessel} л"),
            RecipeStepVariant("yeast", listOf("spirit"), description = "Активируйте дрожжи."),
            RecipeStepVariant("yeast", listOf("turbo"), description = "Всыпьте {product}. Пены мало."),
        ),
    )
}
