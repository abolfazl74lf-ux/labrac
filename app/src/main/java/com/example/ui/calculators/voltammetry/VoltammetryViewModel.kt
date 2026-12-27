package com.example.ui.calculators.voltammetry

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class VoltammetryUiState(
    val profiles: List<VoltammetryScanProfile> = emptyList(),
    val activeProfileId: String? = null,
    val activeTab: VoltammetryTab = VoltammetryTab.CV_DIGITIZER,
    val toolMode: CvToolMode = CvToolMode.CALIBRATE,
    val activePeakKind: CvPeakKind = CvPeakKind.ANODIC_PEAK,
    val selectedCorner: CvCalibrationCorner? = null,
    val selectedNodeId: String? = null,
    val selectedPeakId: String? = null,
    val isZoomPanLocked: Boolean = false,
    val activeBitmap: Bitmap? = null,
    val statusMessage: String? = null
) {
    val activeProfile: VoltammetryScanProfile?
        get() = activeProfileId?.let { id -> profiles.firstOrNull { it.id == id } }
}

class VoltammetryViewModel(application: Application) : AndroidViewModel(application) {
    private val storage = VoltammetryStorage(application)
    private val _uiState = MutableStateFlow(VoltammetryUiState())
    val uiState: StateFlow<VoltammetryUiState> = _uiState.asStateFlow()

    private val traceUndoStacks = mutableMapOf<String, ArrayDeque<List<CvTraceNode>>>()
    private val maxUndoDepth = 25

    private fun pushTraceUndoSnapshot(profileId: String, nodes: List<CvTraceNode>) {
        val stack = traceUndoStacks.getOrPut(profileId) { ArrayDeque() }
        stack.addLast(nodes)
        while (stack.size > maxUndoDepth) stack.removeFirst()
    }

    init {
        val loaded = storage.loadProfiles()
        _uiState.value = VoltammetryUiState(profiles = loaded)
    }

    fun openProfile(profileId: String) {
        val profile = _uiState.value.profiles.firstOrNull { it.id == profileId } ?: return
        _uiState.update {
            it.copy(
                activeProfileId = profile.id,
                activeTab = VoltammetryTab.CV_DIGITIZER,
                toolMode = if (profile.isSampleChart && profile.traceNodes.isEmpty()) {
                    CvToolMode.PEAKS
                } else {
                    CvToolMode.CALIBRATE
                },
                selectedCorner = null,
                selectedNodeId = null,
                selectedPeakId = null,
                isZoomPanLocked = false,
                activeBitmap = null
            )
        }
        loadBitmapForProfile(profile)
    }

    fun closeEditor() {
        flushSave()
        _uiState.update {
            it.copy(
                activeProfileId = null,
                selectedCorner = null,
                selectedNodeId = null,
                selectedPeakId = null,
                activeBitmap = null
            )
        }
    }

    fun selectTab(tab: VoltammetryTab) {
        _uiState.update { it.copy(activeTab = tab) }
    }

    fun setToolMode(mode: CvToolMode) {
        _uiState.update {
            it.copy(
                toolMode = mode,
                selectedCorner = null,
                selectedNodeId = null,
                selectedPeakId = null
            )
        }
    }

    fun setActivePeakKind(kind: CvPeakKind) {
        _uiState.update { it.copy(activePeakKind = kind) }
    }

    fun toggleZoomPanLock() {
        _uiState.update { it.copy(isZoomPanLocked = !it.isZoomPanLocked) }
    }

    fun selectCorner(corner: CvCalibrationCorner?) {
        _uiState.update { it.copy(selectedCorner = corner) }
    }

    fun selectNode(nodeId: String?) {
        _uiState.update { it.copy(selectedNodeId = nodeId) }
    }

    fun selectPeak(peakId: String?) {
        _uiState.update { it.copy(selectedPeakId = peakId) }
    }

    fun clearStatusMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    fun createProfile(
        title: String,
        scanType: CvScanType,
        scanRateMvS: Double,
        refElectrode: CvRefElectrode,
        notes: String
    ) {
        val cleanTitle = title.trim().ifEmpty { "Untitled ${scanType.shortLabel} Scan" }
        val newProfile = VoltammetryScanProfile(
            title = cleanTitle,
            scanType = scanType.name,
            scanRateMvS = scanRateMvS.coerceAtLeast(0.01),
            refElectrode = refElectrode.name,
            notes = notes.trim(),
            isSampleChart = false,
            updatedAtMillis = System.currentTimeMillis()
        )
        _uiState.update { state ->
            val updated = listOf(newProfile) + state.profiles
            storage.saveProfiles(updated)
            state.copy(
                profiles = updated,
                activeProfileId = newProfile.id,
                activeTab = VoltammetryTab.CV_DIGITIZER,
                toolMode = CvToolMode.CALIBRATE,
                activeBitmap = null
            )
        }
    }

