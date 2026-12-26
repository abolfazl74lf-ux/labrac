package com.example.ui.calculators.unitconverter

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.json.JSONArray
import org.json.JSONObject
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale
import java.util.UUID
import kotlin.math.abs

object UnitConversionEngine {
    val NUMERIC_INPUT_REGEX = Regex("^-?\\d*\\.?\\d*$")

    fun convert(value: Double, from: ConversionUnit, to: ConversionUnit): Double {
        val baseValue = value * from.factorToBase
        return if (to.factorToBase != 0.0) baseValue / to.factorToBase else 0.0
    }

    /**
     * Number Formatting:
     * If the resulting number is very large (>= 10^4) or very small (< 10^-4) and not zero,
     * format it using Scientific Notation (e.g., "1.25E-6").
     * Otherwise, show standard decimal format up to 6 decimal places with trailing zeros stripped.
     */
    fun formatResult(value: Double): String {
        if (value == 0.0) return "0"

        val absVal = abs(value)
        val symbols = DecimalFormatSymbols(Locale.US)

        return if (absVal >= 10000.0 || absVal < 0.0001) {
            val sciFormat = DecimalFormat("0.####E0", symbols)
            sciFormat.format(value)
        } else {
            val decFormat = DecimalFormat("#,##0.######", symbols)
            decFormat.format(value)
        }
    }

    fun isPartialNumericInput(input: String): Boolean {
        val trimmed = input.trim()
        return trimmed.isEmpty() || trimmed == "-" || trimmed == "." || trimmed == "-."
    }

    fun computeMultiUnitValues(
        category: UnitCategory,
        unitSymbols: List<String>,
        activeUnitSymbol: String,
        activeRawInput: String
    ): Map<String, String> {
        val unitsBySymbol = category.units.associateBy { it.symbol }
        val activeUnit = unitsBySymbol[activeUnitSymbol]

        if (activeUnit == null || isPartialNumericInput(activeRawInput)) {
            return unitSymbols.associateWith { symbol ->
                if (symbol == activeUnitSymbol) activeRawInput else ""
            }
        }

        val parsed = activeRawInput.trim().toDoubleOrNull()
        if (parsed == null || parsed.isNaN() || parsed.isInfinite()) {
            return unitSymbols.associateWith { symbol ->
                if (symbol == activeUnitSymbol) activeRawInput else "Invalid input"
            }
        }

        val baseValue = parsed * activeUnit.factorToBase
        return unitSymbols.associateWith { symbol ->
            if (symbol == activeUnitSymbol) {
                activeRawInput
            } else {
                val target = unitsBySymbol[symbol]
                if (target == null || target.factorToBase == 0.0) {
                    "—"
                } else {
                    formatResult(baseValue / target.factorToBase)
                }
            }
        }
    }
}

class UnitConverterViewModel(application: Application) : AndroidViewModel(application) {

    private val prefs = application.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    val categories: List<UnitCategory> = UnitConverterDatabase.categories

    private val _selectedCategory = MutableStateFlow(categories.first())
    val selectedCategory: StateFlow<UnitCategory> = _selectedCategory.asStateFlow()

    private val _converterMode = MutableStateFlow(UnitConverterMode.STANDARD)
    val converterMode: StateFlow<UnitConverterMode> = _converterMode.asStateFlow()

    // --- Standard 1-to-1 Mode State ---
    private val _fromUnit = MutableStateFlow(categories.first().units[0])
    val fromUnit: StateFlow<ConversionUnit> = _fromUnit.asStateFlow()

    private val _toUnit = MutableStateFlow(categories.first().units[1])
    val toUnit: StateFlow<ConversionUnit> = _toUnit.asStateFlow()

    private val _inputValue = MutableStateFlow("1")
    val inputValue: StateFlow<String> = _inputValue.asStateFlow()

    private val _convertedResult = MutableStateFlow("")
    val convertedResult: StateFlow<String> = _convertedResult.asStateFlow()

    private val _baseUnitFormula = MutableStateFlow("")
    val baseUnitFormula: StateFlow<String> = _baseUnitFormula.asStateFlow()

    // --- Multi-Unit Simultaneous Mode State ---
    private val _multiUnitSetsByCategory = MutableStateFlow<Map<String, List<MultiUnitSet>>>(loadAllMultiUnitSets())
    val multiUnitSetsByCategory: StateFlow<Map<String, List<MultiUnitSet>>> = _multiUnitSetsByCategory.asStateFlow()

