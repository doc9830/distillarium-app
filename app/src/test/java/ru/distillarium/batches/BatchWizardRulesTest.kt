package ru.distillarium.batches

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.distillarium.recipes.RecipeGuide
import ru.distillarium.recipes.RecipeStep
import ru.distillarium.recipes.RecipeStepVariant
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
    fun rejectsInvalidInput() {
        assertThrows(IllegalArgumentException::class.java) {
            BatchWizardRules.sugarWash(0.0, 3.5)
        }
        assertThrows(IllegalArgumentException::class.java) {
            BatchWizardRules.sugarWash(6.0, 0.0)
        }
    }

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
