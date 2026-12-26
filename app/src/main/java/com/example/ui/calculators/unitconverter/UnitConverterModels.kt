package com.example.ui.calculators.unitconverter

data class ConversionUnit(
    val name: String,
    val symbol: String,
    val factorToBase: Double // Multiply by factor to reach the base unit
)

data class UnitCategory(
    val categoryName: String,
    val baseUnitSymbol: String,
    val units: List<ConversionUnit>
)

enum class UnitConverterMode(val label: String) {
    STANDARD("Standard"),
    MULTI_UNIT("Multi-Unit")
}

data class MultiUnitSet(
    val id: String,
    val categoryName: String,
    val name: String,
    val unitSymbols: List<String>,
    val isDefault: Boolean = false
)
