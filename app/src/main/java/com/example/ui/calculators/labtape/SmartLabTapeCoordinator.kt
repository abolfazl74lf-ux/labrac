package com.example.ui.calculators.labtape

import android.content.Context
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.navigation.NavController
import com.example.data.calctape.CalcTapeEntity
import com.example.data.calctape.CalculationStep
import com.example.data.db.DatabaseProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Locale
import java.util.UUID
import kotlin.math.abs

/**
 * Provides the root [NavController] to shared Tape Mode UI components such as
 * [SmartLabTapeReturnBar] so standalone calculators can open Smart Lab Tape sheets seamlessly.
 */
val LocalLabNavController = staticCompositionLocalOf<NavController?> { null }

/**
 * Lightweight snapshot of an active, unsaved in-memory Smart Lab Tape session.
 */
data class ActiveTapeSessionSnapshot(
    val title: String,
    val steps: List<CalculationStep>,
    val updatedAtMs: Long = System.currentTimeMillis()
) {
    val stepCount: Int get() = steps.size
}

/**
 * Coordinates standalone "Send to Smart Lab Tape" operations across all calculators
 * without duplicating Room persistence or navigation boilerplate in every screen.
 */
object SmartLabTapeCoordinator {

    private val _activeUnsavedSession = MutableStateFlow<ActiveTapeSessionSnapshot?>(null)
    val activeUnsavedSession: StateFlow<ActiveTapeSessionSnapshot?> = _activeUnsavedSession.asStateFlow()

    fun updateActiveUnsavedSession(title: String, steps: List<CalculationStep>, savedTapeId: String?) {
        if (savedTapeId == null && steps.isNotEmpty()) {
            _activeUnsavedSession.value = ActiveTapeSessionSnapshot(
                title = title.ifBlank { "Current Active Session" },
                steps = steps
            )
        } else {
            _activeUnsavedSession.value = null
        }
    }

    fun clearActiveUnsavedSession() {
        _activeUnsavedSession.value = null
    }

    fun buildCalculationStep(
        indexOneBased: Int,
        result: TapeImportResult
    ): CalculationStep {
        val cleanTitle = TapeUnitConverter.cleanImportedStepTitle(result.label)
        val resolvedUnit = resolveTapeUnit(result.unit, result.label)
        val rawExpr = result.expression.trim()
        val finiteVal = result.value?.takeIf { it.isFinite() }
        val finalExpr = rawExpr.ifBlank {
            finiteVal?.let { formatTapeNumber(it) } ?: "0"
        }
        val formatted = finiteVal?.let { formatTapeNumber(it) } ?: ""

        return CalculationStep(
            id = UUID.randomUUID().toString(),
            variableName = "R$indexOneBased",
            title = cleanTitle,
            expression = finalExpr,
            result = finiteVal,
            resultFormatted = formatted,
            unit = resolvedUnit,
            isValid = true,
            errorMessage = null
        )
    }

    suspend fun createNewTapeWithResult(
        context: Context,
        result: TapeImportResult
    ): String = withContext(Dispatchers.IO) {
        val step = buildCalculationStep(indexOneBased = 1, result = result)
        val tapeId = UUID.randomUUID().toString()
        val title = "Lab Workflow - ${step.title}"
        val entity = CalcTapeEntity(
            id = tapeId,
            title = title,
            timestamp = System.currentTimeMillis(),
            steps = listOf(step)
        )
        DatabaseProvider.getDatabase(context.applicationContext).calcTapeDao().insertTape(entity)
        _activeUnsavedSession.value = null
        tapeId
    }

    suspend fun appendToSavedTapeWithResult(
        context: Context,
        tapeId: String,
        result: TapeImportResult
    ): String = withContext(Dispatchers.IO) {
        val dao = DatabaseProvider.getDatabase(context.applicationContext).calcTapeDao()
        val existing = dao.getTapeById(tapeId)
        if (existing == null) {
            return@withContext createNewTapeWithResult(context, result)
        }
        val nextIndex = existing.steps.size + 1
        val newStep = buildCalculationStep(indexOneBased = nextIndex, result = result)
        val updated = existing.copy(
            timestamp = System.currentTimeMillis(),
            steps = existing.steps + newStep
        )
        dao.insertTape(updated)
        tapeId
    }

    suspend fun appendToActiveSessionAndSave(
        context: Context,
        result: TapeImportResult
    ): String = withContext(Dispatchers.IO) {
        val active = _activeUnsavedSession.value
            ?: return@withContext createNewTapeWithResult(context, result)
        val nextIndex = active.steps.size + 1
        val newStep = buildCalculationStep(indexOneBased = nextIndex, result = result)
        val tapeId = UUID.randomUUID().toString()
        val entity = CalcTapeEntity(
            id = tapeId,
            title = active.title.ifBlank { "Lab Workflow - ${newStep.title}" },
            timestamp = System.currentTimeMillis(),
            steps = active.steps + newStep
        )
        DatabaseProvider.getDatabase(context.applicationContext).calcTapeDao().insertTape(entity)
        _activeUnsavedSession.value = null
        tapeId
    }

    internal fun formatTapeNumber(value: Double): String {
        if (!value.isFinite()) return if (value.isNaN()) "—" else if (value > 0) "∞" else "-∞"
        if (value == 0.0) return "0"
        val absVal = abs(value)
        return if (absVal >= 1e5 || absVal < 1e-3) {
            String.format(Locale.US, "%.4e", value)
                .replace("e+0", "e")
                .replace("e+", "e")
        } else {
            BigDecimal.valueOf(value)
                .setScale(4, RoundingMode.HALF_UP)
                .stripTrailingZeros()
                .toPlainString()
        }
    }
}