    fun updateProfileMetadata(
        id: String,
        title: String,
        scanType: CvScanType,
        scanRateMvS: Double,
        refElectrode: CvRefElectrode,
        notes: String
    ) {
        val cleanTitle = title.trim().ifEmpty { "Untitled ${scanType.shortLabel} Scan" }
        mutateProfileById(id) { p ->
            p.copy(
                title = cleanTitle,
                scanType = scanType.name,
                scanRateMvS = scanRateMvS.coerceAtLeast(0.01),
                refElectrode = refElectrode.name,
                notes = notes.trim(),
                updatedAtMillis = System.currentTimeMillis()
            )
        }
    }

    fun deleteProfile(id: String) {
        val target = _uiState.value.profiles.firstOrNull { it.id == id }
        target?.imagePath?.let { storage.deleteImageFile(it) }
        _uiState.update { state ->
            val updated = state.profiles.filterNot { it.id == id }
            storage.saveProfiles(updated)
            state.copy(
                profiles = updated,
                activeProfileId = if (state.activeProfileId == id) null else state.activeProfileId,
                activeBitmap = if (state.activeProfileId == id) null else state.activeBitmap
            )
        }
    }

    fun updateScanMetadata(
        scanRateMvS: Double? = null,
        electronCountN: Int? = null,
        currentUnit: CvCurrentUnit? = null,
        potentialUnit: CvPotentialUnit? = null,
        refElectrode: CvRefElectrode? = null,
        activeMassMg: Double? = null,
        clearActiveMass: Boolean = false,
        electrodeAreaCm2: Double? = null,
        clearElectrodeArea: Boolean = false
    ) {
        mutateActiveProfile { p ->
            p.copy(
                scanRateMvS = scanRateMvS?.takeIf { it > 0.0 } ?: p.scanRateMvS,
                electronCountN = electronCountN?.coerceIn(1, 8) ?: p.electronCountN,
                currentUnit = currentUnit?.name ?: p.currentUnit,
                potentialUnit = potentialUnit?.name ?: p.potentialUnit,
                refElectrode = refElectrode?.name ?: p.refElectrode,
                activeMassMg = when {
                    clearActiveMass -> null
                    activeMassMg != null -> activeMassMg.takeIf { it > 0.0 }
                    else -> p.activeMassMg
                },
                electrodeAreaCm2 = when {
                    clearElectrodeArea -> null
                    electrodeAreaCm2 != null -> electrodeAreaCm2.takeIf { it > 0.0 }
                    else -> p.electrodeAreaCm2
                },
                updatedAtMillis = System.currentTimeMillis()
            )
        }
    }

    fun sendCurrentPeaksToRandles(): Boolean {
        val profile = _uiState.value.activeProfile ?: return false
        val m = VoltammetryMathEngine.computeCvMetrics(profile)
        if (m.ipaEffective == null && m.ipcEffective == null) return false
        ElectrochemDigitizerBridge.addRandlesPoint(
            RandlesSevcikPoint(
                scanRateMvS = profile.scanRateMvS,
                ipa = m.ipaEffective,
                ipc = m.ipcEffective,
                currentUnit = profile.currentUnitEnum(),
                epaV = m.epaVolts,
                epcV = m.epcVolts,
                sourceTitle = profile.title
            )
        )
        return true
    }

    fun sendCurrentLoopToSupercap(): Boolean {
        val profile = _uiState.value.activeProfile ?: return false
        val m = VoltammetryMathEngine.computeCvMetrics(profile)
        val areaAV = m.loopAreaAV ?: return false
        val dV = m.deltaVVolts ?: return false
        ElectrochemDigitizerBridge.sendLoopToSupercap(
            SupercapLoopHandoff(
                loopAreaAV = areaAV,
                deltaVV = dV,
                scanRateMvS = profile.scanRateMvS,
                activeMassMg = profile.activeMassMg,
                electrodeAreaCm2 = profile.electrodeAreaCm2,
                specificCapacitanceFg = m.specificCapacitanceFg,
                arealCapacitanceMfCm2 = m.arealCapacitanceMfCm2,
                sourceTitle = profile.title
            )
        )
        _uiState.update { it.copy(activeTab = VoltammetryTab.SUPERCAP_GCD) }
        return true
    }