    private val _selectedSetId = MutableStateFlow<String?>(null)
    val selectedSetId: StateFlow<String?> = _selectedSetId.asStateFlow()

    private val _activeUnitSymbol = MutableStateFlow("")
    val activeUnitSymbol: StateFlow<String> = _activeUnitSymbol.asStateFlow()

    private val _activeRawInput = MutableStateFlow("1")
    val activeRawInput: StateFlow<String> = _activeRawInput.asStateFlow()

    private val _multiUnitDisplayValues = MutableStateFlow<Map<String, String>>(emptyMap())
    val multiUnitDisplayValues: StateFlow<Map<String, String>> = _multiUnitDisplayValues.asStateFlow()

    private val _multiUnitBaseReference = MutableStateFlow("")
    val multiUnitBaseReference: StateFlow<String> = _multiUnitBaseReference.asStateFlow()

    init {
        performConversion()
        syncActiveSetForCategory(_selectedCategory.value, keepActiveInput = false)
    }

    fun setMode(mode: UnitConverterMode) {
        _converterMode.value = mode
        if (mode == UnitConverterMode.MULTI_UNIT) {
            syncActiveSetForCategory(_selectedCategory.value, keepActiveInput = true)
        }
    }

    fun selectCategory(category: UnitCategory) {
        if (_selectedCategory.value == category) return
        _selectedCategory.value = category
        val units = category.units
        _fromUnit.value = units.getOrElse(0) { units.first() }
        _toUnit.value = units.getOrElse(1) { units.first() }
        performConversion()
        syncActiveSetForCategory(category, keepActiveInput = false)
    }

    fun setFromUnit(unit: ConversionUnit) {
        _fromUnit.value = unit
        performConversion()
    }

    fun setToUnit(unit: ConversionUnit) {
        _toUnit.value = unit
        performConversion()
    }

    fun setInputValue(value: String) {
        if (value.isEmpty() || value.matches(UnitConversionEngine.NUMERIC_INPUT_REGEX)) {
            _inputValue.value = value
            performConversion()
        }
    }

    fun swapUnits() {
        val temp = _fromUnit.value
        _fromUnit.value = _toUnit.value
        _toUnit.value = temp
        performConversion()
    }

    // --- Multi-Unit Actions ---

    fun getSetsForCategory(categoryName: String): List<MultiUnitSet> {
        return _multiUnitSetsByCategory.value[categoryName].orEmpty()
    }

    fun getActiveSet(): MultiUnitSet? {
        val sets = getSetsForCategory(_selectedCategory.value.categoryName)
        return sets.firstOrNull { it.id == _selectedSetId.value } ?: sets.firstOrNull()
    }

    fun selectMultiUnitSet(setId: String) {
        val category = _selectedCategory.value
        val target = getSetsForCategory(category.categoryName).firstOrNull { it.id == setId } ?: return
        _selectedSetId.value = target.id
        if (_activeUnitSymbol.value !in target.unitSymbols) {
            _activeUnitSymbol.value = target.unitSymbols.firstOrNull().orEmpty()
        }
        recalculateMultiUnit()
    }

    fun onMultiUnitInputChanged(unitSymbol: String, newValue: String) {
        if (newValue.isEmpty() || newValue.matches(UnitConversionEngine.NUMERIC_INPUT_REGEX)) {
            _activeUnitSymbol.value = unitSymbol
            _activeRawInput.value = newValue
            recalculateMultiUnit()
        }
    }

    fun createMultiUnitSet(name: String, unitSymbols: List<String>) {
        val category = _selectedCategory.value
        val validSymbols = sanitizeSymbols(category, unitSymbols)
        if (name.isBlank() || validSymbols.size < 2) return

        val newSet = MultiUnitSet(
            id = "custom_${UUID.randomUUID()}",
            categoryName = category.categoryName,
            name = name.trim(),
            unitSymbols = validSymbols,
            isDefault = false
        )

        _multiUnitSetsByCategory.update { current ->
            val updatedList = current[category.categoryName].orEmpty() + newSet
            current + (category.categoryName to updatedList)
        }
        persistMultiUnitSets(_multiUnitSetsByCategory.value)

        _selectedSetId.value = newSet.id
        _activeUnitSymbol.value = newSet.unitSymbols.first()
        if (_activeRawInput.value.isBlank()) {
            _activeRawInput.value = "1"
        }
        recalculateMultiUnit()
    }

