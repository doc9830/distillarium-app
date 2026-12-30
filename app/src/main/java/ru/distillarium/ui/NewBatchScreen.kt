package ru.distillarium.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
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
import ru.distillarium.batches.BatchKind
import ru.distillarium.batches.BatchWizardRules
import ru.distillarium.batches.NewBatchRequest
import ru.distillarium.recipes.RecipeGuide
import ru.distillarium.recipes.RecipeStep
import ru.distillarium.recipes.RecipeTemplate
import ru.distillarium.recipes.WineBase
import ru.distillarium.recipes.WineGuide
import ru.distillarium.recipes.WineStyle
import ru.distillarium.recipes.YeastOption
import ru.distillarium.recipes.YeastProduct

private data class PlannedStep(
    val index: Int,
    val step: RecipeStep,
    val day: Int,
)

@Composable
fun NewBatchScreen(
    state: BatchesUiState,
    onBack: () -> Unit,
    onCreate: (NewBatchRequest) -> Unit,
    onRetryRecipes: () -> Unit,
) {
    var page by rememberSaveable { mutableStateOf(0) }
    var selectedRecipeId by rememberSaveable { mutableStateOf<String?>(null) }
    var title by rememberSaveable { mutableStateOf("") }
    var kindName by rememberSaveable { mutableStateOf(BatchKind.Distillate.name) }
    var volumeText by rememberSaveable { mutableStateOf("20") }
    var sugarText by rememberSaveable { mutableStateOf("") }
    var hydroText by rememberSaveable { mutableStateOf("") }
    var wineBaseId by rememberSaveable { mutableStateOf("") }
    var wineBaseGroup by rememberSaveable { mutableStateOf("") }
    var wineAmountText by rememberSaveable { mutableStateOf("") }
    var wineMeasuredPlatoText by rememberSaveable { mutableStateOf("") }
    var wineTargetPlatoText by rememberSaveable { mutableStateOf("") }
    var wineStyleId by rememberSaveable { mutableStateOf("") }
    var wineOnSkins by rememberSaveable { mutableStateOf(false) }
    var yeastId by rememberSaveable { mutableStateOf("") }
    var productName by rememberSaveable { mutableStateOf("") }
    var platoText by rememberSaveable { mutableStateOf("") }
    var completedText by rememberSaveable { mutableStateOf("") }
    var setupCursor by rememberSaveable { mutableStateOf(0) }
    var validation by rememberSaveable { mutableStateOf<String?>(null) }

    val selectedRecipe = state.recipes.firstOrNull { it.id == selectedRecipeId }
    val activeGuide = selectedRecipe?.guide
    if (
        page > 0 &&
        selectedRecipe != null &&
        activeGuide != null &&
        (activeGuide.kind == "grain" || activeGuide.kind == "beer")
    ) {
        GrainBeerWizard(
            recipe = selectedRecipe,
            guide = activeGuide,
            busy = state.busy,
            error = state.error,
            onBack = {
                page = 0
                validation = null
            },
            onCreate = onCreate,
        )
        return
    }
    val guide = activeGuide?.takeIf { it.kind == "sugar-wash" || it.kind == "wine" }
    val sugarGuide = guide?.takeIf { it.kind == "sugar-wash" }
    val wineGuide = guide?.wine?.takeIf { guide.kind == "wine" }
    val kind = BatchKind.entries.firstOrNull { it.name == kindName } ?: BatchKind.Distillate
    val sugar = parseLocalizedDouble(sugarText)
    val hydromodule = parseLocalizedDouble(hydroText)
    val sugarInRange = sugarGuide != null && sugar != null &&
        sugar in sugarGuide.sugarMinKg..sugarGuide.sugarMaxKg
    val sugarPlan = if (sugarGuide != null && sugarInRange && hydromodule != null && hydromodule > 0) {
        runCatching { BatchWizardRules.sugarWash(sugar!!, hydromodule) }.getOrNull()
    } else {
        null
    }
    val selectedWineBase = wineGuide?.bases?.firstOrNull { it.id == wineBaseId }
        ?: wineGuide?.bases?.firstOrNull { it.id == wineGuide.defaultBase }
    val wineAmount = parseLocalizedDouble(wineAmountText)
    val wineMeasuredPlato = parseLocalizedDouble(wineMeasuredPlatoText)
    val wineTargetPlato = parseLocalizedDouble(wineTargetPlatoText)
            ?: wineGuide?.defaultTargetPlato
    val winePlan = if (
        wineGuide != null &&
        selectedWineBase != null &&
        wineAmount != null &&
        wineMeasuredPlato != null &&
        wineTargetPlato != null &&
        wineStyleId.isNotBlank()
    ) {
        runCatching {
            BatchWizardRules.wine(
                guide = wineGuide,
                baseId = selectedWineBase.id,
                amountKg = wineAmount,
                measuredPlato = wineMeasuredPlato,
                targetPlato = wineTargetPlato,
                onSkins = wineOnSkins && selectedWineBase.skins,
                styleId = wineStyleId,
            )
        }.getOrNull()
    } else {
        null
    }
    val selectedYeast = guide?.let { recipeGuide ->
        recipeGuide.yeasts.firstOrNull { it.id == yeastId }
            ?: recipeGuide.yeasts.firstOrNull { it.id == recipeGuide.defaultYeast }
            ?: recipeGuide.yeasts.firstOrNull()
    }
    val recommendedProducts = when {
        sugarGuide != null && sugarPlan != null ->
            BatchWizardRules.recommendedProducts(sugarGuide, sugarPlan.sugarKg, selectedYeast?.id)
        wineGuide != null -> BatchWizardRules.productsForYeast(guide!!, selectedYeast?.id)
        else -> emptyList()
    }
    val selectedProduct = recommendedProducts.firstOrNull { it.name == productName }
    val resolvedSteps = when {
        sugarGuide != null -> BatchWizardRules.resolveSteps(
            recipeGuide = sugarGuide,
            steps = selectedRecipe?.steps.orEmpty(),
            plan = sugarPlan,
            yeastId = selectedYeast?.id,
            productName = selectedProduct?.name,
        )
        wineGuide != null -> BatchWizardRules.resolveWineSteps(
            guide = guide,
            steps = selectedRecipe?.steps.orEmpty(),
            plan = winePlan,
            yeastId = selectedYeast?.id,
            productName = selectedProduct?.name,
        )
        else -> selectedRecipe?.steps.orEmpty()
    }
    val plannedSteps = resolvedSteps.withDayOffsets()
    val dayZeroSteps = plannedSteps.filter { it.day == 0 }
    val completedIndices = parseStepIndices(completedText)
    val hasSetupSteps = guide != null && dayZeroSteps.isNotEmpty()
    val totalPages = if (guide != null) 4 else 3
    val brewPage = guide != null
    val isBrewPage = brewPage && page == 2
    val isPlanPage = page == totalPages - 1
    val estimatedPlato = sugarPlan?.estimatedPlato ?: winePlan?.estimatedPlato
    val estimatedGravity = sugarPlan?.estimatedGravity ?: winePlan?.estimatedGravity
    val plannedVolume = sugarPlan?.totalVolumeL ?: winePlan?.finalVolumeL

    fun selectWineBase(base: WineBase, recipeGuide: RecipeGuide, wine: WineGuide) {
        wineBaseId = base.id
        wineBaseGroup = base.group
        val concentrate = base.mode == "concentrate"
        wineAmountText = compactNumber(
            if (concentrate) wine.concentrateDefaultKg else wine.defaultAmountKg,
        )
        wineMeasuredPlatoText = compactNumber(
            if (concentrate) wine.concentrateDefaultPlato else base.sugarPct,
        )
        wineTargetPlatoText = compactNumber(wine.defaultTargetPlato)
        wineStyleId = wineStyleId.takeIf { id -> wine.styles.any { it.id == id } }
            ?: wine.defaultStyle
        wineOnSkins = !concentrate && base.skins && base.defaultOnSkins
        val currentYeast = recipeGuide.yeasts.firstOrNull { it.id == yeastId }
        if (currentYeast == null || (currentYeast.id == "wild" && !base.wildYeast)) {
            yeastId = recipeGuide.defaultYeast.orEmpty()
        }
        productName = ""
    }

    fun selectRecipe(recipe: RecipeTemplate?) {
        selectedRecipeId = recipe?.id
        validation = null
        platoText = ""
        completedText = ""
        setupCursor = 0
        productName = ""
        if (recipe == null) {
            title = ""
            kindName = BatchKind.Distillate.name
            volumeText = "20"
            sugarText = ""
            hydroText = ""
            yeastId = ""
            wineBaseId = ""
            wineBaseGroup = ""
            wineAmountText = ""
            wineMeasuredPlatoText = ""
            wineTargetPlatoText = ""
            wineStyleId = ""
            wineOnSkins = false
        } else {
            title = recipe.title
            kindName = recipe.kind.name
            volumeText = formatVolume(recipe.volume)
            val recipeGuide = recipe.guide
            if (recipeGuide?.kind == "wine" && recipeGuide.wine != null) {
                val wine = recipeGuide.wine
                val base = wine.bases.firstOrNull { it.id == wine.defaultBase }
                    ?: wine.bases.first()
                selectWineBase(base, recipeGuide, wine)
                sugarText = ""
                hydroText = ""
            } else {
                sugarText = recipeGuide?.let { compactNumber(it.sugarDefaultKg) }.orEmpty()
                hydroText = recipeGuide?.let { compactNumber(it.defaultHydromodule) }.orEmpty()
                yeastId = recipeGuide?.defaultYeast.orEmpty()
            }
        }
    }

    fun goBack() {
        if (page > 0) {
            page -= 1
            validation = null
        } else {
            onBack()
        }
    }

    fun validateSetup(): Boolean {
        if (title.isBlank()) {
            validation = "title"
            return false
        }
        if (sugarGuide != null) {
            if (!sugarInRange || sugarPlan == null) {
                validation = "sugar"
                return false
            }
        } else if (wineGuide != null) {
            if (winePlan == null) {
                validation = "wine"
                return false
            }
        } else {
            val volume = parseLocalizedDouble(volumeText)
            if (volume == null || volume <= 0) {
                validation = "volume"
                return false
            }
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

    fun finishSetupStep(markDone: Boolean) {
        val current = dayZeroSteps.getOrNull(setupCursor) ?: return
        if (markDone) {
            completedText = (completedIndices + current.index).sorted().joinToString(",")
        }
        setupCursor += 1
        if (setupCursor >= dayZeroSteps.size) {
            page = totalPages - 1
        }
    }

    fun create() {
        if (!validateSetup()) {
            page = 1
            return
        }
        val (actualGravity, actualValid) = actualGravityOrError()
        if (!actualValid) {
            validation = "plato"
            return
        }
        val volume = if (guide != null) {
            plannedVolume ?: return
        } else {
            parseLocalizedDouble(volumeText) ?: return
        }
        val actualPlato = parseLocalizedDouble(platoText)
        val notes = when {
            sugarGuide != null && sugarPlan != null -> buildList {
                add(stringResourceText("Сахар: %1\$s кг", compactNumber(sugarPlan.sugarKg)))
                add(stringResourceText("Вода: %1\$s л", compactNumber(sugarPlan.waterL)))
                add(
                    stringResourceText(
                        "Гидромодуль: 1:%1\$s",
                        compactNumber(sugarPlan.hydromodule),
                    ),
                )
                selectedYeast?.let {
                    add(stringResourceText("Дрожжи: %1\$s", it.title))
                }
                selectedProduct?.let {
                    add(stringResourceText("Продукт: %1\$s", it.name))
                }
                add(
                    stringResourceText(
                        "Расчётно: %1\$s °Plato (SG %2\$s)",
                        formatDecimal(sugarPlan.estimatedPlato, 1),
                        formatDecimal(sugarPlan.estimatedGravity, 3),
                    ),
                )
                if (actualGravity != null && actualPlato != null) {
                    add(
                        stringResourceText(
                            "Фактически: %1\$s °Plato (SG %2\$s)",
                            formatDecimal(actualPlato, 1),
                            formatDecimal(actualGravity, 3),
                        ),
                    )
                }
            }.joinToString("\n")
            wineGuide != null && winePlan != null -> buildList {
                add(
                    stringResourceText(
                        "Основа: %1\$s — %2\$s кг",
                        winePlan.base.title,
                        compactNumber(winePlan.amountKg),
                    ),
                )
                if (winePlan.base.mode == "juice") {
                    add(stringResourceText("Сок: %1\$s л", compactNumber(winePlan.juiceL)))
                    add(
                        stringResourceText(
                            "Измерено: %1\$s °Plato",
                            compactNumber(winePlan.measuredPlato),
                        ),
                    )
                }
                if (winePlan.addedSugarKg > 0.005) {
                    add(
                        stringResourceText(
                            "Сахар: %1\$s кг",
                            compactNumber(winePlan.addedSugarKg),
                        ),
                    )
                }
                if (winePlan.addedWaterL > 0.005) {
                    add(
                        stringResourceText(
                            "Вода: %1\$s л",
                            compactNumber(winePlan.addedWaterL),
                        ),
                    )
                }
                add(stringResourceText("Стиль: %1\$s", winePlan.style.title))
                add(
                    stringResourceText(
                        "На мезге: %1\$s",
                        if (winePlan.onSkins) "да" else "нет",
                    ),
                )
                selectedYeast?.let {
                    add(stringResourceText("Дрожжи: %1\$s", it.title))
                }
                selectedProduct?.let {
                    add(stringResourceText("Штамм: %1\$s", it.name))
                }
                if (winePlan.sweetenSugarKg > 0.005) {
                    add(
                        stringResourceText(
                            "Сахар для подслащивания: %1\$s кг",
                            compactNumber(winePlan.sweetenSugarKg),
                        ),
                    )
                }
                winePlan.fortifySpiritL?.let { spirit ->
                    if (spirit > 0.005) {
                        add(
                            stringResourceText(
                                "Спирт 40 %% для крепления: %1\$s л (до %2\$s %%)",
                                compactNumber(spirit),
                                compactNumber(winePlan.fortifyTargetAbv ?: 0.0),
                            ),
                        )
                    }
                }
                if (winePlan.sparkling && winePlan.carbonationSugarKg > 0.005) {
                    add(
                        stringResourceText(
                            "Тиражный сахар: %1\$s кг",
                            compactNumber(winePlan.carbonationSugarKg),
                        ),
                    )
                }
                add(
                    stringResourceText(
                        "Расчётно: %1\$s °Plato (SG %2\$s), около %3\$s %%",
                        formatDecimal(winePlan.estimatedPlato, 1),
                        formatDecimal(winePlan.estimatedGravity, 3),
                        formatDecimal(winePlan.expectedAbv, 1),
                    ),
                )
                if (actualGravity != null && actualPlato != null) {
                    add(
                        stringResourceText(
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
                recipe = selectedRecipe,
                title = title.trim(),
                kind = kind,
                volume = volume,
                notes = notes,
                initialGravity = actualGravity,
                initialNote = if (actualGravity != null) "Начальный замер" else null,
                resolvedSteps = if (guide != null) resolvedSteps else null,
                completedStepIndices = if (guide != null) completedIndices else emptySet(),
            ),
        )
    }

    val validationMessage = when (validation) {
        "title" -> stringResource(R.string.new_batch_title_invalid)
        "volume" -> stringResource(R.string.new_batch_volume_invalid)
        "sugar" -> stringResource(
            R.string.new_batch_sugar_invalid,
            compactNumber(sugarGuide?.sugarMinKg ?: 0.0),
            compactNumber(sugarGuide?.sugarMaxKg ?: 0.0),
        )
        "wine" -> stringResource(R.string.new_batch_wine_invalid)
        else -> null
    }
    val pageTitles = if (guide != null) {
        listOf(
            stringResource(R.string.new_batch_step_choose),
            stringResource(R.string.new_batch_step_setup),
            stringResource(
                if (wineGuide != null) {
                    R.string.new_batch_step_wine_brew
                } else {
                    R.string.new_batch_step_brew
                },
            ),
            stringResource(R.string.new_batch_step_plan),
        )
    } else {
        listOf(
            stringResource(R.string.new_batch_step_choose),
            stringResource(R.string.new_batch_step_setup),
            stringResource(R.string.new_batch_step_plan),
        )
    }

    BackHandler(onBack = ::goBack)
    LaunchedEffect(Unit) {
        onRetryRecipes()
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            DistillariumTopBar(
                title = stringResource(R.string.new_batch_title),
                subtitle = stringResource(R.string.new_batch_step_progress, page + 1, totalPages),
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
                    if (page > 0) {
                        OutlinedButton(
                            onClick = ::goBack,
                            enabled = !state.busy,
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(stringResource(R.string.new_batch_back))
                        }
                    }
                    val reviewFromBrew = isBrewPage && hasSetupSteps
                    Button(
                        onClick = {
                            when {
                                reviewFromBrew -> {
                                    validation = null
                                    page = totalPages - 1
                                }
                                page == 0 -> {
                                    validation = null
                                    page = 1
                                }
                                page == 1 -> if (validateSetup()) page = 2
                                isPlanPage -> create()
                                else -> {
                                    validation = null
                                    page += 1
                                }
                            }
                        },
                        enabled = !state.busy,
                        modifier = Modifier.weight(if (page > 0) 1.4f else 1f),
                    ) {
                        Text(
                            when {
                                state.busy -> stringResource(R.string.new_batch_creating)
                                reviewFromBrew -> stringResource(R.string.new_batch_setup_review)
                                !isPlanPage -> stringResource(R.string.new_batch_next)
                                else -> stringResource(R.string.new_batch_create)
                            },
                        )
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
                StepIndicator(page = page, totalPages = totalPages, title = pageTitles[page])
            }
            state.error?.let { error ->
                item(key = "error") {
                    ErrorBlock(message = error)
                }
            }
            when {
                page == 0 -> {
                    item(key = "intro") {
                        Text(
                            text = stringResource(R.string.new_batch_intro),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    item(key = "templates-title") {
                        SectionTitle(stringResource(R.string.new_batch_template))
                    }
                    item(key = "blank") {
                        TemplateCard(
                            selected = selectedRecipeId == null,
                            title = stringResource(R.string.new_batch_blank),
                            short = stringResource(R.string.new_batch_blank_short),
                            meta = "",
                            onClick = { selectRecipe(null) },
                        )
                    }
                    state.recipesError?.let {
                        item(key = "recipes-error") {
                            ErrorBlock(
                                message = stringResource(R.string.new_batch_recipes_error),
                                onRetry = onRetryRecipes,
                            )
                        }
                    }
                    items(state.recipes, key = { "recipe-${it.id}" }) { recipe ->
                        TemplateCard(
                            selected = selectedRecipeId == recipe.id,
                            title = recipe.title,
                            short = recipe.short,
                            meta = templateMeta(recipe),
                            onClick = { selectRecipe(recipe) },
                        )
                    }
                    if (state.recipes.isEmpty() && state.recipesError == null && !state.loading) {
                        item(key = "no-recipes") {
                            Text(
                                text = stringResource(R.string.new_batch_no_recipes),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                page == 1 -> {
                    if (guide != null) {
                        item(key = "title-field") {
                            OutlinedTextField(
                                value = title,
                                onValueChange = { title = it; validation = null },
                                modifier = Modifier.fillMaxWidth(),
                                label = { Text(stringResource(R.string.new_batch_name)) },
                                placeholder = { Text(stringResource(R.string.new_batch_name_hint)) },
                                singleLine = true,
                                isError = validation == "title",
                            )
                        }
                        if (sugarGuide != null) {
                            item(key = "calc") {
                                SugarWashCalculatorCard(
                                    guide = sugarGuide,
                                    sugarText = sugarText,
                                    onSugarChange = { value ->
                                        if (value.all { it.isDigit() || it == ',' || it == '.' }) {
                                            sugarText = value
                                            validation = null
                                        }
                                    },
                                    hydroText = hydroText,
                                    onHydroChange = { hydroText = it; validation = null },
                                    plan = sugarPlan,
                                    sugarError = sugarText.isNotBlank() && !sugarInRange,
                                )
                            }
                        } else if (wineGuide != null) {
                            val activeBase = selectedWineBase
                            if (activeBase != null) {
                                item(key = "wine-base") {
                                    WineBaseSelectorCard(
                                        wine = wineGuide,
                                        selectedGroup = wineBaseGroup.ifBlank { activeBase.group },
                                        selectedBase = activeBase,
                                        onGroupSelect = { wineBaseGroup = it },
                                        onSelect = { base ->
                                            selectWineBase(base, guide, wineGuide)
                                            validation = null
                                        },
                                    )
                                }
                                item(key = "wine-params") {
                                    WineParamsCard(
                                        wine = wineGuide,
                                        base = activeBase,
                                        amountText = wineAmountText,
                                        onAmountChange = { value ->
                                            if (value.all { it.isDigit() || it == ',' || it == '.' }) {
                                                wineAmountText = value
                                                validation = null
                                            }
                                        },
                                        measuredText = wineMeasuredPlatoText,
                                        onMeasuredChange = { value ->
                                            if (value.all { it.isDigit() || it == ',' || it == '.' }) {
                                                wineMeasuredPlatoText = value
                                                validation = null
                                            }
                                        },
                                        targetText = wineTargetPlatoText,
                                        onTargetSelect = { value ->
                                            wineTargetPlatoText = compactNumber(value)
                                            validation = null
                                        },
                                        onSkins = wineOnSkins,
                                        onSkinsChange = { wineOnSkins = it; validation = null },
                                        plan = winePlan,
                                    )
                                }
                                item(key = "wine-styles") {
                                    WineStyleCard(
                                        styles = wineGuide.styles,
                                        selectedStyleId = wineStyleId,
                                        onSelect = { id -> wineStyleId = id; validation = null },
                                    )
                                }
                            }
                        }
                        val availableYeasts = if (
                            wineGuide != null && selectedWineBase?.wildYeast == false
                        ) {
                            guide.yeasts.filter { it.id != "wild" }
                        } else {
                            guide.yeasts
                        }
                        if (availableYeasts.isNotEmpty()) {
                            item(key = "yeast") {
                                YeastSelectorCard(
                                    yeasts = availableYeasts,
                                    selectedYeast = selectedYeast,
                                    hint = if (wineGuide != null) {
                                        stringResource(R.string.new_batch_wine_yeast_hint)
                                    } else {
                                        null
                                    },
                                    onSelect = { option ->
                                        yeastId = option.id
                                        productName = ""
                                        validation = null
                                    },
                                )
                            }
                            val showProducts = selectedYeast != null && (
                                sugarGuide != null ||
                                    (wineGuide != null && selectedYeast.id != "wild" && recommendedProducts.isNotEmpty())
                                )
                            if (showProducts) {
                                item(key = "yeast-products") {
                                    val groupTitle = if (wineGuide != null) {
                                        stringResource(R.string.new_batch_wine_yeast_products)
                                    } else {
                                        when (BatchWizardRules.sugarGroup(sugarPlan?.sugarKg ?: 0.0)) {
                                            "6" -> stringResource(R.string.new_batch_group_6)
                                            "8-10" -> stringResource(R.string.new_batch_group_8_10)
                                            "25" -> stringResource(R.string.new_batch_group_25)
                                            else -> stringResource(R.string.new_batch_group_50)
                                        }
                                    }
                                    YeastProductsCard(
                                        yeast = selectedYeast!!,
                                        groupTitle = groupTitle,
                                        products = recommendedProducts,
                                        selectedProduct = selectedProduct,
                                        onSelect = { product ->
                                            productName = if (product != null && productName == product.name) {
                                                ""
                                            } else {
                                                product?.name.orEmpty()
                                            }
                                        },
                                    )
                                }
                            }
                        }
                    } else {
                        item(key = "params") {
                            BatchParameters(
                                title = title,
                                onTitleChange = { title = it; validation = null },
                                volumeText = volumeText,
                                onVolumeChange = { volumeText = it; validation = null },
                                kind = kind,
                                onKindChange = { kindName = it.name },
                            )
                        }
                        selectedRecipe?.let { recipe ->
                            item(key = "recipe-info") {
                                RecipeIngredientsCard(recipe)
                            }
                        }
                    }
                    if (validationMessage != null) {
                        item(key = "validation") {
                            ErrorBlock(message = validationMessage)
                        }
                    }
                }

                isBrewPage -> {
                    if (dayZeroSteps.isEmpty()) {
                        item(key = "no-setup") {
                            EmptyBlock(
                                title = stringResource(R.string.new_batch_step_brew),
                                text = stringResource(R.string.new_batch_no_setup_steps),
                            )
                        }
                    } else {
                        item(key = "setup-help") {
                            Text(
                                text = stringResource(R.string.new_batch_setup_help),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        val current = dayZeroSteps.getOrNull(setupCursor)
                        if (current != null) {
                            item(key = "setup-step") {
                                InteractiveStepCard(
                                    step = current.step,
                                    position = setupCursor + 1,
                                    total = dayZeroSteps.size,
                                    onDone = { finishSetupStep(markDone = true) },
                                    onSkip = { finishSetupStep(markDone = false) },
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
                        } else {
                            item(key = "setup-done") {
                                EmptyBlock(
                                    title = stringResource(R.string.new_batch_setup_all_done_title),
                                    text = stringResource(R.string.new_batch_setup_all_done),
                                    actionLabel = stringResource(R.string.new_batch_setup_review),
                                    onAction = { page = totalPages - 1 },
                                )
                            }
                        }
                    }
                }

                else -> {
                    item(key = "summary") {
                        if (wineGuide != null && winePlan != null) {
                            WinePlanSummaryCard(
                                title = title,
                                recipe = selectedRecipe,
                                plan = winePlan,
                                yeast = selectedYeast,
                                product = selectedProduct,
                            )
                        } else {
                            PlanSummaryCard(
                                title = title,
                                recipe = selectedRecipe,
                                kind = kind,
                                volume = plannedVolume
                                    ?: parseLocalizedDouble(volumeText)
                                    ?: 0.0,
                                plan = sugarPlan,
                                yeast = selectedYeast,
                                product = selectedProduct,
                            )
                        }
                    }
                    selectedRecipe?.let { recipe ->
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
                                key = { index, item -> "plan-step-$index-${item.step.title}" },
                            ) { _, item ->
                                PlanStepCard(
                                    index = item.index + 1,
                                    step = item.step,
                                    day = item.day,
                                    doneHint = item.day == 0 && item.index in completedIndices,
                                )
                            }
                        }
                        val tips = recipe.guide?.tips.orEmpty()
                        if (tips.isNotEmpty()) {
                            item(key = "tips-title") {
                                SectionTitle(stringResource(R.string.new_batch_tips))
                            }
                            items(tips, key = { "tip-${it.title}" }) { tip ->
                                TipCard(title = tip.title, text = tip.text)
                            }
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
                                        if (value.all { it.isDigit() || it == ',' || it == '.' || it == '-' }) {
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
internal fun StepIndicator(page: Int, totalPages: Int, title: String) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = stringResource(R.string.new_batch_step_progress, page + 1, totalPages),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                repeat(totalPages) { index ->
                    Surface(
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(4.dp),
                        color = if (index <= page) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
                        },
                    ) {
                        Text(text = "", modifier = Modifier.padding(vertical = 2.dp))
                    }
                }
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
        }
    }
}

@Composable
private fun WineBaseSelectorCard(
    wine: WineGuide,
    selectedGroup: String,
    selectedBase: WineBase,
    onGroupSelect: (String) -> Unit,
    onSelect: (WineBase) -> Unit,
) {
    val groups = wine.bases.map { it.group }.distinct()
    val bases = wine.bases.filter { it.group == selectedGroup }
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
        ) {
            Text(
                text = stringResource(R.string.new_batch_wine_base_title),
                style = MaterialTheme.typography.titleSmall,
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(groups, key = { it }) { group ->
                    FilterChip(
                        selected = group == selectedGroup,
                        onClick = { onGroupSelect(group) },
                        label = { Text(group) },
                    )
                }
            }
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                bases.forEach { base ->
                    val selected = base.id == selectedBase.id
                    val meta = if (base.mode == "concentrate") {
                        stringResource(
                            R.string.new_batch_wine_base_meta_concentrate,
                            compactNumber(base.sugarPct),
                        )
                    } else {
                        stringResource(
                            R.string.new_batch_wine_base_meta,
                            compactNumber(base.sugarPct),
                            compactNumber(base.yieldLPerKg),
                        )
                    }
                    Surface(
                        onClick = { onSelect(base) },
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
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = base.title,
                                style = MaterialTheme.typography.titleSmall,
                            )
                            Text(
                                text = meta,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            if (base.note.isNotBlank()) {
                                Text(
                                    text = base.note,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WineParamsCard(
    wine: WineGuide,
    base: WineBase,
    amountText: String,
    onAmountChange: (String) -> Unit,
    measuredText: String,
    onMeasuredChange: (String) -> Unit,
    targetText: String,
    onTargetSelect: (Double) -> Unit,
    onSkins: Boolean,
    onSkinsChange: (Boolean) -> Unit,
    plan: BatchWizardRules.WinePlan?,
) {
    val concentrate = base.mode == "concentrate"
    val targetValue = parseLocalizedDouble(targetText)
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
        ) {
            Text(
                text = stringResource(R.string.new_batch_wine_calc_title),
                style = MaterialTheme.typography.titleSmall,
            )
            if (base.note.isNotBlank()) {
                Text(
                    text = base.note,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            OutlinedTextField(
                value = amountText,
                onValueChange = onAmountChange,
                modifier = Modifier.fillMaxWidth(),
                label = {
                    Text(
                        stringResource(
                            if (concentrate) {
                                R.string.new_batch_wine_amount_concentrate
                            } else {
                                R.string.new_batch_wine_amount
                            },
                        ),
                    )
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            )
            OutlinedTextField(
                value = measuredText,
                onValueChange = onMeasuredChange,
                modifier = Modifier.fillMaxWidth(),
                label = {
                    Text(
                        stringResource(
                            if (concentrate) {
                                R.string.new_batch_wine_measured_concentrate
                            } else {
                                R.string.new_batch_wine_measured
                            },
                        ),
                    )
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            )
            if (!concentrate && base.skins) {
                Text(
                    text = stringResource(R.string.new_batch_wine_skins),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = onSkins,
                        onClick = { onSkinsChange(true) },
                        label = { Text(stringResource(R.string.new_batch_wine_on_skins)) },
                    )
                    FilterChip(
                        selected = !onSkins,
                        onClick = { onSkinsChange(false) },
                        label = { Text(stringResource(R.string.new_batch_wine_no_skins)) },
                    )
                }
                Text(
                    text = stringResource(R.string.new_batch_wine_skins_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                text = stringResource(R.string.new_batch_wine_target),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(wine.targetPlatos, key = { it.toString() }) { option ->
                    val selected = targetValue != null &&
                        kotlin.math.abs(targetValue - option) < 1e-6
                    FilterChip(
                        selected = selected,
                        onClick = { onTargetSelect(option) },
                        label = {
                            Text(
                                stringResource(
                                    R.string.new_batch_wine_target_option,
                                    compactNumber(option),
                                ),
                            )
                        },
                    )
                }
            }
            if (plan != null) {
                if (plan.base.mode == "juice") {
                    PlanMetricRow(
                        label = stringResource(R.string.new_batch_wine_juice),
                        value = stringResource(
                            R.string.new_batch_liters,
                            compactNumber(plan.juiceL),
                        ),
                    )
                }
                if (plan.addedSugarKg > 0.005) {
                    PlanMetricRow(
                        label = stringResource(R.string.new_batch_wine_add_sugar),
                        value = formatDecimal(plan.addedSugarKg, 2)
                            .trimEnd('0')
                            .trimEnd(',') + " кг",
                    )
                }
                if (plan.addedWaterL > 0.005) {
                    PlanMetricRow(
                        label = stringResource(R.string.new_batch_wine_add_water),
                        value = stringResource(
                            R.string.new_batch_liters,
                            compactNumber(plan.addedWaterL),
                        ),
                    )
                }
                PlanMetricRow(
                    label = stringResource(R.string.new_batch_plan_volume),
                    value = stringResource(
                        R.string.new_batch_liters,
                        compactNumber(plan.finalVolumeL),
                    ),
                )
                PlanMetricRow(
                    label = stringResource(R.string.new_batch_plan_abv),
                    value = stringResource(
                        R.string.new_batch_percent,
                        formatDecimal(plan.expectedAbv, 1),
                    ),
                )
                PlanMetricRow(
                    label = stringResource(R.string.new_batch_plan_plato),
                    value = stringResource(
                        R.string.new_batch_plato_value,
                        formatDecimal(plan.estimatedPlato, 1),
                    ),
                    secondary = stringResource(
                        R.string.new_batch_plan_sg,
                        formatDecimal(plan.estimatedGravity, 3),
                    ),
                )
                if (plan.sweetenSugarKg > 0.005) {
                    PlanMetricRow(
                        label = stringResource(R.string.new_batch_wine_sweeten),
                        value = compactNumber(plan.sweetenSugarKg) + " кг",
                    )
                }
                plan.fortifySpiritL?.takeIf { it > 0.005 }?.let { spirit ->
                    PlanMetricRow(
                        label = stringResource(R.string.new_batch_wine_fortify),
                        value = stringResource(
                            R.string.new_batch_liters,
                            compactNumber(spirit),
                        ),
                        secondary = stringResource(
                            R.string.new_batch_wine_fortify_secondary,
                            compactNumber(plan.fortifyTargetAbv ?: 0.0),
                        ),
                    )
                }
                if (plan.sparkling && plan.carbonationSugarKg > 0.005) {
                    PlanMetricRow(
                        label = stringResource(R.string.new_batch_wine_carbonation),
                        value = compactNumber(plan.carbonationSugarKg) + " кг",
                    )
                }
            }
        }
    }
}

@Composable
private fun WineStyleCard(
    styles: List<WineStyle>,
    selectedStyleId: String,
    onSelect: (String) -> Unit,
) {
    val selected = styles.firstOrNull { it.id == selectedStyleId }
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
        ) {
            Text(
                text = stringResource(R.string.new_batch_wine_style_title),
                style = MaterialTheme.typography.titleSmall,
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(styles, key = { it.id }) { style ->
                    FilterChip(
                        selected = selectedStyleId == style.id,
                        onClick = { onSelect(style.id) },
                        label = { Text(style.title) },
                    )
                }
            }
            selected?.let { style ->
                Text(
                    text = style.short,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = style.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = stringResource(
                        R.string.new_batch_wine_style_residual,
                        style.residualSugar,
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun WinePlanSummaryCard(
    title: String,
    recipe: RecipeTemplate?,
    plan: BatchWizardRules.WinePlan,
    yeast: YeastOption?,
    product: YeastProduct?,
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
            Text(
                text = recipe?.let {
                    stringResource(R.string.new_batch_review_recipe, it.title)
                } ?: stringResource(R.string.new_batch_review_blank),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
            Text(
                text = stringResource(
                    R.string.new_batch_wine_summary_base,
                    plan.base.title,
                    compactNumber(plan.amountKg),
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
            if (plan.base.mode == "juice") {
                Text(
                    text = stringResource(
                        R.string.new_batch_wine_summary_juice,
                        compactNumber(plan.juiceL),
                        compactNumber(plan.measuredPlato),
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            } else {
                Text(
                    text = stringResource(
                        R.string.new_batch_wine_summary_measured,
                        compactNumber(plan.measuredPlato),
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
            val additions = buildList {
                if (plan.addedSugarKg > 0.005) {
                    add(stringResourceText("Сахар: %1\$s кг", compactNumber(plan.addedSugarKg)))
                }
                if (plan.addedWaterL > 0.005) {
                    add(stringResourceText("Вода: %1\$s л", compactNumber(plan.addedWaterL)))
                }
            }
            if (additions.isNotEmpty()) {
                Text(
                    text = additions.joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
            Text(
                text = stringResource(
                    R.string.new_batch_wine_summary_target,
                    compactNumber(plan.targetPlato),
                    formatDecimal(plan.estimatedGravity, 3),
                    formatDecimal(plan.expectedAbv, 1),
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
            Text(
                text = stringResource(
                    R.string.new_batch_wine_summary_style,
                    plan.style.title,
                    plan.style.residualSugar,
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
            if (plan.sweetenSugarKg > 0.005) {
                Text(
                    text = stringResource(
                        R.string.new_batch_wine_summary_sweeten,
                        compactNumber(plan.sweetenSugarKg),
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
            plan.fortifySpiritL?.takeIf { it > 0.005 }?.let { spirit ->
                Text(
                    text = stringResource(
                        R.string.new_batch_wine_summary_fortify,
                        compactNumber(spirit),
                        compactNumber(plan.fortifyTargetAbv ?: 0.0),
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
            if (plan.sparkling && plan.carbonationSugarKg > 0.005) {
                Text(
                    text = stringResource(
                        R.string.new_batch_wine_summary_carbonation,
                        compactNumber(plan.carbonationSugarKg),
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
            yeast?.let {
                Text(
                    text = stringResource(R.string.new_batch_yeast_summary, it.title),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
            product?.let {
                Text(
                    text = stringResource(R.string.new_batch_product_summary, it.name),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
        }
    }
}

@Composable
private fun SugarWashCalculatorCard(
    guide: RecipeGuide,
    sugarText: String,
    onSugarChange: (String) -> Unit,
    hydroText: String,
    onHydroChange: (String) -> Unit,
    plan: BatchWizardRules.SugarWashPlan?,
    sugarError: Boolean,
) {
    val selectedHydro = parseLocalizedDouble(hydroText)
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
        ) {
            Text(
                text = stringResource(R.string.new_batch_calc_title),
                style = MaterialTheme.typography.titleSmall,
            )
            OutlinedTextField(
                value = sugarText,
                onValueChange = onSugarChange,
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.new_batch_sugar)) },
                placeholder = { Text(stringResource(R.string.new_batch_sugar_hint)) },
                singleLine = true,
                isError = sugarError,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            )
            Text(
                text = stringResource(R.string.new_batch_hydromodule),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(guide.hydromodules, key = { it.toString() }) { option ->
                    FilterChip(
                        selected = selectedHydro != null &&
                            kotlin.math.abs(selectedHydro - option) < 1e-6,
                        onClick = { onHydroChange(compactNumber(option)) },
                        label = {
                            Text(
                                stringResource(
                                    R.string.new_batch_hydromodule_option,
                                    compactNumber(option),
                                ),
                            )
                        },
                    )
                }
            }
            if (plan != null) {
                PlanMetricRow(
                    label = stringResource(R.string.new_batch_plan_water),
                    value = stringResource(R.string.new_batch_liters, compactNumber(plan.waterL)),
                )
                PlanMetricRow(
                    label = stringResource(R.string.new_batch_plan_volume),
                    value = stringResource(
                        R.string.new_batch_liters,
                        compactNumber(plan.totalVolumeL),
                    ),
                )
                PlanMetricRow(
                    label = stringResource(R.string.new_batch_plan_abv),
                    value = stringResource(
                        R.string.new_batch_percent,
                        formatDecimal(plan.expectedAbv, 1),
                    ),
                )
                PlanMetricRow(
                    label = stringResource(R.string.new_batch_plan_plato),
                    value = stringResource(
                        R.string.new_batch_plato_value,
                        formatDecimal(plan.estimatedPlato, 1),
                    ),
                    secondary = stringResource(
                        R.string.new_batch_plan_sg,
                        formatDecimal(plan.estimatedGravity, 3),
                    ),
                )
                Text(
                    text = stringResource(R.string.new_batch_calc_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
internal fun YeastSelectorCard(
    yeasts: List<YeastOption>,
    selectedYeast: YeastOption?,
    hint: String? = null,
    onSelect: (YeastOption) -> Unit,
) {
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
        ) {
            Text(
                text = stringResource(R.string.new_batch_yeast),
                style = MaterialTheme.typography.titleSmall,
            )
            if (hint != null) {
                Text(
                    text = hint,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(yeasts, key = { it.id }) { option ->
                    FilterChip(
                        selected = selectedYeast?.id == option.id,
                        onClick = { onSelect(option) },
                        label = { Text(option.title) },
                    )
                }
            }
            selectedYeast?.let { yeast ->
                Text(
                    text = yeast.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = stringResource(
                        R.string.new_batch_yeast_temperature,
                        yeast.temperature,
                    ),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

@Composable
internal fun YeastProductsCard(
    yeast: YeastOption,
    groupTitle: String,
    products: List<YeastProduct>,
    selectedProduct: YeastProduct?,
    onSelect: (YeastProduct?) -> Unit,
) {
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
        ) {
            if (products.isEmpty()) {
                Text(
                    text = stringResource(
                        R.string.new_batch_yeast_no_products,
                        yeast.title,
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Text(
                    text = stringResource(R.string.new_batch_yeast_recommended, groupTitle),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    products.forEach { product ->
                        val selected = selectedProduct?.name == product.name
                        Surface(
                            onClick = { onSelect(if (selected) null else product) },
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
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text(
                                    text = product.name,
                                    style = MaterialTheme.typography.titleSmall,
                                )
                                if (product.note.isNotBlank()) {
                                    Text(
                                        text = product.note,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
                Text(
                    text = stringResource(R.string.new_batch_yeast_product_optional),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
internal fun InteractiveStepCard(
    step: RecipeStep,
    position: Int,
    total: Int,
    onDone: () -> Unit,
    onSkip: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = stringResource(R.string.new_batch_setup_progress, position, total),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
            Text(
                text = step.title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
            step.description?.takeIf { it.isNotBlank() }?.let { text ->
                Text(
                    text = text,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
            if (step.wikiId != null) {
                Text(
                    text = stringResource(R.string.new_batch_setup_article_hint),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.75f),
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = onSkip,
                    modifier = Modifier.weight(1f),
                ) {
                    Text(stringResource(R.string.new_batch_setup_skip))
                }
                Button(
                    onClick = onDone,
                    modifier = Modifier.weight(1.4f),
                ) {
                    Text(stringResource(R.string.new_batch_setup_done))
                }
            }
        }
    }
}

@Composable
internal fun PlanMetricRow(
    label: String,
    value: String,
    secondary: String? = null,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
            )
            if (secondary != null) {
                Text(
                    text = secondary,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun RecipeIngredientsCard(recipe: RecipeTemplate) {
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
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = stringResource(R.string.new_batch_ingredients),
                style = MaterialTheme.typography.titleSmall,
            )
            if (recipe.ingredients.isEmpty()) {
                Text(
                    text = recipe.short,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                recipe.ingredients.forEach { ingredient ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = ingredient.name,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = ingredient.amount,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PlanSummaryCard(
    title: String,
    recipe: RecipeTemplate?,
    kind: BatchKind,
    volume: Double,
    plan: BatchWizardRules.SugarWashPlan?,
    yeast: YeastOption?,
    product: YeastProduct?,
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
            Text(
                text = recipe?.let {
                    stringResource(R.string.new_batch_review_recipe, it.title)
                } ?: stringResource(R.string.new_batch_review_blank),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
            Text(
                text = listOf(
                    kindLabel(kind),
                    stringResource(R.string.new_batch_liters, compactNumber(volume)),
                ).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
            if (plan != null) {
                Text(
                    text = listOf(
                        stringResource(R.string.new_batch_notes_sugar, compactNumber(plan.sugarKg)),
                        stringResource(R.string.new_batch_notes_water, compactNumber(plan.waterL)),
                        stringResource(
                            R.string.new_batch_notes_hydro,
                            compactNumber(plan.hydromodule),
                        ),
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
            yeast?.let {
                Text(
                    text = stringResource(R.string.new_batch_yeast_summary, it.title),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
            product?.let {
                Text(
                    text = stringResource(R.string.new_batch_product_summary, it.name),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
        }
    }
}

@Composable
internal fun PlanStepCard(
    index: Int,
    step: RecipeStep,
    day: Int,
    doneHint: Boolean,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = if (doneHint) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        border = BorderStroke(
            1.dp,
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f),
        ),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Text(
                    text = "$index. ${step.title}",
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = if (doneHint) {
                        stringResource(R.string.new_batch_setup_done_short)
                    } else if (day == 0) {
                        stringResource(R.string.new_batch_day_zero)
                    } else {
                        stringResource(R.string.new_batch_day_n, day)
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(start = 8.dp),
                )
            }
            step.description?.takeIf { it.isNotBlank() }?.let { text ->
                Text(
                    text = text,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun TipCard(title: String, text: String) {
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
private fun BatchParameters(
    title: String,
    onTitleChange: (String) -> Unit,
    volumeText: String,
    onVolumeChange: (String) -> Unit,
    kind: BatchKind,
    onKindChange: (BatchKind) -> Unit,
) {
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
        ) {
            Text(
                text = stringResource(R.string.new_batch_params),
                style = MaterialTheme.typography.titleSmall,
            )
            OutlinedTextField(
                value = title,
                onValueChange = onTitleChange,
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.new_batch_name)) },
                placeholder = { Text(stringResource(R.string.new_batch_name_hint)) },
                singleLine = true,
            )
            OutlinedTextField(
                value = volumeText,
                onValueChange = { value ->
                    if (value.all { it.isDigit() || it == ',' || it == '.' }) {
                        onVolumeChange(value)
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.new_batch_volume)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            )
            Text(
                text = stringResource(R.string.new_batch_type),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(BatchKind.entries, key = { it.name }) { option ->
                    FilterChip(
                        selected = kind == option,
                        onClick = { onKindChange(option) },
                        label = { Text(kindLabel(option)) },
                    )
                }
            }
        }
    }
}

@Composable
private fun TemplateCard(
    selected: Boolean,
    title: String,
    short: String,
    meta: String,
    onClick: () -> Unit,
) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (selected) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceContainerLow
            },
        ),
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
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(text = title, style = MaterialTheme.typography.titleSmall)
            if (short.isNotBlank()) {
                Text(
                    text = short,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (selected) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (meta.isNotBlank()) {
                Text(
                    text = meta,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

@Composable
private fun templateMeta(recipe: RecipeTemplate): String {
    val parts = mutableListOf(
        kindLabel(recipe.kind),
        stringResource(R.string.new_batch_steps_count, recipe.steps.size),
    )
    if (recipe.ingredients.isNotEmpty()) {
        parts += stringResource(R.string.new_batch_ingredients_count, recipe.ingredients.size)
    }
    if (recipe.guide?.kind == "sugar-wash" || recipe.guide?.kind == "wine") {
        parts += stringResource(R.string.new_batch_meta_calculator)
    }
    val volume = recipe.expected.volume ?: recipe.volume
    val abv = recipe.expected.abv
    parts += if (abv != null && abv > 0) {
        stringResource(
            R.string.new_batch_expected,
            formatVolume(volume),
            formatDecimal(abv, 1),
        )
    } else {
        stringResource(R.string.new_batch_expected_volume, formatVolume(volume))
    }
    return parts.joinToString(" · ")
}

private fun List<RecipeStep>.withDayOffsets(): List<PlannedStep> {
    var day = 0
    return mapIndexed { index, step ->
        day += step.afterDays
        PlannedStep(index = index, step = step, day = day)
    }
}

private fun parseStepIndices(value: String): Set<Int> =
    value.split(',')
        .mapNotNull { it.trim().toIntOrNull() }
        .filter { it >= 0 }
        .toSet()

private fun compactNumber(value: Double): String =
    formatDecimal(value, 2).trimEnd('0').trimEnd(',')

private fun stringResourceText(format: String, vararg args: Any): String =
    String.format(Locale.forLanguageTag("ru"), format, *args)
