package ru.distillarium.batches

import android.content.Context
import java.time.ZoneId
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import ru.distillarium.calculators.CalcResult
import ru.distillarium.calculators.Calculator
import ru.distillarium.recipes.RecipeStep
import ru.distillarium.recipes.RecipeTemplate

/**
 * Единственная точка доступа к пользовательским партиям.
 * Контент сюда не пишет: шаблон копируется в обычные строки user.db.
 */
class BatchRepository(
    context: Context,
    private val clock: () -> Long = System::currentTimeMillis,
    private val zone: ZoneId = ZoneId.systemDefault(),
) {
    private val database = UserDatabase(context)
    private val mutex = Mutex()

    suspend fun all(): List<BatchDetails> = withContext(Dispatchers.IO) {
        mutex.withLock {
            database.batches().map { batch -> loadDetails(batch) }
        }
    }

    suspend fun details(batchId: Long): BatchDetails? = withContext(Dispatchers.IO) {
        mutex.withLock {
            database.batch(batchId)?.let(::loadDetails)
        }
    }

    suspend fun createFromRecipe(
        recipe: RecipeTemplate,
        title: String,
        kind: BatchKind,
        volume: Double,
        notes: String? = null,
        initialGravity: Double? = null,
        initialNote: String? = null,
        resolvedSteps: List<RecipeStep>? = null,
        completedStepIndices: Set<Int> = emptySet(),
    ): Long = withContext(Dispatchers.IO) {
        mutex.withLock {
            val startedAt = clock()
            val sourceSteps = resolvedSteps ?: recipe.steps
            val dueDates = BatchRules.templateDueDates(startedAt, sourceSteps, zone)
            val steps = sourceSteps.mapIndexed { index, step ->
                BatchStep(
                    id = 0,
                    batchId = 0,
                    title = step.title,
                    dueAt = dueDates[index],
                    doneAt = if (index in completedStepIndices) startedAt else null,
                    wikiId = step.wikiId,
                    description = step.description,
                    position = index,
                )
            }
            insertBatch(
                title = title,
                kind = kind,
                volume = volume,
                startedAt = startedAt,
                recipeId = recipe.id,
                steps = steps,
                notes = notes,
                initialGravity = initialGravity,
                initialNote = initialNote,
            )
        }
    }

    suspend fun createBlank(
        title: String,
        kind: BatchKind,
        volume: Double,
        notes: String? = null,
        initialGravity: Double? = null,
        initialNote: String? = null,
    ): Long = withContext(Dispatchers.IO) {
        mutex.withLock {
            insertBatch(
                title = title,
                kind = kind,
                volume = volume,
                startedAt = clock(),
                recipeId = null,
                steps = emptyList(),
                notes = notes,
                initialGravity = initialGravity,
                initialNote = initialNote,
            )
        }
    }

    /** Копия партии с новыми датами. Замеры и журнал остаются только в исходной. */
    suspend fun repeat(batchId: Long): Long = withContext(Dispatchers.IO) {
        mutex.withLock {
            val source = requireNotNull(database.batch(batchId)) { "Партия не найдена" }
            val sourceSteps = database.steps(batchId)
            val startedAt = clock()
            val dueDates = BatchRules.repeatDueDates(
                sourceStartedAt = source.startedAt,
                sourceDueDates = sourceSteps.map { it.dueAt },
                targetStartedAt = startedAt,
                zone = zone,
            )
            val steps = sourceSteps.mapIndexed { index, step ->
                BatchStep(
                    id = 0,
                    batchId = 0,
                    title = step.title,
                    dueAt = dueDates[index],
                    wikiId = step.wikiId,
                    description = step.description,
                    position = index,
                )
            }
            insertBatch(
                title = source.title,
                kind = source.kind,
                volume = source.volume,
                startedAt = startedAt,
                recipeId = source.recipeId,
                steps = steps,
                notes = source.notes,
            )
        }
    }

    suspend fun setStepDone(stepId: Long, batchId: Long, done: Boolean) =
        withContext(Dispatchers.IO) {
            mutex.withLock {
                val now = clock()
                database.setStepDone(
                    stepId = stepId,
                    batchId = batchId,
                    doneAt = if (done) now else null,
                    now = now,
                )
            }
        }

    suspend fun addStep(batchId: Long, title: String, dueAt: Long) =
        withContext(Dispatchers.IO) {
            val cleanTitle = title.trim()
            require(cleanTitle.isNotEmpty()) { "Название шага не может быть пустым" }
            require(dueAt > 0) { "Некорректный срок шага" }
            mutex.withLock {
                val now = clock()
                database.addStep(
                    BatchStep(
                        id = 0,
                        batchId = batchId,
                        title = cleanTitle,
                        dueAt = dueAt,
                    ),
                    now,
                )
            }
        }

    suspend fun addMeasurement(
        batchId: Long,
        gravity: Double,
        temp: Double?,
        note: String?,
    ) = withContext(Dispatchers.IO) {
        require(gravity in 0.800..1.300) { "Плотность должна быть от 0,800 до 1,300" }
        require(temp == null || temp in -10.0..60.0) { "Температура должна быть от −10 до 60 °C" }
        mutex.withLock {
            val now = clock()
            val existing = database.measurements(batchId)
            val first = existing.minByOrNull { it.at }
            database.addMeasurement(
                Measurement(
                    id = 0,
                    batchId = batchId,
                    at = now,
                    gravity = gravity,
                    temp = temp,
                    abvCalc = first?.let { BatchRules.abv(it.gravity, gravity) } ?: 0.0,
                    note = note?.trim()?.takeIf { it.isNotEmpty() },
                ),
            )
        }
    }

    suspend fun addJournal(
        batchId: Long,
        kind: JournalKind,
        text: String,
    ) = withContext(Dispatchers.IO) {
        val cleanText = text.trim()
        require(cleanText.isNotEmpty()) { "Текст записи не может быть пустым" }
        mutex.withLock {
            database.addJournal(
                JournalEntry(
                    id = 0,
                    batchId = batchId,
                    at = clock(),
                    kind = kind,
                    text = cleanText,
                ),
            )
        }
    }

    suspend fun setStatus(batchId: Long, status: BatchStatus) =
        withContext(Dispatchers.IO) {
            mutex.withLock {
                database.updateBatchStatus(batchId, status, clock())
            }
        }

    suspend fun updateNotes(batchId: Long, notes: String?) =
        withContext(Dispatchers.IO) {
            mutex.withLock {
                database.updateBatchNotes(
                    batchId,
                    notes?.trim()?.takeIf { it.isNotEmpty() },
                    clock(),
                )
            }
        }

    suspend fun delete(batchId: Long) = withContext(Dispatchers.IO) {
        mutex.withLock {
            database.deleteBatch(batchId)
        }
    }

    /**
     * «Сохранить в партию»: сам расчёт остаётся снимком введённых значений,
     * а в журнал партии попадает короткая запись с результатом.
     */
    suspend fun saveCalc(
        batchId: Long?,
        calculator: Calculator,
        inputs: Map<String, String>,
        result: CalcResult,
        note: String?,
    ): Long = withContext(Dispatchers.IO) {
        val cleanNote = note?.trim()?.takeIf { it.isNotEmpty() }
        mutex.withLock {
            if (batchId != null) {
                requireNotNull(database.batch(batchId)) { "Партия не найдена" }
            }
            database.saveCalc(
                batchId = batchId,
                calcId = calculator.id,
                inputsJson = SavedCalcCodec.encodeInputs(inputs),
                resultJson = SavedCalcCodec.encodeResult(result),
                note = cleanNote,
                journalText = batchId?.let { journalText(calculator, result, cleanNote) },
                at = clock(),
            )
        }
    }

    suspend fun calcFavorites(): Set<String> = withContext(Dispatchers.IO) {
        mutex.withLock { database.calcFavorites() }
    }

    suspend fun setCalcFavorite(calculator: Calculator, favorite: Boolean) =
        withContext(Dispatchers.IO) {
            mutex.withLock {
                database.setCalcFavorite(calculator.id, calculator.title, favorite, clock())
            }
        }

    suspend fun dueReminders(): List<DueReminder> = withContext(Dispatchers.IO) {
        mutex.withLock { database.dueReminders(clock()) }
    }

    private fun journalText(
        calculator: Calculator,
        result: CalcResult,
        note: String?,
    ): String {
        val first = result.outputs.firstOrNull()
        val summary = if (first == null) {
            "Расчёт «${calculator.title}»"
        } else {
            "Расчёт «${calculator.title}»: ${first.label.lowercase()} — ${display(first.value, first.decimals)} ${first.unit}"
                .trim()
        }
        return listOfNotNull(summary, note).joinToString("\n")
    }

    private fun display(value: Double, decimals: Int): String {
        val formatted = String.format(Locale.forLanguageTag("ru"), "%.${decimals}f", value)
        return if ('.' in formatted) formatted.trimEnd('0').trimEnd('.') else formatted
    }

    private fun insertBatch(
        title: String,
        kind: BatchKind,
        volume: Double,
        startedAt: Long,
        recipeId: String?,
        steps: List<BatchStep>,
        notes: String? = null,
        initialGravity: Double? = null,
        initialNote: String? = null,
    ): Long {
        require(title.isNotBlank()) { "Название партии не может быть пустым" }
        require(volume > 0) { "Объём должен быть больше нуля" }
        if (initialGravity != null) {
            require(initialGravity in 0.800..1.300) {
                "Плотность должна быть от 0,800 до 1,300"
            }
        }
        val now = clock()
        val stage = steps.filter { it.doneAt == null }.minByOrNull { it.dueAt }?.title.orEmpty()
        val initialMeasurement = initialGravity?.let { gravity ->
            Measurement(
                id = 0,
                batchId = 0,
                at = startedAt,
                gravity = gravity,
                temp = null,
                abvCalc = 0.0,
                note = initialNote?.trim()?.takeIf { it.isNotEmpty() },
            )
        }
        return database.insertBatch(
            Batch(
                id = 0,
                title = title.trim(),
                kind = kind,
                volume = volume,
                startedAt = startedAt,
                stage = stage,
                notes = notes?.trim()?.takeIf { it.isNotEmpty() },
                recipeId = recipeId,
                status = BatchStatus.Active,
                createdAt = now,
                updatedAt = now,
            ),
            steps,
            initialMeasurement,
        )
    }

    private fun loadDetails(batch: Batch): BatchDetails = BatchDetails(
        batch = batch,
        steps = database.steps(batch.id),
        measurements = database.measurements(batch.id),
        journal = database.journal(batch.id),
        savedCalcs = database.savedCalcs(batch.id),
    )
}
