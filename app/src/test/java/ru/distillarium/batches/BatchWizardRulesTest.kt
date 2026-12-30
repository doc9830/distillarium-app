package ru.distillarium.batches

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.distillarium.recipes.BeerGuide
import ru.distillarium.recipes.BeerHop
import ru.distillarium.recipes.BeerHopAddition
import ru.distillarium.recipes.BeerMalt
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
    fun sparklingWineCalculatesBottleSugar() {
        val plan = BatchWizardRules.wine(
            guide = wineGuideFixture().wine!!,
            baseId = "grapes",
            amountKg = 20.0,
            measuredPlato = 21.0,
            targetPlato = 24.0,
            onSkins = false,
            styleId = "sparkling",
        )
        assertTrue(plan.sparkling)
        assertEquals(plan.finalVolumeL * 22.0 / 1000.0, plan.carbonationSugarKg, 1e-9)
    }

    @Test
    fun grainPlanCalculatesStarchSugarAbvAndVessel() {
        val guide = grainGuideFixture().grain!!
        val plan = BatchWizardRules.grain(
            guide = guide,
            grainId = "corn",
            amountKg = 5.0,
            hydromodule = 3.5,
            schemeId = "white",
        )
        assertEquals(17.5, plan.waterL, 1e-9)
        assertEquals(19.25, plan.totalVolumeL, 1e-9)
        assertEquals(3.5, plan.starchKg, 1e-9)
        assertEquals(3.675, plan.sugarKg, 1e-9)
        assertTrue(plan.expectedAbv in 11.0..12.0)
        assertEquals(25.0, plan.vesselL, 1e-9)
    }

    @Test
    fun grainStepVariantsFollowSchemeAndFillPlaceholders() {
        val recipeGuide = grainGuideFixture()
        val plan = BatchWizardRules.grain(
            guide = recipeGuide.grain!!,
            grainId = "corn",
            amountKg = 5.0,
            hydromodule = 3.5,
            schemeId = "koji",
        )
        val steps = listOf(
            RecipeStep("Подготовить", key = "prepare"),
            RecipeStep("Осахарить", key = "saccharify"),
            RecipeStep("Кислая часть", key = "sour"),
        )
        val resolved = BatchWizardRules.resolveGrainSteps(
            guide = recipeGuide,
            steps = steps,
            plan = plan,
            yeastId = "koji",
            productName = "Angel Кодзи",
        )
        assertEquals("Кукуруза 5 кг, вода 17,5 л", resolved[0].description)
        assertTrue(resolved[1].description!!.contains("Angel Кодзи"))
        assertTrue(resolved.none { it.key == "sour" })
    }

    @Test
    fun beerPlanCalculatesOgColorIbuAndWater() {
        val guide = beerGuideFixture().beer!!
        val plan = BatchWizardRules.beer(
            guide = guide,
            presetId = "pale",
            maltAmounts = mapOf("pale" to 4.5, "caramel" to 0.3),
            hopAdditions = listOf(
                BeerHopAddition("magnum", 12.0, 60),
                BeerHopAddition("cascade", 15.0, 15),
                BeerHopAddition("cascade", 15.0, 5),
            ),
            volumeL = 20.0,
            efficiencyPct = 75.0,
            attenuationPct = 78.0,
        )
        assertEquals(4.8, plan.totalMaltKg, 1e-9)
        assertEquals(42.0, plan.totalHopGrams, 1e-9)
        assertEquals(1.0553, plan.og, 0.002)
        assertTrue(plan.fg in 1.010..1.014)
        assertTrue(plan.expectedAbv in 5.3..6.0)
        assertTrue(plan.srm in 8.0..11.0)
        assertTrue(plan.ebc in 15.0..22.0)
        assertTrue(plan.ibu in 20.0..55.0)
        assertEquals(14.4, plan.mashWaterL, 1e-9)
        assertTrue(plan.spargeWaterL > 0.0)
    }

    @Test
    fun beerStepVariantsFillCalculatedStats() {
        val recipeGuide = beerGuideFixture()
        val plan = BatchWizardRules.beer(
            guide = recipeGuide.beer!!,
            presetId = "pale",
            maltAmounts = mapOf("pale" to 4.5, "caramel" to 0.3),
            hopAdditions = listOf(BeerHopAddition("magnum", 12.0, 60)),
            volumeL = 20.0,
            efficiencyPct = 75.0,
            attenuationPct = 78.0,
        )
        val steps = listOf(
            RecipeStep("Затереть", key = "mash"),
            RecipeStep("Слить", key = "sparge"),
        )
        val resolved = BatchWizardRules.resolveBeerSteps(
            guide = recipeGuide,
            steps = steps,
            plan = plan,
            yeastId = "us05",
            productName = "US-05",
        )
        assertTrue(resolved[0].description!!.contains("1,055"))
        assertTrue(resolved[1].description!!.contains("IBU"))
        assertEquals("US-05", resolved[1].title)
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
                WineStyle("sparkling", "Игристое", "short", "desc", "брют", 0.0, null, 22.0),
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
    private fun grainGuideFixture(): RecipeGuide = RecipeGuide(
        kind = "grain",
        defaultYeast = "spirit",
        yeasts = listOf(
            YeastOption("spirit", "Спиртовые", "short", "desc", "20–28 °C"),
            YeastOption("koji", "Кодзи", "short", "desc", "25–30 °C"),
        ),
        grain = GrainGuide(
            grains = listOf(
                GrainItem("corn", "Кукуруза", "Зерно", 70.0, "Крахмал 70 %"),
                GrainItem("wheat", "Пшеница", "Зерно", 62.0, "Крахмал 62 %"),
            ),
            defaultGrain = "corn",
            defaultAmountKg = 5.0,
            hydromodules = listOf(3.0, 3.5, 4.0),
            defaultHydromodule = 3.5,
            schemes = listOf(
                GrainScheme("white", "Белая схема", "short", "desc", "25–28 °C"),
                GrainScheme("koji", "Кодзи", "short", "desc", "25–30 °C"),
            ),
            defaultScheme = "white",
        ),
        stepVariants = listOf(
            RecipeStepVariant(
                stepKey = "prepare",
                schemes = listOf("white", "koji"),
                description = "{grain} {grainAmount} кг, вода {water} л",
            ),
            RecipeStepVariant(
                stepKey = "saccharify",
                schemes = listOf("koji"),
                description = "Внесите {product}",
            ),
            RecipeStepVariant(
                stepKey = "sour",
                schemes = listOf("white", "koji"),
                hidden = true,
            ),
        ),
    )

    private fun beerGuideFixture(): RecipeGuide = RecipeGuide(
        kind = "beer",
        defaultYeast = "us05",
        yeasts = listOf(
            YeastOption("us05", "US-05", "short", "desc", "18–22 °C", attenuation = 78.0),
        ),
        beer = BeerGuide(
            malts = listOf(
                BeerMalt("pale", "Pale Ale", "Базовый", 37.0, 7.0, ""),
                BeerMalt("caramel", "Карамельный", "Специальный", 34.0, 120.0, ""),
            ),
            hops = listOf(
                BeerHop("magnum", "Magnum", "Горечь", 14.0, ""),
                BeerHop("cascade", "Cascade", "Аромат", 5.5, ""),
            ),
            presets = listOf(
                BeerPreset(
                    id = "pale",
                    title = "Pale Ale",
                    short = "short",
                    description = "desc",
                    style = "ale",
                    malts = listOf(
                        BeerMaltAmount("pale", 4.5),
                        BeerMaltAmount("caramel", 0.3),
                    ),
                    hops = listOf(
                        BeerHopAddition("magnum", 12.0, 60),
                        BeerHopAddition("cascade", 15.0, 15),
                        BeerHopAddition("cascade", 15.0, 5),
                    ),
                    defaultYeast = "us05",
                ),
            ),
            defaultPreset = "pale",
            defaultVolumeL = 20.0,
            defaultEfficiency = 75.0,
        ),
        stepVariants = listOf(
            RecipeStepVariant(
                stepKey = "mash",
                presets = listOf("pale"),
                description = "Плотность {og} при КПД {efficiency} %",
            ),
            RecipeStepVariant(
                stepKey = "sparge",
                presets = listOf("pale"),
                title = "{product}",
                description = "Горечь {ibu} IBU, цвет {ebc} EBC",
            ),
        ),
    )

}
