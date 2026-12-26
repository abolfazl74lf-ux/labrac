package com.example.ui.materials

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.db.DatabaseProvider
import com.example.data.materials.ChemicalMaterial
import com.example.data.materials.MaterialsRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface PubChemFetchState {
    object Idle : PubChemFetchState
    object Loading : PubChemFetchState
    data class Success(
        val title: String,
        val molarMass: Double,
        val smiles: String
    ) : PubChemFetchState
    data class Error(val message: String) : PubChemFetchState
}

enum class MaterialSortOption(
    val label: String,
    val defaultAscending: Boolean
) {
    RECENT("Recent", defaultAscending = false),
    NAME("Name", defaultAscending = true),
    CAS("CAS Number", defaultAscending = true),
    MOLAR_MASS("Molar Mass", defaultAscending = true),
    STOCK("Stock", defaultAscending = false)
}

internal data class ParsedCasNumber(
    val part1: Int,
    val part2: Int,
    val part3: Int
) : Comparable<ParsedCasNumber> {
    override fun compareTo(other: ParsedCasNumber): Int {
        if (part1 != other.part1) return part1.compareTo(other.part1)
        if (part2 != other.part2) return part2.compareTo(other.part2)
        return part3.compareTo(other.part3)
    }
}

private val CAS_REGEX = Regex("""^\s*(\d+)-(\d+)-(\d+)\s*$""")
private val NUMERIC_VALUE_REGEX = Regex("""(\d+(?:\.\d+)?)""")

internal fun parseCasNumberParts(raw: String): ParsedCasNumber? {
    val match = CAS_REGEX.matchEntire(raw) ?: return null
    val p1 = match.groupValues[1].toIntOrNull() ?: return null
    val p2 = match.groupValues[2].toIntOrNull() ?: return null
    val p3 = match.groupValues[3].toIntOrNull() ?: return null
    return ParsedCasNumber(p1, p2, p3)
}

internal fun parsePositiveDouble(raw: String): Double? {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return null
    val direct = trimmed.toDoubleOrNull()
    val extracted = direct ?: NUMERIC_VALUE_REGEX.find(trimmed)?.groupValues?.getOrNull(1)?.toDoubleOrNull()
    return extracted?.takeIf { it.isFinite() && it > 0.0 }
}

internal fun normalizedStockAmount(material: ChemicalMaterial): Double? {
    val base = parsePositiveDouble(material.quantity) ?: return null
    return when (material.unit.trim().lowercase()) {
        "kg" -> base * 1000.0
        "mg" -> base * 0.001
        "µg", "ug" -> base * 0.000001
        "l" -> base * 1000.0
        "µl", "ul" -> base * 0.001
        else -> base
    }
}

internal fun sortChemicalMaterials(
    list: List<ChemicalMaterial>,
    sortOption: MaterialSortOption,
    isAscending: Boolean
): List<ChemicalMaterial> {
    if (list.isEmpty()) return emptyList()
    return when (sortOption) {
        MaterialSortOption.RECENT -> {
            list.sortedWith { a, b ->
                val cmp = a.createdAt.compareTo(b.createdAt).let {
                    if (it != 0) it else a.id.compareTo(b.id)
                }
                if (isAscending) cmp else -cmp
            }
        }
        MaterialSortOption.NAME -> {
            list.sortedWith { a, b ->
                val aName = a.name.trim().lowercase()
                val bName = b.name.trim().lowercase()
                when {
                    aName.isEmpty() && bName.isEmpty() -> a.id.compareTo(b.id)
                    aName.isEmpty() -> 1
                    bName.isEmpty() -> -1
                    else -> {
                        val cmp = aName.compareTo(bName).let {
                            if (it != 0) it else a.id.compareTo(b.id)
                        }
                        if (isAscending) cmp else -cmp
                    }
                }
            }
        }
        MaterialSortOption.CAS -> {
            list.sortedWith { a, b ->
                val casA = parseCasNumberParts(a.casNumber)
                val casB = parseCasNumberParts(b.casNumber)
                when {
                    casA == null && casB == null -> a.name.trim().lowercase().compareTo(b.name.trim().lowercase())
                    casA == null -> 1
                    casB == null -> -1
                    else -> {
                        val cmp = casA.compareTo(casB).let {
                            if (it != 0) it else a.name.trim().lowercase().compareTo(b.name.trim().lowercase())
                        }
                        if (isAscending) cmp else -cmp
                    }
                }
            }
        }
        MaterialSortOption.MOLAR_MASS -> {
            list.sortedWith { a, b ->
                val massA = a.molarMass.takeIf { it.isFinite() && it > 0.0 }
                val massB = b.molarMass.takeIf { it.isFinite() && it > 0.0 }
                when {
                    massA == null && massB == null -> a.name.trim().lowercase().compareTo(b.name.trim().lowercase())
                    massA == null -> 1
                    massB == null -> -1
                    else -> {
                        val cmp = massA.compareTo(massB).let {
                            if (it != 0) it else a.name.trim().lowercase().compareTo(b.name.trim().lowercase())
                        }
                        if (isAscending) cmp else -cmp
                    }
                }
            }
        }
        MaterialSortOption.STOCK -> {
            list.sortedWith { a, b ->
                val stockA = normalizedStockAmount(a)
                val stockB = normalizedStockAmount(b)
                when {
                    stockA == null && stockB == null -> a.name.trim().lowercase().compareTo(b.name.trim().lowercase())
                    stockA == null -> 1
                    stockB == null -> -1
                    else -> {
                        val cmp = stockA.compareTo(stockB).let {
                            if (it != 0) it else a.name.trim().lowercase().compareTo(b.name.trim().lowercase())
                        }
                        if (isAscending) cmp else -cmp
                    }
                }
            }
        }
    }
}