    fun updateMultiUnitSet(setId: String, name: String, unitSymbols: List<String>) {
        val category = _selectedCategory.value
        val validSymbols = sanitizeSymbols(category, unitSymbols)
        if (name.isBlank() || validSymbols.size < 2) return

        _multiUnitSetsByCategory.update { current ->
            val updatedList = current[category.categoryName].orEmpty().map { existing ->
                if (existing.id == setId) {
                    existing.copy(
                        name = name.trim(),
                        unitSymbols = validSymbols,
                        isDefault = false
                    )
                } else {
                    existing
                }
            }
            current + (category.categoryName to updatedList)
        }
        persistMultiUnitSets(_multiUnitSetsByCategory.value)

        if (_selectedSetId.value == setId) {
            if (_activeUnitSymbol.value !in validSymbols) {
                _activeUnitSymbol.value = validSymbols.first()
            }
            recalculateMultiUnit()
        }
    }

    fun deleteMultiUnitSet(setId: String) {
        val category = _selectedCategory.value
        _multiUnitSetsByCategory.update { current ->
            val updatedList = current[category.categoryName].orEmpty().filterNot { it.id == setId }
            current + (category.categoryName to updatedList)
        }
        persistMultiUnitSets(_multiUnitSetsByCategory.value)
        syncActiveSetForCategory(category, keepActiveInput = true)
    }

    fun buildShareText(): String {
        val category = _selectedCategory.value
        return if (_converterMode.value == UnitConverterMode.MULTI_UNIT) {
            val activeSet = getActiveSet()
            if (activeSet == null || activeSet.unitSymbols.isEmpty()) {
                "Unit Converter (${category.categoryName})"
            } else {
                val values = _multiUnitDisplayValues.value
                val lines = activeSet.unitSymbols.mapNotNull { symbol ->
                    val unit = category.units.firstOrNull { it.symbol == symbol } ?: return@mapNotNull null
                    val display = values[symbol].orEmpty().ifEmpty { "0" }
                    val marker = if (symbol == _activeUnitSymbol.value) " (source)" else ""
                    "$display ${unit.symbol} — ${unit.name}$marker"
                }
                buildString {
                    appendLine("Unit Converter (${category.categoryName} • ${activeSet.name})")
                    appendLine()
                    lines.forEach { appendLine(it) }
                    if (_multiUnitBaseReference.value.isNotEmpty()) {
                        appendLine()
                        append(_multiUnitBaseReference.value)
                    }
                }.trimEnd()
            }
        } else {
            "Unit Converter (${category.categoryName})\n\n${_inputValue.value} ${_fromUnit.value.symbol} = ${_convertedResult.value} ${_toUnit.value.symbol}\n\nFormula used: ${_baseUnitFormula.value}"
        }
    }

    private fun syncActiveSetForCategory(category: UnitCategory, keepActiveInput: Boolean) {
        val sets = getSetsForCategory(category.categoryName)
        val activeSet = if (keepActiveInput) {
            sets.firstOrNull { it.id == _selectedSetId.value } ?: sets.firstOrNull()
        } else {
            sets.firstOrNull()
        }

        _selectedSetId.value = activeSet?.id
        if (activeSet == null || activeSet.unitSymbols.isEmpty()) {
            _activeUnitSymbol.value = ""
            _multiUnitDisplayValues.value = emptyMap()
            _multiUnitBaseReference.value = ""
            return
        }

        if (!keepActiveInput || _activeUnitSymbol.value !in activeSet.unitSymbols) {
            _activeUnitSymbol.value = activeSet.unitSymbols.first()
            if (!keepActiveInput) {
                _activeRawInput.value = "1"
            }
        }
        recalculateMultiUnit()
    }

    private fun recalculateMultiUnit() {
        val category = _selectedCategory.value
        val activeSet = getActiveSet()
        if (activeSet == null || activeSet.unitSymbols.isEmpty()) {
            _multiUnitDisplayValues.value = emptyMap()
            _multiUnitBaseReference.value = ""
            return
        }

        val activeSymbol = _activeUnitSymbol.value.takeIf { it in activeSet.unitSymbols }
            ?: activeSet.unitSymbols.first().also { _activeUnitSymbol.value = it }

        val computed = UnitConversionEngine.computeMultiUnitValues(
            category = category,
            unitSymbols = activeSet.unitSymbols,
            activeUnitSymbol = activeSymbol,
            activeRawInput = _activeRawInput.value
        )
        _multiUnitDisplayValues.value = computed

        val activeUnit = category.units.firstOrNull { it.symbol == activeSymbol }
        val parsed = _activeRawInput.value.trim().toDoubleOrNull()
        if (activeUnit != null && !UnitConversionEngine.isPartialNumericInput(_activeRawInput.value) &&
            parsed != null && !parsed.isNaN() && !parsed.isInfinite()
        ) {
            val baseVal = parsed * activeUnit.factorToBase
            _multiUnitBaseReference.value = "Base: ${UnitConversionEngine.formatResult(baseVal)} ${category.baseUnitSymbol}"
        } else {
            _multiUnitBaseReference.value = ""
        }
    }

