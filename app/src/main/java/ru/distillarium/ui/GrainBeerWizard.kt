package ru.distillarium.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.util.Locale
import ru.distillarium.R
import ru.distillarium.batches.BatchWizardRules
import ru.distillarium.batches.NewBatchRequest
import ru.distillarium.recipes.BeerGuide
import ru.distillarium.recipes.BeerHopAddition
import ru.distillarium.recipes.GrainGuide
import ru.distillarium.recipes.GrainItem
import ru.distillarium.recipes.RecipeGuide
import ru.distillarium.recipes.RecipeStep
import ru.distillarium.recipes.RecipeTemplate
import ru.distillarium.recipes.YeastOption

private data class WizardPlannedStep(
    val index: Int,
    val step: RecipeStep,
    val day: Int,
)

@Composable
fun GrainBeerWizard(
    recipe: RecipeTemplate,
    guide: RecipeGuide,
    busy: Boolean,
    error: String?,
    onBack: () -> Unit,
    onCreate: (NewBatchRequest) -> Unit,
) {
    val grainGuide = guide.grain?.takeIf { guide.kind == "grain" }
    val beerGuide = guide.beer?.takeIf { guide.kind == "beer" }
    var stage by rememberSaveable { mutableStateOf(0) }
    var title by rememberSaveable { mutableStateOf(recipe.title) }
    var validation by rememberSaveable { mutableStateOf<String?>(null) }
    var platoText by rememberSaveable { mutableStateOf("") }
    var completedText by rememberSaveable { mutableStateOf("") }
    var setupCursor by rememberSaveable { mutableStateOf(0) }
    var yeastId by rememberSaveable { mutableStateOf(guide.defaultYeast.orEmpty()) }
    var productName by rememberSaveable { mutableStateOf("") }

    var grainId by rememberSaveable {
        mutableStateOf(grainGuide?.defaultGrain.orEmpty())
    }
    var grainAmountText by rememberSaveable {
        mutableStateOf(compact(grainGuide?.defaultAmountKg ?: 5.0))
    }
    var grainHydroText by rememberSaveable {
        mutableStateOf(compact(grainGuide?.defaultHydromodule ?: 3.5))
    }
    var schemeId by rememberSaveable {
        mutableStateOf(grainGuide?.defaultScheme.orEmpty())
    }

    var presetId by rememberSaveable {
        mutableStateOf(beerGuide?.defaultPreset.orEmpty())
    }
    var beerVolumeText by rememberSaveable {
        mutableStateOf(compact(beerGuide?.defaultVolumeL ?: 20.0))
    }
    var efficiencyText by rememberSaveable {
        mutableStateOf(compact(beerGuide?.defaultEfficiency ?: 75.0))
    }
    var maltsSpec by rememberSaveable {
        mutableStateOf(initialMaltsSpec(beerGuide))
    }
    var hopsSpec by rememberSaveable {
        mutableStateOf(initialHopsSpec(beerGuide))
    }

    val selectedGrain = grainGuide?.grains?.firstOrNull { it.id == grainId }
        ?: grainGuide?.grains?.firstOrNull { it.id == grainGuide.defaultGrain }
        ?: grainGuide?.grains?.firstOrNull()
    val grainAmount = parseLocalizedDouble(grainAmountText)
    val grainHydromodule = parseLocalizedDouble(grainHydroText)
    val selectedScheme = grainGuide?.schemes?.firstOrNull { it.id == schemeId }
        ?: grainGuide?.schemes?.firstOrNull { it.id == grainGuide.defaultScheme }
        ?: grainGuide?.schemes?.firstOrNull()
    val grainPlan = if (
        grainGuide != null &&
        selectedGrain != null &&
        selectedScheme != null &&
        grainAmount != null &&
        grainAmount > 0 &&
        grainHydromodule != null &&
        grainHydromodule > 0
    ) {
        runCatching {
            BatchWizardRules.grain(
                guide = grainGuide,
                grainId = selectedGrain.id,
                amountKg = grainAmount,
                hydromodule = grainHydromodule,
                schemeId = selectedScheme.id,
            )
        }.getOrNull()
    } else {
        null
    }
    val grainYeasts = if (grainGuide != null) {
        if (selectedScheme?.id == "koji") {
            guide.yeasts.filter { it.id == "koji" }
        } else {
            guide.yeasts.filter { it.id != "koji" }
        }
    } else {
        emptyList()
    }

    val selectedPreset = beerGuide?.presets?.firstOrNull { it.id == presetId }
        ?: beerGuide?.presets?.firstOrNull { it.id == beerGuide.defaultPreset }
        ?: beerGuide?.presets?.firstOrNull()
    val beerMalts = decodeMalts(maltsSpec)
    val beerHops = decodeHops(hopsSpec)
    val beerVolume = parseLocalizedDouble(beerVolumeText)
    val efficiency = parseLocalizedDouble(efficiencyText)
    val yeastOptions = if (beerGuide != null) guide.yeasts else grainYeasts
    val selectedYeast = yeastOptions.firstOrNull { it.id == yeastId }
        ?: yeastOptions.firstOrNull { it.id == guide.defaultYeast }
        ?: yeastOptions.firstOrNull()
    val beerPlan = if (
        beerGuide != null &&
        selectedPreset != null &&
        beerVolume != null &&
        beerVolume > 0 &&
        efficiency != null &&
        efficiency in 30.0..100.0
    ) {
        runCatching {
            BatchWizardRules.beer(
                guide = beerGuide,
                presetId = selectedPreset.id,
                maltAmounts = beerMalts,
                hopAdditions = beerHops,
                volumeL = beerVolume,
                efficiencyPct = efficiency,
                attenuationPct = selectedYeast?.attenuation ?: 75.0,
            )
        }.getOrNull()
    } else {
        null
    }

    val products = BatchWizardRules.productsForYeast(guide, selectedYeast?.id)
    val selectedProduct = products.firstOrNull { it.name == productName }
    val resolvedSteps = when {
        grainGuide != null -> BatchWizardRules.resolveGrainSteps(
            guide = guide,
            steps = recipe.steps,
            plan = grainPlan,
            yeastId = selectedYeast?.id,
            productName = selectedProduct?.name,
        )
        beerGuide != null -> BatchWizardRules.resolveBeerSteps(
            guide = guide,
            steps = recipe.steps,
            plan = beerPlan,
            yeastId = selectedYeast?.id,
            productName = selectedProduct?.name,
        )
        else -> recipe.steps
    }
    val plannedSteps = resolvedSteps.withWizardDays()
    val dayZeroSteps = plannedSteps.filter { it.day == 0 }
    val completedIndices = parseWizardIndices(completedText)
    val estimatedPlato = grainPlan?.estimatedPlato
        ?: beerPlan?.let { BatchWizardRules.plato(it.og) }
    val estimatedGravity = grainPlan?.estimatedGravity ?: beerPlan?.og
    val plannedVolume = grainPlan?.totalVolumeL ?: beerPlan?.volumeL

    fun selectScheme(grain: GrainGuide, scheme: ru.distillarium.recipes.GrainScheme) {
        schemeId = scheme.id
        productName = ""
        val options = if (scheme.id == "koji") {
            guide.yeasts.filter { it.id == "koji" }
        } else {
            guide.yeasts.filter { it.id != "koji" }
        }
        if (options.none { it.id == yeastId }) {
            yeastId = options.firstOrNull { it.id == guide.defaultYeast }?.id
                ?: options.firstOrNull()?.id.orEmpty()
        }
        validation = null
    }

    fun selectPreset(preset: ru.distillarium.recipes.BeerPreset) {
        presetId = preset.id
        maltsSpec = encodeMalts(preset.malts.associate { it.maltId to it.kg })
        hopsSpec = encodeHops(preset.hops)
        yeastId = preset.defaultYeast ?: guide.defaultYeast.orEmpty()
        productName = ""
        validation = null
    }

    fun resetCompleted() {
        completedText = ""
        setupCursor = 0
    }

    fun validateSetup(): Boolean {
        if (title.isBlank()) {
            validation = "title"
            return false
        }
        if (grainGuide != null && grainPlan == null) {
            validation = "grain"
            return false
        }
        if (beerGuide != null && beerPlan == null) {
            validation = "beer"
            return false
        }
        validation = null
        return true
    }

    fun actualGravityOrError(): Pair<Double?, Boolean> {
        val text = platoText.trim()
        if (text.isEmpty()) return null to true
        val plato = parseLocalizedDouble(text) ?: return null to false
        val gravity = runCatching { BatchWizardRules.gravityFromPlato(plato) }.getOrNull()
        return if (gravity != null && gravity in 0.800..1.300) gravity to true else null to false
    }

    fun advanceSetup(markDone: Boolean, index: Int) {
        if (markDone) {
            completedText = (completedIndices + index).sorted().joinToString(",")
        }
        setupCursor += 1
        if (setupCursor >= dayZeroSteps.size) stage = 2
    }

    fun create() {
        if (!validateSetup()) {
            stage = 0
            return
        }
        val (actualGravity, actualValid) = actualGravityOrError()
        if (!actualValid) {
            validation = "plato"
            return
        }
        val volume = plannedVolume ?: return
        val actualPlato = parseLocalizedDouble(platoText)
        val notes = when {
            grainPlan != null -> buildList {
                add(
                    formatText(
                        "Зерно: %1\$s — %2\$s кг",
                        grainPlan.grain.title,
                        compact(grainPlan.amountKg),
                    ),
                )
                add(formatText("Схема: %1\$s", grainPlan.scheme.title))
                add(formatText("Вода: %1\$s л", compact(grainPlan.waterL)))
                add(formatText("Гидромодуль: 1:%1\$s", compact(grainPlan.hydromodule)))
                selectedYeast?.let { add(formatText("Дрожжи: %1\$s", it.title)) }
                selectedProduct?.let { add(formatText("Продукт: %1\$s", it.name)) }
                add(
                    formatText(
                        "Расчётно: %1\$s °Plato (SG %2\$s), около %3\$s %%",
                        formatDecimal(grainPlan.estimatedPlato, 1),
                        formatDecimal(grainPlan.estimatedGravity, 3),
                        formatDecimal(grainPlan.expectedAbv, 1),
                    ),
                )
                if (actualGravity != null && actualPlato != null) {
                    add(
                        formatText(
                            "Фактически: %1\$s °Plato (SG %2\$s)",
                            formatDecimal(actualPlato, 1),
                            formatDecimal(actualGravity, 3),
                        ),
                    )
                }
            }.joinToString("\n")
            beerPlan != null -> buildList {
                add(formatText("Стиль: %1\$s", beerPlan.preset.title))
                add(formatText("Объём: %1\$s л", compact(beerPlan.volumeL)))
                add(formatText("Солод: %1\$s кг", compact(beerPlan.totalMaltKg)))
                add(formatText("Хмель: %1\$s г", compact(beerPlan.totalHopGrams)))
                selectedYeast?.let { add(formatText("Дрожжи: %1\$s", it.title)) }
                selectedProduct?.let { add(formatText("Продукт: %1\$s", it.name)) }
                add(
                    formatText(
                        "OG %1\$s · FG %2\$s · %3\$s %% · %4\$s EBC (%5\$s SRM) · %6\$s IBU",
                        formatDecimal(beerPlan.og, 3),
                        formatDecimal(beerPlan.fg, 3),
                        formatDecimal(beerPlan.expectedAbv, 1),
                        formatDecimal(beerPlan.ebc, 0),
                        formatDecimal(beerPlan.srm, 0),
                        formatDecimal(beerPlan.ibu, 0),
                    ),
                )
                add(
                    formatText(
                        "Расчётно: %1\$s °Plato (SG %2\$s)",
                        formatDecimal(BatchWizardRules.plato(beerPlan.og), 1),
                        formatDecimal(beerPlan.og, 3),
                    ),
                )
                if (actualGravity != null && actualPlato != null) {
                    add(
                        formatText(
                            "Фактически: %1\$s °Plato (SG %2\$s)",
                            formatDecimal(actualPlato, 1),
                            formatDecimal(actualGravity, 3),
                        ),
                    )
                }
            }.joinToString("\n")
            else -> null
        }
        validation = null
        onCreate(
            NewBatchRequest(
                recipe = recipe,
                title = title.trim(),
                kind = recipe.kind,
                volume = volume,
                notes = notes,
                initialGravity = actualGravity,
                initialNote = if (actualGravity != null) "Начальный замер" else null,
                resolvedSteps = resolvedSteps,
                completedStepIndices = completedIndices,
            ),
        )
    }

    fun goBack() {
        if (stage > 0) {
            stage -= 1
            validation = null
        } else {
            onBack()
        }
    }

    val validationMessage = when (validation) {
        "title" -> stringResource(R.string.new_batch_title_invalid)
        "grain" -> stringResource(R.string.new_batch_grain_amount_invalid)
        "beer" -> stringResource(R.string.new_batch_beer_invalid)
        else -> null
    }
    val topTitle = if (grainGuide != null) {
        stringResource(R.string.new_batch_grain_title)
    } else {
        stringResource(R.string.new_batch_beer_title)
    }

    BackHandler(onBack = ::goBack)

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            DistillariumTopBar(
                title = topTitle,
                subtitle = stringResource(R.string.new_batch_step_progress, stage + 1, 3),
                onBack = ::goBack,
                backLabel = stringResource(R.string.nav_back),
            )
        },
        bottomBar = {
            Surface(color = MaterialTheme.colorScheme.surface) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    when (stage) {
                        0 -> {
                            Button(
                                onClick = {
                                    if (validateSetup()) {
                                        stage = if (dayZeroSteps.isNotEmpty()) 1 else 2
                                    }
                                },
                                enabled = !busy,
                                modifier = Modifier.weight(1f),
                            ) {
                                Text(stringResource(R.string.new_batch_next))
                            }
                        }
                        1 -> {
                            OutlinedButton(
                                onClick = {
                                    validation = null
                                    stage = 2
                                },
                                enabled = !busy,
                                modifier = Modifier.weight(1f),
                            ) {
                                Text(stringResource(R.string.new_batch_setup_review))
                            }
                        }
                        else -> {
                            OutlinedButton(
                                onClick = ::goBack,
                                enabled = !busy,
                                modifier = Modifier.weight(1f),
                            ) {
                                Text(stringResource(R.string.new_batch_back))
                            }
                            Button(
                                onClick = ::create,
                                enabled = !busy,
                                modifier = Modifier.weight(1.4f),
                            ) {
                                Text(
                                    if (busy) {
                                        stringResource(R.string.new_batch_creating)
                                    } else {
                                        stringResource(R.string.new_batch_create)
                                    },
                                )
                            }
                        }
                    }
                }
            }
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(
                start = 20.dp,
                end = 20.dp,
                top = 8.dp,
                bottom = 20.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item(key = "progress") {
                StepIndicator(
                    page = stage,
                    totalPages = 3,
                    title = when (stage) {
                        0 -> stringResource(R.string.new_batch_step_setup)
                        1 -> stringResource(
                            if (grainGuide != null) {
                                R.string.new_batch_step_brew
                            } else {
                                R.string.new_batch_step_wine_brew
                            },
                        )
                        else -> stringResource(R.string.new_batch_step_plan)
                    },
                )
            }
            error?.let { message ->
                item(key = "error") { ErrorBlock(message = message) }
            }
            validationMessage?.let { message ->
                item(key = "validation") { ErrorBlock(message = message) }
            }

            when (stage) {
                0 -> {
                    item(key = "title-field") {
                        OutlinedTextField(
                            value = title,
                            onValueChange = {
                                title = it
                                validation = null
                            },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text(stringResource(R.string.new_batch_name)) },
                            placeholder = { Text(stringResource(R.string.new_batch_name_hint)) },
                            singleLine = true,
                            isError = validation == "title",
                        )
                    }
                    if (grainGuide != null && selectedGrain != null && selectedScheme != null) {
                        item(key = "grain-calc") {
                            GrainParametersCard(
                                guide = grainGuide,
                                grain = selectedGrain,
                                onGrainSelect = {
                                    grainId = it.id
                                    validation = null
                                    resetCompleted()
                                },
                                grainAmountText = grainAmountText,
                                onAmountChange = {
                                    grainAmountText = it
                                    validation = null
                                    resetCompleted()
                                },
                                hydromoduleText = grainHydroText,
                                onHydromoduleChange = {
                                    grainHydroText = it
                                    validation = null
                                    resetCompleted()
                                },
                                selectedScheme = selectedScheme,
                                onSchemeSelect = {
                                    selectScheme(grainGuide, it)
                                    resetCompleted()
                                },
                                plan = grainPlan,
                            )
                        }
                        item(key = "grain-yeast") {
                            YeastSelectorCard(
                                yeasts = grainYeasts,
                                selectedYeast = selectedYeast,
                                hint = stringResource(R.string.new_batch_grain_yeast_hint),
                                onSelect = {
                                    yeastId = it.id
                                    productName = ""
                                },
                            )
                        }
                        if (selectedYeast != null) {
                            item(key = "grain-products") {
                                YeastProductsCard(
                                    yeast = selectedYeast,
                                    groupTitle = stringResource(R.string.new_batch_grain_products),
                                    products = products,
                                    selectedProduct = selectedProduct,
                                    onSelect = { productName = it?.name.orEmpty() },
                                )
                            }
                        }
                    }
                    if (beerGuide != null && selectedPreset != null) {
                        item(key = "beer-preset") {
                            BeerPresetCard(
                                guide = beerGuide,
                                selectedPreset = selectedPreset,
                                onPresetSelect = {
                                    selectPreset(it)
                                    resetCompleted()
                                },
                                volumeText = beerVolumeText,
                                onVolumeChange = {
                                    beerVolumeText = it
                                    validation = null
                                    resetCompleted()
                                },
                                efficiencyText = efficiencyText,
                                onEfficiencyChange = {
                                    efficiencyText = it
                                    validation = null
                                    resetCompleted()
                                },
                            )
                        }
                        item(key = "beer-malts") {
                            BeerMaltsCard(
                                guide = beerGuide,
                                malts = beerMalts,
                                onMaltsChange = {
                                    maltsSpec = encodeMalts(it)
                                    validation = null
                                },
                            )
                        }
                        item(key = "beer-hops") {
                            BeerHopsCard(
                                guide = beerGuide,
                                hops = beerHops,
                                onHopsChange = {
                                    hopsSpec = encodeHops(it)
                                    validation = null
                                },
                            )
                        }
                        item(key = "beer-metrics") {
                            BeerMetricsCard(plan = beerPlan)
                        }
                        item(key = "beer-yeast") {
                            YeastSelectorCard(
                                yeasts = guide.yeasts,
                                selectedYeast = selectedYeast,
                                hint = stringResource(R.string.new_batch_beer_yeast_hint),
                                onSelect = {
                                    yeastId = it.id
                                    productName = ""
                                },
                            )
                        }
                        if (selectedYeast != null) {
                            item(key = "beer-products") {
                                YeastProductsCard(
                                    yeast = selectedYeast,
                                    groupTitle = stringResource(R.string.new_batch_beer_yeast_products),
                                    products = products,
                                    selectedProduct = selectedProduct,
                                    onSelect = { productName = it?.name.orEmpty() },
                                )
                            }
                        }
                    }
                }

                1 -> {
                    item(key = "setup-help") {
                        Text(
                            text = stringResource(R.string.new_batch_setup_help),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (completedIndices.isNotEmpty()) {
                        item(key = "setup-completed") {
                            Text(
                                text = stringResource(
                                    R.string.new_batch_setup_completed_count,
                                    completedIndices.size,
                                ),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                    val current = dayZeroSteps.getOrNull(setupCursor)
                    if (current != null) {
                        item(key = "setup-step-${current.index}") {
                            InteractiveStepCard(
                                step = current.step,
                                position = setupCursor + 1,
                                total = dayZeroSteps.size,
                                onDone = { advanceSetup(markDone = true, index = current.index) },
                                onSkip = { advanceSetup(markDone = false, index = current.index) },
                            )
                        }
                    } else {
                        item(key = "setup-finished") {
                            EmptyBlock(
                                title = stringResource(R.string.new_batch_setup_all_done_title),
                                text = stringResource(R.string.new_batch_setup_all_done),
                                actionLabel = stringResource(R.string.new_batch_setup_review),
                                onAction = { stage = 2 },
                            )
                        }
                    }
                }

                else -> {
                    item(key = "summary") {
                        WizardSummaryCard(
                            title = title,
                            grainPlan = grainPlan,
                            beerPlan = beerPlan,
                            selectedYeast = selectedYeast,
                            selectedProduct = selectedProduct,
                        )
                    }
                    item(key = "instructions-title") {
                        SectionTitle(stringResource(R.string.new_batch_instructions))
                    }
                    if (plannedSteps.isEmpty()) {
                        item(key = "no-steps") {
                            Text(
                                text = stringResource(R.string.new_batch_no_steps),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    } else {
                        itemsIndexed(
                            plannedSteps,
                            key = { index, planned -> "plan-step-$index-${planned.step.title}" },
                        ) { index, planned ->
                            PlanStepCard(
                                index = index + 1,
                                step = planned.step,
                                day = planned.day,
                                doneHint = planned.index in completedIndices,
                            )
                        }
                    }
                    val tips = guide.tips
                    if (tips.isNotEmpty()) {
                        item(key = "tips-title") {
                            SectionTitle(stringResource(R.string.new_batch_tips))
                        }
                        items(tips, key = { "tip-${it.title}" }) { tip ->
                            WizardTipCard(title = tip.title, text = tip.text)
                        }
                    }
                    item(key = "actual") {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(
                                1.dp,
                                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f),
                            ),
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = stringResource(R.string.new_batch_actual_plato),
                                    style = MaterialTheme.typography.titleSmall,
                                )
                                if (estimatedPlato != null && estimatedGravity != null) {
                                    Text(
                                        text = stringResource(
                                            R.string.new_batch_actual_plato_help,
                                            formatDecimal(estimatedPlato, 1),
                                            formatDecimal(estimatedGravity, 3),
                                        ),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                OutlinedTextField(
                                    value = platoText,
                                    onValueChange = { value ->
                                        if (value.all {
                                                it.isDigit() || it == ',' || it == '.' || it == '-'
                                            }
                                        ) {
                                            platoText = value
                                            validation = null
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                    placeholder = {
                                        Text(stringResource(R.string.new_batch_actual_plato_hint))
                                    },
                                    singleLine = true,
                                    isError = validation == "plato",
                                    keyboardOptions = KeyboardOptions(
                                        keyboardType = KeyboardType.Decimal,
                                    ),
                                )
                                if (validation == "plato") {
                                    Text(
                                        text = stringResource(R.string.new_batch_actual_invalid),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.error,
                                    )
                                }
                            }
                        }
                    }
                    item(key = "reminders-note") {
                        Text(
                            text = stringResource(R.string.new_batch_reminders_note),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GrainParametersCard(
    guide: GrainGuide,
    grain: GrainItem,
    onGrainSelect: (GrainItem) -> Unit,
    grainAmountText: String,
    onAmountChange: (String) -> Unit,
    hydromoduleText: String,
    onHydromoduleChange: (String) -> Unit,
    selectedScheme: ru.distillarium.recipes.GrainScheme,
    onSchemeSelect: (ru.distillarium.recipes.GrainScheme) -> Unit,
    plan: BatchWizardRules.GrainPlan?,
) {
    val selectedHydro = parseLocalizedDouble(hydromoduleText)
    LandscapeCard {
        Text(
            text = stringResource(R.string.new_batch_grain_calc_title),
            style = MaterialTheme.typography.titleSmall,
        )
        Text(
            text = stringResource(R.string.new_batch_grain_type),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(guide.grains, key = { it.id }) { item ->
                FilterChip(
                    selected = item.id == grain.id,
                    onClick = { onGrainSelect(item) },
                    label = { Text(item.title) },
                )
            }
        }
        Text(
            text = grain.note,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedTextField(
            value = grainAmountText,
            onValueChange = { value ->
                if (value.all { it.isDigit() || it == ',' || it == '.' }) onAmountChange(value)
            },
            modifier = Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.new_batch_grain_amount)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        )
        Text(
            text = stringResource(R.string.new_batch_grain_hydromodule),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(guide.hydromodules, key = { it.toString() }) { value ->
                FilterChip(
                    selected = selectedHydro != null &&
                        kotlin.math.abs(selectedHydro - value) < 1e-6,
                    onClick = { onHydromoduleChange(compact(value)) },
                    label = {
                        Text(stringResource(R.string.new_batch_hydromodule_option, compact(value)))
                    },
                )
            }
        }
        Text(
            text = stringResource(R.string.new_batch_grain_scheme),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            guide.schemes.forEach { scheme ->
                val selected = scheme.id == selectedScheme.id
                Surface(
                    onClick = { onSchemeSelect(scheme) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = if (selected) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surface
                    },
                    border = BorderStroke(
                        if (selected) 2.dp else 1.dp,
                        if (selected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
                        },
                    ),
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Text(text = scheme.title, style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = scheme.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = scheme.temperature,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
        }
        plan?.let { current ->
            PlanMetricRow(
                label = stringResource(R.string.new_batch_grain_water),
                value = stringResource(R.string.new_batch_liters, compact(current.waterL)),
            )
            PlanMetricRow(
                label = stringResource(R.string.new_batch_grain_volume),
                value = stringResource(R.string.new_batch_liters, compact(current.totalVolumeL)),
            )
            PlanMetricRow(
                label = stringResource(R.string.new_batch_grain_vessel),
                value = stringResource(R.string.new_batch_liters, compact(current.vesselL)),
            )
            PlanMetricRow(
                label = stringResource(R.string.new_batch_grain_starch),
                value = formatDecimal(current.starchKg, 2) + " кг",
            )
            PlanMetricRow(
                label = stringResource(R.string.new_batch_grain_sugar),
                value = formatDecimal(current.sugarKg, 2) + " кг",
            )
            PlanMetricRow(
                label = stringResource(R.string.new_batch_plan_abv),
                value = stringResource(
                    R.string.new_batch_percent,
                    formatDecimal(current.expectedAbv, 1),
                ),
            )
            PlanMetricRow(
                label = stringResource(R.string.new_batch_plan_plato),
                value = stringResource(
                    R.string.new_batch_plato_value,
                    formatDecimal(current.estimatedPlato, 1),
                ),
                secondary = stringResource(
                    R.string.new_batch_plan_sg,
                    formatDecimal(current.estimatedGravity, 3),
                ),
            )
            Text(
                text = stringResource(R.string.new_batch_grain_calc_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun BeerPresetCard(
    guide: BeerGuide,
    selectedPreset: ru.distillarium.recipes.BeerPreset,
    onPresetSelect: (ru.distillarium.recipes.BeerPreset) -> Unit,
    volumeText: String,
    onVolumeChange: (String) -> Unit,
    efficiencyText: String,
    onEfficiencyChange: (String) -> Unit,
) {
    LandscapeCard {
        Text(
            text = stringResource(R.string.new_batch_beer_title),
            style = MaterialTheme.typography.titleSmall,
        )
        Text(
            text = stringResource(R.string.new_batch_beer_preset),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(guide.presets, key = { it.id }) { preset ->
                FilterChip(
                    selected = preset.id == selectedPreset.id,
                    onClick = { onPresetSelect(preset) },
                    label = { Text(preset.title) },
                )
            }
        }
        Text(
            text = selectedPreset.description,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            OutlinedTextField(
                value = volumeText,
                onValueChange = { value ->
                    if (value.all { it.isDigit() || it == ',' || it == '.' }) onVolumeChange(value)
                },
                modifier = Modifier.weight(1f),
                label = { Text(stringResource(R.string.new_batch_beer_volume)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            )
            OutlinedTextField(
                value = efficiencyText,
                onValueChange = { value ->
                    if (value.all { it.isDigit() || it == ',' || it == '.' }) {
                        onEfficiencyChange(value)
                    }
                },
                modifier = Modifier.weight(1f),
                label = { Text(stringResource(R.string.new_batch_beer_efficiency)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            )
        }
    }
}

@Composable
private fun BeerMaltsCard(
    guide: BeerGuide,
    malts: Map<String, Double>,
    onMaltsChange: (Map<String, Double>) -> Unit,
) {
    val entries = malts.entries.toList()
    LandscapeCard {
        Text(
            text = stringResource(R.string.new_batch_beer_malts_title),
            style = MaterialTheme.typography.titleSmall,
        )
        Text(
            text = stringResource(R.string.new_batch_beer_malts_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            entries.forEach { (maltId, kg) ->
                val malt = guide.malts.firstOrNull { it.id == maltId }
                var open by remember { mutableStateOf(false) }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(modifier = Modifier.weight(1.5f)) {
                        OutlinedButton(
                            onClick = { open = true },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = malt?.title ?: maltId,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        DropdownMenu(
                            expanded = open,
                            onDismissRequest = { open = false },
                        ) {
                            guide.malts.forEach { option ->
                                DropdownMenuItem(
                                    text = { Text(option.title) },
                                    onClick = {
                                        open = false
                                        val updated = LinkedHashMap(malts)
                                        updated.remove(maltId)
                                        updated[option.id] = kg
                                        onMaltsChange(updated)
                                    },
                                )
                            }
                        }
                    }
                    OutlinedTextField(
                        value = compact(kg),
                        onValueChange = { value ->
                            if (value.all { it.isDigit() || it == ',' || it == '.' }) {
                                val parsed = parseLocalizedDouble(value)
                                val updated = LinkedHashMap(malts)
                                if (parsed != null && parsed > 0) updated[maltId] = parsed
                                onMaltsChange(updated)
                            }
                        },
                        modifier = Modifier.weight(0.8f),
                        label = { Text(stringResource(R.string.new_batch_beer_kg)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    )
                    TextButton(
                        onClick = {
                            val updated = LinkedHashMap(malts)
                            updated.remove(maltId)
                            onMaltsChange(updated)
                        },
                    ) {
                        Text(stringResource(R.string.new_batch_beer_remove))
                    }
                }
            }
        }
        TextButton(
            onClick = {
                val next = guide.malts.firstOrNull { it.id !in malts } ?: guide.malts.firstOrNull()
                if (next != null) {
                    val updated = LinkedHashMap(malts)
                    updated[next.id] = 1.0
                    onMaltsChange(updated)
                }
            },
        ) {
            Text(stringResource(R.string.new_batch_beer_add_malt))
        }
    }
}

@Composable
private fun BeerHopsCard(
    guide: BeerGuide,
    hops: List<BeerHopAddition>,
    onHopsChange: (List<BeerHopAddition>) -> Unit,
) {
    LandscapeCard {
        Text(
            text = stringResource(R.string.new_batch_beer_hops_title),
            style = MaterialTheme.typography.titleSmall,
        )
        Text(
            text = stringResource(R.string.new_batch_beer_hops_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            hops.forEachIndexed { index, addition ->
                val hop = guide.hops.firstOrNull { it.id == addition.hopId }
                var open by remember { mutableStateOf(false) }
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f),
                    ),
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(modifier = Modifier.weight(1f)) {
                                OutlinedButton(
                                    onClick = { open = true },
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(
                                        text = hop?.title ?: addition.hopId,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                DropdownMenu(
                                    expanded = open,
                                    onDismissRequest = { open = false },
                                ) {
                                    guide.hops.forEach { option ->
                                        DropdownMenuItem(
                                            text = { Text(option.title) },
                                            onClick = {
                                                open = false
                                                onHopsChange(
                                                    hops.mapIndexed { i, item ->
                                                        if (i == index) {
                                                            item.copy(hopId = option.id)
                                                        } else {
                                                            item
                                                        }
                                                    },
                                                )
                                            },
                                        )
                                    }
                                }
                            }
                            TextButton(onClick = { onHopsChange(hops.filterIndexed { i, _ -> i != index }) }) {
                                Text(stringResource(R.string.new_batch_beer_remove))
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedTextField(
                                value = compact(addition.grams),
                                onValueChange = { value ->
                                    if (value.all { it.isDigit() || it == ',' || it == '.' }) {
                                        val parsed = parseLocalizedDouble(value) ?: return@OutlinedTextField
                                        onHopsChange(
                                            hops.mapIndexed { i, item ->
                                                if (i == index) item.copy(grams = parsed) else item
                                            },
                                        )
                                    }
                                },
                                modifier = Modifier.weight(1f),
                                label = { Text(stringResource(R.string.new_batch_beer_grams)) },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            )
                            OutlinedTextField(
                                value = addition.minutes.toString(),
                                onValueChange = { value ->
                                    if (value.all(Char::isDigit)) {
                                        val parsed = value.toIntOrNull() ?: return@OutlinedTextField
                                        onHopsChange(
                                            hops.mapIndexed { i, item ->
                                                if (i == index) {
                                                    item.copy(minutes = parsed.coerceAtMost(240))
                                                } else {
                                                    item
                                                }
                                            },
                                        )
                                    }
                                },
                                modifier = Modifier.weight(1f),
                                label = { Text(stringResource(R.string.new_batch_beer_minutes)) },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            )
                        }
                    }
                }
            }
        }
        TextButton(
            onClick = {
                val hop = guide.hops.firstOrNull()
                if (hop != null) {
                    onHopsChange(hops + BeerHopAddition(hopId = hop.id, grams = 10.0, minutes = 60))
                }
            },
        ) {
            Text(stringResource(R.string.new_batch_beer_add_hop))
        }
    }
}

@Composable
private fun BeerMetricsCard(plan: BatchWizardRules.BeerPlan?) {
    LandscapeCard {
        Text(
            text = stringResource(R.string.new_batch_beer_calc_title),
            style = MaterialTheme.typography.titleSmall,
        )
        if (plan == null) {
            Text(
                text = stringResource(R.string.new_batch_beer_invalid),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        } else {
            PlanMetricRow(
                label = stringResource(R.string.new_batch_beer_og),
                value = formatDecimal(plan.og, 3),
            )
            PlanMetricRow(
                label = stringResource(R.string.new_batch_beer_fg),
                value = formatDecimal(plan.fg, 3),
            )
            PlanMetricRow(
                label = stringResource(R.string.new_batch_beer_abv),
                value = stringResource(
                    R.string.new_batch_percent,
                    formatDecimal(plan.expectedAbv, 1),
                ),
            )
            PlanMetricRow(
                label = stringResource(R.string.new_batch_beer_color),
                value = stringResource(
                    R.string.new_batch_beer_ebc,
                    formatDecimal(plan.ebc, 0),
                    formatDecimal(plan.srm, 0),
                ),
            )
            PlanMetricRow(
                label = stringResource(R.string.new_batch_beer_ibu),
                value = stringResource(
                    R.string.new_batch_beer_ibu_value,
                    formatDecimal(plan.ibu, 0),
                ),
            )
            PlanMetricRow(
                label = stringResource(R.string.new_batch_beer_malt_total),
                value = formatDecimal(plan.totalMaltKg, 2) + " кг",
            )
            PlanMetricRow(
                label = stringResource(R.string.new_batch_beer_hops_total),
                value = formatDecimal(plan.totalHopGrams, 0) + " г",
            )
            PlanMetricRow(
                label = stringResource(R.string.new_batch_beer_mash_water),
                value = formatDecimal(plan.mashWaterL, 1) + " л",
            )
            PlanMetricRow(
                label = stringResource(R.string.new_batch_beer_sparge_water),
                value = formatDecimal(plan.spargeWaterL, 1) + " л",
            )
            Text(
                text = stringResource(R.string.new_batch_beer_calc_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun WizardSummaryCard(
    title: String,
    grainPlan: BatchWizardRules.GrainPlan?,
    beerPlan: BatchWizardRules.BeerPlan?,
    selectedYeast: YeastOption?,
    selectedProduct: ru.distillarium.recipes.YeastProduct?,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
            grainPlan?.let { plan ->
                Text(
                    text = stringResource(
                        R.string.new_batch_grain_summary,
                        plan.grain.title,
                        compact(plan.amountKg),
                        compact(plan.hydromodule),
                        plan.scheme.title,
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                Text(
                    text = stringResource(
                        R.string.new_batch_grain_summary_plan,
                        compact(plan.waterL),
                        compact(plan.totalVolumeL),
                        compact(plan.vesselL),
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                Text(
                    text = stringResource(
                        R.string.new_batch_grain_meta,
                        plan.grain.title,
                        plan.scheme.title,
                        formatDecimal(plan.expectedAbv, 1),
                    ),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
            beerPlan?.let { plan ->
                Text(
                    text = stringResource(
                        R.string.new_batch_beer_summary_preset,
                        plan.preset.title,
                        compact(plan.volumeL),
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                Text(
                    text = stringResource(
                        R.string.new_batch_beer_summary_stats,
                        formatDecimal(plan.og, 3),
                        formatDecimal(plan.fg, 3),
                        formatDecimal(plan.expectedAbv, 1),
                        formatDecimal(plan.ebc, 0),
                        formatDecimal(plan.srm, 0),
                        formatDecimal(plan.ibu, 0),
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                Text(
                    text = stringResource(
                        R.string.new_batch_beer_summary_water,
                        compact(plan.mashWaterL),
                        compact(plan.spargeWaterL),
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
            selectedYeast?.let { yeast ->
                Text(
                    text = stringResource(R.string.new_batch_yeast_summary, yeast.title),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
            selectedProduct?.let { product ->
                Text(
                    text = stringResource(R.string.new_batch_product_summary, product.name),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
        }
    }
}

@Composable
private fun WizardTipCard(title: String, text: String) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
            )
            Text(
                text = text,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
            )
        }
    }
}

@Composable
private fun LandscapeCard(content: @Composable () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(
            1.dp,
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f),
        ),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            content = { content() },
        )
    }
}

private fun List<RecipeStep>.withWizardDays(): List<WizardPlannedStep> {
    var day = 0
    return mapIndexed { index, step ->
        day += step.afterDays
        WizardPlannedStep(index = index, step = step, day = day)
    }
}

private fun parseWizardIndices(value: String): Set<Int> =
    value.split(',').mapNotNull { it.trim().toIntOrNull() }.toSet()

private fun compact(value: Double): String =
    formatDecimal(value, 2).trimEnd('0').trimEnd(',')

private fun formatText(format: String, vararg args: Any): String =
    String.format(Locale.forLanguageTag("ru"), format, *args)

private fun initialMaltsSpec(guide: BeerGuide?): String {
    val preset = guide?.presets?.firstOrNull { it.id == guide.defaultPreset }
        ?: guide?.presets?.firstOrNull()
    return encodeMalts(preset?.malts?.associate { it.maltId to it.kg }.orEmpty())
}

private fun initialHopsSpec(guide: BeerGuide?): String {
    val preset = guide?.presets?.firstOrNull { it.id == guide.defaultPreset }
        ?: guide?.presets?.firstOrNull()
    return encodeHops(preset?.hops.orEmpty())
}

private fun encodeMalts(entries: Map<String, Double>): String =
    entries.entries.joinToString("|") { (id, kg) -> "$id=$kg" }

private fun decodeMalts(spec: String): Map<String, Double> {
    val result = LinkedHashMap<String, Double>()
    spec.split('|').forEach { part ->
        val separator = part.indexOf('=')
        if (separator > 0) {
            val id = part.substring(0, separator)
            val kg = parseLocalizedDouble(part.substring(separator + 1))
            if (kg != null && kg > 0) result[id] = kg
        }
    }
    return result
}

private fun encodeHops(hops: List<BeerHopAddition>): String =
    hops.joinToString("|") { "${it.hopId}=${it.grams}=${it.minutes}" }

private fun decodeHops(spec: String): List<BeerHopAddition> =
    spec.split('|').mapNotNull { part ->
        val pieces = part.split('=')
        if (pieces.size != 3) return@mapNotNull null
        val grams = parseLocalizedDouble(pieces[1]) ?: return@mapNotNull null
        val minutes = pieces[2].toIntOrNull() ?: return@mapNotNull null
        if (grams <= 0 || minutes < 0) return@mapNotNull null
        BeerHopAddition(hopId = pieces[0], grams = grams, minutes = minutes)
    }