class MyMaterialsViewModel(
    application: Application,
    private val repository: MaterialsRepository
) : AndroidViewModel(application) {

    constructor(application: Application) : this(
        application,
        MaterialsRepository(
            DatabaseProvider.getDatabase(application).chemicalMaterialDao()
        )
    )

    companion object {
        const val FALLBACK_ERROR_MESSAGE = "Lookup failed, please fill details manually"

        fun provideFactory(application: Application): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return MyMaterialsViewModel(application) as T
                }
            }
    }

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _sortOption = MutableStateFlow(MaterialSortOption.RECENT)
    val sortOption: StateFlow<MaterialSortOption> = _sortOption.asStateFlow()

    private val _isAscending = MutableStateFlow(MaterialSortOption.RECENT.defaultAscending)
    val isAscending: StateFlow<Boolean> = _isAscending.asStateFlow()

    private val _fetchState = MutableStateFlow<PubChemFetchState>(PubChemFetchState.Idle)
    val fetchState: StateFlow<PubChemFetchState> = _fetchState.asStateFlow()

    private val _userMessage = MutableSharedFlow<String>(extraBufferCapacity = 1)
    val userMessage: SharedFlow<String> = _userMessage.asSharedFlow()

    val totalMaterialCount: StateFlow<Int> = repository.materials
        .map { it.size }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = 0
        )

    val materials: StateFlow<List<ChemicalMaterial>> = combine(
        repository.materials,
        _searchQuery,
        _sortOption,
        _isAscending
    ) { list, query, sort, ascending ->
        val filtered = if (query.isBlank()) {
            list
        } else {
            val q = query.trim().lowercase()
            list.filter {
                it.name.lowercase().contains(q) ||
                    it.casNumber.lowercase().contains(q) ||
                    it.manufacturer.lowercase().contains(q) ||
                    it.structureSmiles.lowercase().contains(q) ||
                    it.formattedStock().lowercase().contains(q)
            }
        }
        sortChemicalMaterials(filtered, sort, ascending)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    fun onSearchQueryChanged(query: String) {
        _searchQuery.value = query
    }

    fun onSortOptionSelected(option: MaterialSortOption) {
        _sortOption.value = option
        _isAscending.value = option.defaultAscending
    }

    fun toggleSortDirection() {
        _isAscending.value = !_isAscending.value
    }

    fun resetFetchState() {
        _fetchState.value = PubChemFetchState.Idle
    }

    fun fetchByCasNumber(casNumber: String) {
        val trimmed = casNumber.trim()
        if (trimmed.isBlank()) {
            _fetchState.value = PubChemFetchState.Error("Please enter a CAS number first")
            viewModelScope.launch {
                _userMessage.emit("Please enter a CAS number first")
            }
            return
        }

        viewModelScope.launch {
            _fetchState.value = PubChemFetchState.Loading
            try {
                repository.fetchFromPubChem(trimmed)
                    .onSuccess { prop ->
                        val title = (prop.title?.takeIf { it.isNotBlank() } ?: prop.iupacName).orEmpty().trim()
                        val molarMass = prop.parseMolarMass()
                        val smiles = prop.bestSmiles()

                        if (title.isBlank() && molarMass <= 0.0 && smiles.isBlank()) {
                            _fetchState.value = PubChemFetchState.Error(FALLBACK_ERROR_MESSAGE)
                            _userMessage.emit(FALLBACK_ERROR_MESSAGE)
                        } else {
                            _fetchState.value = PubChemFetchState.Success(
                                title = title,
                                molarMass = molarMass,
                                smiles = smiles
                            )
                            val label = title.ifBlank { trimmed }
                            _userMessage.emit("Auto-filled details for $label")
                        }
                    }
                    .onFailure {
                        _fetchState.value = PubChemFetchState.Error(FALLBACK_ERROR_MESSAGE)
                        _userMessage.emit(FALLBACK_ERROR_MESSAGE)
                    }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _fetchState.value = PubChemFetchState.Error(FALLBACK_ERROR_MESSAGE)
                _userMessage.emit(FALLBACK_ERROR_MESSAGE)
            }
        }
    }

    fun saveMaterial(material: ChemicalMaterial) {
        viewModelScope.launch {
            repository.saveMaterial(material)
            _userMessage.emit("Saved: ${material.name}")
        }
    }

    fun deleteMaterial(material: ChemicalMaterial) {
        viewModelScope.launch {
            repository.deleteMaterial(material)
            _userMessage.emit("Deleted: ${material.name}")
        }
    }
}