    private fun performConversion() {
        val inputStr = _inputValue.value.trim()
        if (UnitConversionEngine.isPartialNumericInput(inputStr)) {
            _convertedResult.value = ""
            _baseUnitFormula.value = ""
            return
        }

        val inputDouble = inputStr.toDoubleOrNull()
        if (inputDouble == null || inputDouble.isNaN() || inputDouble.isInfinite()) {
            _convertedResult.value = "Invalid input"
            _baseUnitFormula.value = ""
            return
        }

        try {
            val from = _fromUnit.value
            val to = _toUnit.value
            val baseValue = inputDouble * from.factorToBase
            val targetValue = UnitConversionEngine.convert(inputDouble, from, to)

            _convertedResult.value = UnitConversionEngine.formatResult(targetValue)

            val category = _selectedCategory.value
            val formattedBase = UnitConversionEngine.formatResult(baseValue)
            _baseUnitFormula.value = "Base: $formattedBase ${category.baseUnitSymbol}"
        } catch (e: Exception) {
            _convertedResult.value = "Error"
            _baseUnitFormula.value = ""
        }
    }

    private fun sanitizeSymbols(category: UnitCategory, symbols: List<String>): List<String> {
        val validSet = category.units.map { it.symbol }.toSet()
        return symbols.distinct().filter { it in validSet }
    }

    private fun loadAllMultiUnitSets(): Map<String, List<MultiUnitSet>> {
        val rawJson = prefs.getString(KEY_MULTI_UNIT_SETS, null)
        val parsedByCategory = mutableMapOf<String, List<MultiUnitSet>>()

        if (rawJson != null) {
            try {
                val root = JSONObject(rawJson)
                for (category in categories) {
                    if (root.has(category.categoryName)) {
                        val array = root.getJSONArray(category.categoryName)
                        val sets = mutableListOf<MultiUnitSet>()
                        for (i in 0 until array.length()) {
                            val obj = array.getJSONObject(i)
                            val symbolsArray = obj.getJSONArray("unitSymbols")
                            val symbols = mutableListOf<String>()
                            for (j in 0 until symbolsArray.length()) {
                                symbols.add(symbolsArray.getString(j))
                            }
                            val validSymbols = sanitizeSymbols(category, symbols)
                            if (validSymbols.size >= 2) {
                                sets.add(
                                    MultiUnitSet(
                                        id = obj.getString("id"),
                                        categoryName = category.categoryName,
                                        name = obj.getString("name"),
                                        unitSymbols = validSymbols,
                                        isDefault = obj.optBoolean("isDefault", false)
                                    )
                                )
                            }
                        }
                        parsedByCategory[category.categoryName] = sets
                    }
                }
            } catch (_: Exception) {
                // Fall back to default starter sets if persisted JSON is malformed
            }
        }

        return categories.associate { category ->
            val saved = parsedByCategory[category.categoryName]
            category.categoryName to (saved ?: UnitConverterDatabase.defaultMultiUnitSets(category.categoryName))
        }
    }

    private fun persistMultiUnitSets(allSets: Map<String, List<MultiUnitSet>>) {
        try {
            val root = JSONObject()
            for ((categoryName, sets) in allSets) {
                val array = JSONArray()
                for (set in sets) {
                    val symbolsArray = JSONArray()
                    set.unitSymbols.forEach { symbolsArray.put(it) }
                    val obj = JSONObject().apply {
                        put("id", set.id)
                        put("name", set.name)
                        put("unitSymbols", symbolsArray)
                        put("isDefault", set.isDefault)
                    }
                    array.put(obj)
                }
                root.put(categoryName, array)
            }
            prefs.edit().putString(KEY_MULTI_UNIT_SETS, root.toString()).apply()
        } catch (_: Exception) {
            // Keep running smoothly with in-memory state if storage fails
        }
    }

    companion object {
        private const val PREFS_NAME = "unit_converter_multi_sets_pref"
        private const val KEY_MULTI_UNIT_SETS = "multi_unit_sets_json"
    }
}