    fun sendEHalfToRefConverter(): Boolean {
        val profile = _uiState.value.activeProfile ?: return false
        val m = VoltammetryMathEngine.computeCvMetrics(profile)
        val eHalfV = m.eHalfVolts ?: return false
        ElectrochemDigitizerBridge.sendPotentialToRefConverter(
            RefElectrodeHandoff(
                potentialVolts = eHalfV,
                refElectrode = profile.refElectrodeEnum(),
                sourceLabel = "${profile.title} (E½)"
            )
        )
        return true
    }

    fun loadSampleCv() {
        val profile = _uiState.value.activeProfile ?: return
        profile.imagePath?.let { storage.deleteImageFile(it) }
        mutateActiveProfile { p ->
            p.copy(
                imagePath = null,
                isSampleChart = true,
                scanRateMvS = 50.0,
                currentUnit = CvCurrentUnit.MICROAMPS.name,
                potentialUnit = CvPotentialUnit.VOLTS.name,
                refElectrode = CvRefElectrode.AG_AGCL.name,
                calibration = VoltammetrySampleGenerator.sampleCalibration(),
                traceNodes = emptyList(),
                peakPins = VoltammetrySampleGenerator.samplePeakPins(),
                updatedAtMillis = System.currentTimeMillis()
            )
        }
        viewModelScope.launch {
            val bmp = withContext(Dispatchers.Default) {
                VoltammetrySampleGenerator.generateSampleCvBitmap()
            }
            _uiState.update {
                it.copy(
                    activeBitmap = bmp,
                    statusMessage = "Loaded reversible 5 mM K₃[Fe(CN)₆] sample CV"
                )
            }
        }
    }

    fun importImageUri(uri: Uri) {
        val profile = _uiState.value.activeProfile ?: return
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                storage.importImageFromUri(profile.id, uri)
            }
            if (result != null) {
                val (path, bmp) = result
                profile.imagePath?.let { old -> if (old != path) storage.deleteImageFile(old) }
                mutateProfileById(profile.id) { p ->
                    p.copy(
                        imagePath = path,
                        isSampleChart = false,
                        updatedAtMillis = System.currentTimeMillis()
                    )
                }
                _uiState.update {
                    it.copy(
                        activeBitmap = bmp,
                        toolMode = CvToolMode.CALIBRATE,
                        statusMessage = "Image imported — drag Origin, E Max, and I Max pins"
                    )
                }
            } else {
                _uiState.update { it.copy(statusMessage = "Could not load the selected image") }
            }
        }
    }

    fun importCsvText(rawCsv: String): Boolean {
        val parsed = VoltammetryMathEngine.parsePotentiostatCsv(rawCsv)
        if (parsed.size < 3) {
            _uiState.update { it.copy(statusMessage = "Need at least 3 valid (E, I) rows") }
            return false
        }
        val cal = VoltammetryMathEngine.suggestedAxisBounds(parsed)
        val sampled = VoltammetryMathEngine.downsamplePoints(parsed, maxPoints = 96)
        val nodes = sampled.mapNotNull { pt ->
            cal.dataToNorm(pt.e, pt.i)?.let { CvTraceNode(point = it) }
        }
        mutateActiveProfile { p ->
            p.copy(
                calibration = cal,
                traceNodes = nodes,
                peakPins = emptyList(),
                updatedAtMillis = System.currentTimeMillis()
            )
        }
        _uiState.update {
            it.copy(
                toolMode = CvToolMode.PEAKS,
                statusMessage = "Imported ${parsed.size} points (${nodes.size} vertices plotted)"
            )
        }
        return true
    }

    fun updateCalibrationCorner(corner: CvCalibrationCorner, point: CvNormPoint, persist: Boolean = true) {
        val clamped = CvNormPoint(point.u.coerceIn(0f, 1f), point.v.coerceIn(0f, 1f))
        mutateActiveProfile(persist = persist) { p ->
            val cal = p.calibration
            val updatedCal = when (corner) {
                CvCalibrationCorner.ORIGIN -> cal.copy(origin = clamped)
                CvCalibrationCorner.X_MAX -> cal.copy(xMax = clamped)
                CvCalibrationCorner.Y_MAX -> cal.copy(yMax = clamped)
            }
            p.copy(calibration = updatedCal, updatedAtMillis = System.currentTimeMillis())
        }
    }

    fun updateAxisBound(field: CvAxisBoundField, value: Double) {
        if (!value.isFinite()) return
        mutateActiveProfile { p ->
            val c = p.calibration
            val updated = when (field) {
                CvAxisBoundField.E_MIN -> c.copy(eMin = value)
                CvAxisBoundField.E_MAX -> c.copy(eMax = value)
                CvAxisBoundField.I_MIN -> c.copy(iMin = value)
                CvAxisBoundField.I_MAX -> c.copy(iMax = value)
            }
            p.copy(calibration = updated, updatedAtMillis = System.currentTimeMillis())
        }
    }

    fun beginTraceUndoSnapshot() {
        val profile = _uiState.value.activeProfile ?: return
        pushTraceUndoSnapshot(profile.id, profile.traceNodes)
    }

    fun commitFreehandTraceLoop(rawPoints: List<CvNormPoint>) {
        val profile = _uiState.value.activeProfile ?: return
        val simplified = VoltammetrySplineEngine.simplifyClosedLoop(
            rawPoints = rawPoints,
            calibration = profile.calibration,
            targetMinNodes = 18,
            targetMaxNodes = 32
        )
        if (simplified.size < 3) {
            _uiState.update { it.copy(statusMessage = "Trace around the closed CV loop inside the calibrated axes") }
            return
        }
        pushTraceUndoSnapshot(profile.id, profile.traceNodes)
        val newNodes = simplified.map { CvTraceNode(point = it) }
        mutateActiveProfile { p ->
            p.copy(
                traceNodes = newNodes,
                updatedAtMillis = System.currentTimeMillis()
            )
        }
        _uiState.update {
            it.copy(
                selectedNodeId = null,
                statusMessage = "Traced smooth closed loop (${newNodes.size} nodes)"
            )
        }
    }

    fun insertTraceNodeOnLoop(insertIndex: Int, point: CvNormPoint): Boolean {
        val profile = _uiState.value.activeProfile ?: return false
        val clamped = CvNormPoint(point.u.coerceIn(0f, 1f), point.v.coerceIn(0f, 1f))
        val safeIdx = insertIndex.coerceIn(0, profile.traceNodes.size)
        pushTraceUndoSnapshot(profile.id, profile.traceNodes)
        val created = CvTraceNode(point = clamped)
        val updated = profile.traceNodes.toMutableList().apply { add(safeIdx, created) }
        mutateActiveProfile { p ->
            p.copy(traceNodes = updated, updatedAtMillis = System.currentTimeMillis())
        }
        _uiState.update { it.copy(selectedNodeId = created.id) }
        return true
    }

    fun addTraceVertex(point: CvNormPoint) {
        val profile = _uiState.value.activeProfile ?: return
        pushTraceUndoSnapshot(profile.id, profile.traceNodes)
        val clamped = CvNormPoint(point.u.coerceIn(0f, 1f), point.v.coerceIn(0f, 1f))
        val newNode = CvTraceNode(point = clamped)
        mutateActiveProfile { p ->
            p.copy(
                traceNodes = p.traceNodes + newNode,
                updatedAtMillis = System.currentTimeMillis()
            )
        }
        _uiState.update { it.copy(selectedNodeId = newNode.id) }
    }

    fun moveTraceNode(nodeId: String, point: CvNormPoint, persist: Boolean = true) {
        val clamped = CvNormPoint(point.u.coerceIn(0f, 1f), point.v.coerceIn(0f, 1f))
        mutateActiveProfile(persist = persist) { p ->
            p.copy(
                traceNodes = p.traceNodes.map { if (it.id == nodeId) it.copy(point = clamped) else it },
                updatedAtMillis = System.currentTimeMillis()
            )
        }
    }

    fun undoLastTraceNode() {
        val profile = _uiState.value.activeProfile ?: return
        val stack = traceUndoStacks[profile.id]
        if (stack != null && stack.isNotEmpty()) {
            val previous = stack.removeLast()
            mutateActiveProfile { p ->
                p.copy(
                    traceNodes = previous,
                    updatedAtMillis = System.currentTimeMillis()
                )
            }
            _uiState.update { it.copy(selectedNodeId = null) }
        } else {
            mutateActiveProfile { p ->
                if (p.traceNodes.isEmpty()) p
                else p.copy(
                    traceNodes = p.traceNodes.dropLast(1),
                    updatedAtMillis = System.currentTimeMillis()
                )
            }
        }
    }

    fun placeOrReplacePeakPin(kind: CvPeakKind, point: CvNormPoint) {
        val clamped = CvNormPoint(point.u.coerceIn(0f, 1f), point.v.coerceIn(0f, 1f))
        var targetId: String? = null
        mutateActiveProfile { p ->
            val existing = p.peakPins.firstOrNull { it.kind == kind }
            val updatedPins = if (existing != null) {
                targetId = existing.id
                p.peakPins.map { if (it.id == existing.id) it.copy(point = clamped) else it }
            } else {
                val created = CvPeakPin(kind = kind, point = clamped)
                targetId = created.id
                p.peakPins + created
            }
            p.copy(peakPins = updatedPins, updatedAtMillis = System.currentTimeMillis())
        }
        _uiState.update { it.copy(selectedPeakId = targetId) }
    }

    fun movePeakPin(peakId: String, point: CvNormPoint, persist: Boolean = true) {
        val clamped = CvNormPoint(point.u.coerceIn(0f, 1f), point.v.coerceIn(0f, 1f))
        mutateActiveProfile(persist = persist) { p ->
            p.copy(
                peakPins = p.peakPins.map { if (it.id == peakId) it.copy(point = clamped) else it },
                updatedAtMillis = System.currentTimeMillis()
            )
        }
    }

    fun clearTrace() {
        val profile = _uiState.value.activeProfile
        if (profile != null && profile.traceNodes.isNotEmpty()) {
            pushTraceUndoSnapshot(profile.id, profile.traceNodes)
        }
        mutateActiveProfile { p ->
            p.copy(traceNodes = emptyList(), updatedAtMillis = System.currentTimeMillis())
        }
        _uiState.update { it.copy(selectedNodeId = null, statusMessage = "Cleared traced loop") }
    }

    fun clearPeaks() {
        mutateActiveProfile { p ->
            p.copy(peakPins = emptyList(), updatedAtMillis = System.currentTimeMillis())
        }
        _uiState.update { it.copy(selectedPeakId = null, statusMessage = "Cleared peak & baseline pins") }
    }

    fun resetCalibration() {
        val profile = _uiState.value.activeProfile ?: return
        val resetCal = if (profile.isSampleChart) {
            VoltammetrySampleGenerator.sampleCalibration()
        } else {
            CvCalibration2D()
        }
        mutateActiveProfile { p ->
            p.copy(calibration = resetCal, updatedAtMillis = System.currentTimeMillis())
        }
        _uiState.update { it.copy(selectedCorner = null, statusMessage = "Calibration pins reset") }
    }

    fun flushSave() {
        storage.saveProfiles(_uiState.value.profiles)
    }

    private fun loadBitmapForProfile(profile: VoltammetryScanProfile) {
        viewModelScope.launch {
            val bmp = withContext(Dispatchers.IO) {
                when {
                    profile.isSampleChart -> VoltammetrySampleGenerator.generateSampleCvBitmap()
                    !profile.imagePath.isNullOrBlank() -> storage.loadBitmap(profile.imagePath)
                    else -> null
                }
            }
            if (_uiState.value.activeProfileId == profile.id) {
                _uiState.update { it.copy(activeBitmap = bmp) }
            }
        }
    }

    private fun mutateActiveProfile(
        persist: Boolean = true,
        transform: (VoltammetryScanProfile) -> VoltammetryScanProfile
    ) {
        val id = _uiState.value.activeProfileId ?: return
        mutateProfileById(id, persist = persist, transform = transform)
    }

    private fun mutateProfileById(
        id: String,
        persist: Boolean = true,
        transform: (VoltammetryScanProfile) -> VoltammetryScanProfile
    ) {
        _uiState.update { state ->
            val updated = state.profiles
                .map { if (it.id == id) transform(it) else it }
                .sortedByDescending { it.updatedAtMillis }
            if (persist) {
                storage.saveProfiles(updated)
            }
            state.copy(profiles = updated)
        }
    }
}
