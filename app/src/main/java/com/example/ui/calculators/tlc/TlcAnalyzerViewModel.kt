package com.example.ui.calculators.tlc

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

/**
 * UI summary model for each reaction profile card on Screen 1 ("TLC Reaction Profiles").
 */
data class TlcProfileCardSummary(
    val profile: TlcReactionProfile,
    val plateCount: Int,
    val latestProgressPercent: Int?,
    val latestProgressStatus: String,
    val latestTimeLabel: String
) {
    /**
     * Formatted badge text such as `"In Progress • 65%"`, `"Complete • 100%"`, or `"Not Started • 0%"`.
     */
    val formattedProgressBadge: String
        get() {
            if (plateCount == 0) return "No TLC Plates Yet"
            val pct = latestProgressPercent
            return when {
                pct == null -> latestProgressStatus.ifBlank { "Monitoring" }
                pct <= 0 -> "Not Started • 0%"
                pct >= 100 -> "Complete • 100%"
                else -> "In Progress • $pct%"
            }
        }
}

/**
 * ViewModel managing TLC Reaction Profiles, chronological TLC plates, interactive spot annotations,
 * live Rf & polarity calculations, and optical conversion progress estimation.
 */
class TlcAnalyzerViewModel(
    application: Application
) : AndroidViewModel(application) {

    private val repository = TlcRepository(application)

    // -------------------------------------------------------------------------
    // Screen 1 State: Reaction Profiles & Search Filtering
    // -------------------------------------------------------------------------
    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    val allProfiles: StateFlow<List<TlcReactionProfile>> = repository.allProfiles
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList()
        )

    private val allPlates: StateFlow<List<TlcPlateEntry>> = repository.allPlates
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList()
        )

    private val allSpots: StateFlow<List<TlcSpot>> = repository.allSpots
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList()
        )

    /**
     * All reaction profile cards with plate counts and latest progress status,
     * filtered reactively by [searchQuery] (matching reaction name, solvent system, or notes).
     */
    val filteredProfileSummaries: StateFlow<List<TlcProfileCardSummary>> = combine(
        allProfiles,
        allPlates,
        _searchQuery
    ) { profiles, plates, query ->
        val platesByProfile = plates.groupBy { it.profileId }
        val trimmedQuery = query.trim()

        profiles
            .filter { profile ->
                if (trimmedQuery.isEmpty()) {
                    true
                } else {
                    profile.reactionName.contains(trimmedQuery, ignoreCase = true) ||
                        profile.solventSystem.contains(trimmedQuery, ignoreCase = true) ||
                        profile.stationaryPhase.displayName.contains(trimmedQuery, ignoreCase = true) ||
                        profile.notes.contains(trimmedQuery, ignoreCase = true)
                }
            }
            .map { profile ->
                val profilePlates = platesByProfile[profile.id].orEmpty().sortedBy { it.timestamp }
                val latestPlate = profilePlates.lastOrNull()
                val startMillis = TlcTimeUtils.resolveEffectiveStartMillis(profile, profilePlates)
                val computedLatestLabel = latestPlate?.let {
                    TlcTimeUtils.formatPlateDisplayLabel(startMillis, it.timestamp)
                }.orEmpty()
                TlcProfileCardSummary(
                    profile = profile,
                    plateCount = profilePlates.size,
                    latestProgressPercent = latestPlate?.estimatedProgressPercent,
                    latestProgressStatus = latestPlate?.progressStatus ?: "No Plates",
                    latestTimeLabel = computedLatestLabel
                )
            }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptyList()
    )

    // -------------------------------------------------------------------------
    // Screen 2 State: Selected Reaction Profile Details & Timeline
    // -------------------------------------------------------------------------
    private val _activeProfileId = MutableStateFlow<String?>(null)
    val activeProfileId: StateFlow<String?> = _activeProfileId.asStateFlow()

    val activeProfile: StateFlow<TlcReactionProfile?> = combine(
        allProfiles,
        _activeProfileId
    ) { profiles, id ->
        if (id == null) null else profiles.firstOrNull { it.id == id }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = null
    )

    val activeProfilePlatesWithSpots: StateFlow<List<TlcPlateWithSpots>> = combine(
        allPlates,
        allSpots,
        _activeProfileId
    ) { plates, spots, profileId ->
        if (profileId == null) return@combine emptyList()
        val spotsByPlate = spots.groupBy { it.plateId }
        plates
            .filter { it.profileId == profileId }
            .sortedBy { it.timestamp }
            .map { plate ->
                TlcPlateWithSpots(
                    plate = plate,
                    spots = spotsByPlate[plate.id].orEmpty()
                )
            }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptyList()
    )

    /**
     * Overall chemical polarity ranking across all spots recorded in the selected reaction profile.
     */
    val activeProfilePolarityRanking: StateFlow<List<TlcPolarityRankEntry>> = combine(
        activeProfile,
        activeProfilePlatesWithSpots
    ) { profile, platesWithSpots ->
        if (profile == null) return@combine emptyList()
        val allProfileSpots = platesWithSpots.flatMap { it.spots }
        TlcAnalyzerEngine.rankPolarity(
            spots = allProfileSpots,
            stationaryPhase = profile.stationaryPhase
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptyList()
    )

    /**
     * Effective reaction start timestamp for the currently selected reaction profile.
     */
    val activeProfileStartMillis: StateFlow<Long> = combine(
        activeProfile,
        activeProfilePlatesWithSpots
    ) { profile, platesWithSpots ->
        if (profile == null) {
            TlcTimeUtils.truncateToMinute(System.currentTimeMillis())
        } else {
            TlcTimeUtils.resolveEffectiveStartMillis(
                profile = profile,
                profilePlates = platesWithSpots.map { it.plate }
            )
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = TlcTimeUtils.truncateToMinute(System.currentTimeMillis())
    )

    /**
     * Chronological reaction timeline trend analysis for the selected reaction profile.
     */
    val activeProfileTimelineAnalysis: StateFlow<TlcTimelineAnalysisResult> = combine(
        activeProfile,
        activeProfilePlatesWithSpots
    ) { profile, platesWithSpots ->
        val plates = platesWithSpots.map { it.plate }
        val startMillis = profile?.let { TlcTimeUtils.resolveEffectiveStartMillis(it, plates) }
        TlcAnalyzerEngine.analyzeReactionTimeline(
            plates = plates,
            reactionStartMillis = startMillis
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = TlcAnalyzerEngine.analyzeReactionTimeline(emptyList())
    )

    /**
     * Scientific 3-tier progress result for the latest TLC plate in the active reaction profile,
     * including calculation method badge and chemistry warnings/notes.
     */
    val activeProfileLatestPlateProgress: StateFlow<PlateProgressResult?> = combine(
        activeProfilePlatesWithSpots
    ) { (platesWithSpots) ->
        if (platesWithSpots.isEmpty()) return@combine null
        val sorted = platesWithSpots.sortedBy { it.plate.timestamp }
        val latest = sorted.last()
        val earliestSpots = sorted.firstOrNull()
            ?.takeIf { it.plate.id != latest.plate.id }
            ?.spots
        TlcAnalyzerEngine.analyzePlateProgress(
            spots = latest.spots,
            earliestPlateSpots = earliestSpots
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = null
    )

    // -------------------------------------------------------------------------
    // Screen 3 State: Active TLC Plate Editor
    // -------------------------------------------------------------------------
    private val _activePlateId = MutableStateFlow<String?>(null)
    val activePlateId: StateFlow<String?> = _activePlateId.asStateFlow()

    private val _editorBitmap = MutableStateFlow<Bitmap?>(null)
    val editorBitmap: StateFlow<Bitmap?> = _editorBitmap.asStateFlow()

    private val _selectedSpotId = MutableStateFlow<String?>(null)
    val selectedSpotId: StateFlow<String?> = _selectedSpotId.asStateFlow()

    val activePlateEntry: StateFlow<TlcPlateEntry?> = combine(
        allPlates,
        _activePlateId
    ) { plates, plateId ->
        if (plateId == null) null else plates.firstOrNull { it.id == plateId }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = null
    )

    val activePlateSpots: StateFlow<List<TlcSpot>> = combine(
        allSpots,
        _activePlateId
    ) { spots, plateId ->
        if (plateId == null) emptyList() else spots.filter { it.plateId == plateId }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptyList()
    )

    val activePlatePolarityRanking: StateFlow<List<TlcPolarityRankEntry>> = combine(
        activeProfile,
        activePlateSpots
    ) { profile, spots ->
        val phase = profile?.stationaryPhase ?: TlcStationaryPhase.NORMAL_PHASE_SILICA
        TlcAnalyzerEngine.rankPolarity(spots, phase)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptyList()
    )

    val activePlateProgressAnalysis: StateFlow<PlateProgressResult> = combine(
        activePlateEntry,
        activePlateSpots,
        activeProfilePlatesWithSpots
    ) { activePlate, spots, profilePlatesWithSpots ->
        val earliestPlateSpots = profilePlatesWithSpots
            .sortedBy { it.plate.timestamp }
            .firstOrNull()
            ?.takeIf { it.plate.id != activePlate?.id }
            ?.spots
        TlcAnalyzerEngine.analyzePlateProgress(
            spots = spots,
            earliestPlateSpots = earliestPlateSpots
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = TlcAnalyzerEngine.analyzePlateProgress(emptyList())
    )

    init {
        viewModelScope.launch {
            repository.ensureInitialized()
            seedDefaultReactionProfilesIfEmpty()
        }
    }

    // -------------------------------------------------------------------------
    // Search & Profile Actions
    // -------------------------------------------------------------------------

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun selectProfile(profileId: String?) {
        _activeProfileId.value = profileId
        if (profileId == null) {
            closePlateEditor()
        }
    }

    fun selectProfile(profile: TlcReactionProfile?) {
        selectProfile(profile?.id)
    }

    fun createReactionProfile(
        reactionName: String,
        solventSystem: String,
        stationaryPhase: TlcStationaryPhase = TlcStationaryPhase.NORMAL_PHASE_SILICA,
        notes: String = "",
        reactionStartMillis: Long = TlcTimeUtils.truncateToMinute(System.currentTimeMillis()),
        selectAfterCreate: Boolean = false,
        onCreated: ((TlcReactionProfile) -> Unit)? = null
    ) {
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val normalizedStart = TlcTimeUtils.truncateToMinute(reactionStartMillis)
            val newProfile = TlcReactionProfile(
                id = UUID.randomUUID().toString(),
                reactionName = reactionName.trim().ifEmpty { "New Reaction Profile" },
                solventSystem = solventSystem.trim().ifEmpty { "Hexane:EtOAc 7:3" },
                stationaryPhase = stationaryPhase,
                notes = notes.trim(),
                createdAt = now,
                updatedAt = now,
                reactionStartMillis = normalizedStart
            )
            val saved = repository.createOrUpdateProfile(newProfile)
            if (selectAfterCreate) {
                _activeProfileId.value = saved.id
            }
            onCreated?.invoke(saved)
        }
    }

    fun updateReactionProfile(
        profileId: String,
        reactionName: String,
        solventSystem: String,
        stationaryPhase: TlcStationaryPhase,
        notes: String,
        reactionStartMillis: Long? = null
    ) {
        viewModelScope.launch {
            val existing = repository.getProfileById(profileId) ?: return@launch
            val existingPlates = repository.getPlatesForProfileOnce(profileId)
            val resolvedStart = reactionStartMillis?.let { TlcTimeUtils.truncateToMinute(it) }
                ?: TlcTimeUtils.resolveEffectiveStartMillis(existing, existingPlates)

            val updated = existing.copy(
                reactionName = reactionName.trim().ifEmpty { existing.reactionName },
                solventSystem = solventSystem.trim().ifEmpty { existing.solventSystem },
                stationaryPhase = stationaryPhase,
                notes = notes.trim(),
                updatedAt = System.currentTimeMillis(),
                reactionStartMillis = resolvedStart
            )
            repository.createOrUpdateProfile(updated)

            // Recompute elapsed labels for all plates in this profile so t = ... stays synced
            if (existingPlates.isNotEmpty()) {
                existingPlates.sortedBy { it.timestamp }.forEach { plate ->
                    val newLabel = TlcTimeUtils.formatPlateDisplayLabel(resolvedStart, plate.timestamp)
                    if (newLabel != plate.timeLabel) {
                        repository.createOrUpdatePlate(
                            plate = plate.copy(timeLabel = newLabel),
                            recalculateSpotsRf = false
                        )
                    }
                }
            }
        }
    }

    fun deleteReactionProfile(profileId: String) {
        viewModelScope.launch {
            if (_activeProfileId.value == profileId) {
                _activeProfileId.value = null
                closePlateEditor()
            }
            repository.deleteProfile(profileId)
        }
    }

    // -------------------------------------------------------------------------
    // TLC Plate Actions
    // -------------------------------------------------------------------------

    fun createNewPlate(
        profileId: String? = _activeProfileId.value,
        timeLabel: String = "",
        notes: String = "",
        plateTimestampMillis: Long? = null,
        sourceImageUri: Uri? = null,
        openInEditor: Boolean = true,
        onCreated: ((TlcPlateEntry) -> Unit)? = null
    ) {
        val targetProfileId = profileId ?: return
        viewModelScope.launch {
            val profile = repository.getProfileById(targetProfileId)
            val existingPlates = repository.getPlatesForProfileOnce(targetProfileId)
            val now = TlcTimeUtils.truncateToMinute(plateTimestampMillis ?: System.currentTimeMillis())

            // If creating the very first plate on a profile that still has no explicit start override
            // before this plate, align reactionStartMillis so plate 1 cleanly shows t = 0m
            val effectiveStartMillis = if (profile != null) {
                if (existingPlates.isEmpty() && profile.reactionStartMillis <= 0L) {
                    now
                } else {
                    TlcTimeUtils.resolveEffectiveStartMillis(profile, existingPlates)
                }
            } else {
                existingPlates.minOfOrNull { it.timestamp } ?: now
            }

            val resolvedTimeLabel = timeLabel.trim().ifEmpty {
                TlcTimeUtils.formatPlateDisplayLabel(effectiveStartMillis, now)
            }

            val plateId = UUID.randomUUID().toString()
            var imagePath = ""
            if (sourceImageUri != null) {
                imagePath = TlcImageStorage.saveImageFromUri(
                    context = getApplication(),
                    sourceUri = sourceImageUri,
                    plateId = plateId
                ).orEmpty()
            } else {
                // Generate a clean UV-254 synthetic plate canvas so the user can immediately annotate or replace with camera/gallery photo
                val demoBitmap = createSyntheticTlcPlateBitmap(progressFraction = 0.5f)
                imagePath = TlcImageStorage.saveBitmap(
                    context = getApplication(),
                    bitmap = demoBitmap,
                    plateId = plateId
                )
            }

            val newPlate = TlcPlateEntry(
                id = plateId,
                profileId = targetProfileId,
                timestamp = now,
                timeLabel = resolvedTimeLabel,
                imagePath = imagePath,
                baselineY = 0.85f,
                solventFrontY = 0.15f,
                notes = notes.trim(),
                estimatedProgressPercent = null,
                progressStatus = "No Spots Annotated"
            )

            val savedPlate = repository.createOrUpdatePlate(newPlate, recalculateSpotsRf = false)
            if (openInEditor) {
                openPlateInEditor(savedPlate.id)
            }
            onCreated?.invoke(savedPlate)
        }
    }

    fun openPlateInEditor(plateId: String) {
        _activePlateId.value = plateId
        _selectedSpotId.value = null
        viewModelScope.launch(Dispatchers.IO) {
            val plate = repository.getPlateById(plateId)
            val loaded = TlcImageStorage.loadBitmap(plate?.imagePath)
                ?: createSyntheticTlcPlateBitmap(
                    progressFraction = (plate?.estimatedProgressPercent ?: 50) / 100f
                )
            _editorBitmap.value = loaded
        }
    }

    fun closePlateEditor() {
        _activePlateId.value = null
        _selectedSpotId.value = null
        _editorBitmap.value = null
    }

    fun updatePlateTimeLabel(plateId: String, newTimeLabel: String) {
        viewModelScope.launch {
            val plate = repository.getPlateById(plateId) ?: return@launch
            repository.createOrUpdatePlate(
                plate = plate.copy(timeLabel = newTimeLabel),
                recalculateSpotsRf = false
            )
        }
    }

    /**
     * Updates a TLC plate's clock timestamp and automatically recomputes its elapsed time label
     * relative to the profile's `reactionStartMillis`.
     * When [syncAsReactionStart] is true (e.g. updating a `t = 0m` reference plate),
     * updates the profile's start time and recomputes elapsed labels for ALL plates in the profile.
     */
    fun updatePlateTimestamp(
        plateId: String,
        newTimestampMillis: Long,
        syncAsReactionStart: Boolean = false
    ) {
        viewModelScope.launch {
            val plate = repository.getPlateById(plateId) ?: return@launch
            val profile = repository.getProfileById(plate.profileId) ?: return@launch
            val normalizedTs = TlcTimeUtils.truncateToMinute(newTimestampMillis)

            if (syncAsReactionStart) {
                val updatedProfile = profile.copy(
                    reactionStartMillis = normalizedTs,
                    updatedAt = System.currentTimeMillis()
                )
                repository.createOrUpdateProfile(updatedProfile)

                val allProfilePlates = repository.getPlatesForProfileOnce(profile.id)
                allProfilePlates.forEach { entry ->
                    val targetTs = if (entry.id == plateId) normalizedTs else entry.timestamp
                    val updatedLabel = TlcTimeUtils.formatPlateDisplayLabel(normalizedTs, targetTs)
                    repository.createOrUpdatePlate(
                        plate = entry.copy(timestamp = targetTs, timeLabel = updatedLabel),
                        recalculateSpotsRf = false
                    )
                }
            } else {
                val existingPlates = repository.getPlatesForProfileOnce(profile.id)
                val startMillis = TlcTimeUtils.resolveEffectiveStartMillis(profile, existingPlates)
                val updatedLabel = TlcTimeUtils.formatPlateDisplayLabel(startMillis, normalizedTs)
                repository.createOrUpdatePlate(
                    plate = plate.copy(
                        timestamp = normalizedTs,
                        timeLabel = updatedLabel
                    ),
                    recalculateSpotsRf = false
                )
            }
        }
    }

    fun updatePlateNotes(plateId: String, newNotes: String) {
        viewModelScope.launch {
            val plate = repository.getPlateById(plateId) ?: return@launch
            repository.createOrUpdatePlate(
                plate = plate.copy(notes = newNotes),
                recalculateSpotsRf = false
            )
        }
    }

    fun updatePlateGuides(
        plateId: String,
        baselineY: Float,
        solventFrontY: Float
    ) {
        viewModelScope.launch {
            val plate = repository.getPlateById(plateId) ?: return@launch
            val safeFront = solventFrontY.coerceIn(0.03f, 0.90f)
            val safeBaseline = baselineY.coerceIn((safeFront + 0.05f).coerceAtMost(0.97f), 0.97f)
            repository.createOrUpdatePlate(
                plate = plate.copy(
                    baselineY = safeBaseline,
                    solventFrontY = safeFront
                ),
                recalculateSpotsRf = true
            )
        }
    }

    fun attachImageUriToPlate(plateId: String, uri: Uri) {
        viewModelScope.launch {
            val updated = repository.attachImageUriToPlate(plateId, uri)
            if (updated != null && _activePlateId.value == plateId) {
                val bmp = withContext(Dispatchers.IO) {
                    TlcImageStorage.loadBitmap(updated.imagePath)
                }
                if (bmp != null) {
                    _editorBitmap.value = bmp
                }
            }
        }
    }

    fun attachBitmapToPlate(plateId: String, bitmap: Bitmap) {
        viewModelScope.launch {
            val updated = repository.attachBitmapToPlate(plateId, bitmap)
            if (updated != null && _activePlateId.value == plateId) {
                _editorBitmap.value = bitmap
            }
        }
    }

    /**
     * Rotates the active TLC plate bitmap by 90° clockwise, saves the rotated image to local storage,
     * and re-samples spot intensities.
     */
    fun rotateActivePlateBitmap90() {
        val plateId = _activePlateId.value ?: return
        val currentBitmap = _editorBitmap.value ?: return
        viewModelScope.launch(Dispatchers.Default) {
            val matrix = android.graphics.Matrix().apply { postRotate(90f) }
            val rotated = Bitmap.createBitmap(
                currentBitmap,
                0,
                0,
                currentBitmap.width,
                currentBitmap.height,
                matrix,
                true
            )
            val updated = repository.attachBitmapToPlate(plateId, rotated)
            if (updated != null && _activePlateId.value == plateId) {
                _editorBitmap.value = rotated
            }
        }
    }

    /**
     * Finalizes the active plate by sampling spot intensities from the active bitmap,
     * updating [TlcPlateEntry] metadata ([timeLabel], [notes], [estimatedProgressPercent], [progressStatus])
     * and all [TlcSpot] records in local storage, and invoking [onSaved].
     */
    fun saveAndFinalizeActivePlate(
        timeLabel: String,
        notes: String,
        plateTimestampMillis: Long? = null,
        onSaved: () -> Unit
    ) {
        val plateId = _activePlateId.value ?: run {
            onSaved()
            return
        }
        viewModelScope.launch {
            val existingPlate = repository.getPlateById(plateId)
            if (existingPlate != null) {
                val bmp = _editorBitmap.value
                val currentSpots = repository.getSpotsForPlateOnce(plateId)
                if (currentSpots.isNotEmpty()) {
                    val refreshedSpots = currentSpots.map { spot ->
                        val rf = TlcAnalyzerEngine.calculateRf(
                            spotY = spot.y,
                            baselineY = existingPlate.baselineY,
                            solventFrontY = existingPlate.solventFrontY
                        )
                        val intensity = if (bmp != null) {
                            TlcAnalyzerEngine.sampleSpotIntensity(
                                bitmap = bmp,
                                spotX = spot.x,
                                spotY = spot.y,
                                radius = spot.radius
                            )
                        } else {
                            spot.relativeIntensity
                        }
                        spot.copy(
                            rfValue = rf,
                            relativeIntensity = intensity
                        )
                    }
                    repository.replaceSpotsForPlate(plateId, refreshedSpots)
                }

                val latestPlate = repository.getPlateById(plateId) ?: existingPlate
                val finalTimestamp = plateTimestampMillis?.let { TlcTimeUtils.truncateToMinute(it) }
                    ?: latestPlate.timestamp
                val profile = repository.getProfileById(latestPlate.profileId)
                val existingPlates = repository.getPlatesForProfileOnce(latestPlate.profileId)
                val finalLabel = if (profile != null) {
                    val startMillis = TlcTimeUtils.resolveEffectiveStartMillis(profile, existingPlates)
                    TlcTimeUtils.formatPlateDisplayLabel(startMillis, finalTimestamp)
                } else {
                    timeLabel.trim().ifEmpty { latestPlate.timeLabel }
                }

                repository.createOrUpdatePlate(
                    plate = latestPlate.copy(
                        timestamp = finalTimestamp,
                        timeLabel = finalLabel,
                        notes = notes.trim()
                    ),
                    recalculateSpotsRf = true
                )
            }
            onSaved()
        }
    }

    /**
     * Distinct spot names previously used across all plates in the active reaction profile,
     * provided as quick suggestion chips inside the Spot Editor.
     */
    val previousProfileSpotNames: StateFlow<List<String>> = combine(
        activeProfilePlatesWithSpots
    ) { (platesWithSpots) ->
        platesWithSpots
            .flatMap { it.spots }
            .map { it.name.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptyList()
    )

    fun deletePlate(plateId: String) {
        viewModelScope.launch {
            if (_activePlateId.value == plateId) {
                closePlateEditor()
            }
            repository.deletePlate(plateId)
        }
    }

    // -------------------------------------------------------------------------
    // Spot CRUD & Live Optical Sampling
    // -------------------------------------------------------------------------

    fun selectSpot(spotId: String?) {
        _selectedSpotId.value = spotId
    }

    fun addSpotToActivePlate(
        x: Float,
        y: Float,
        name: String = "",
        role: TlcSpotRole = TlcSpotRole.STARTING_MATERIAL,
        lane: TlcLane = TlcLane.REACTION_MIX,
        radius: Float = 0.04f
    ) {
        val plateId = _activePlateId.value ?: return
        viewModelScope.launch {
            val existingCount = activePlateSpots.value.size
            val resolvedName = name.trim().ifEmpty {
                when (role) {
                    TlcSpotRole.STARTING_MATERIAL -> "Starting Material"
                    TlcSpotRole.PRODUCT -> "Product"
                    TlcSpotRole.INTERMEDIATE -> "Intermediate"
                    TlcSpotRole.BYPRODUCT -> "Byproduct"
                    TlcSpotRole.UNKNOWN -> "Spot ${existingCount + 1}"
                }
            }
            val newSpot = TlcSpot(
                id = UUID.randomUUID().toString(),
                plateId = plateId,
                x = x.coerceIn(0.04f, 0.96f),
                y = y.coerceIn(0.04f, 0.96f),
                radius = radius.coerceIn(0.015f, 0.15f),
                name = resolvedName,
                role = role,
                lane = lane
            )
            val saved = repository.createOrUpdateSpot(newSpot, _editorBitmap.value)
            _selectedSpotId.value = saved.id
        }
    }

    fun moveSpot(spotId: String, newX: Float, newY: Float) {
        val currentSpot = activePlateSpots.value.firstOrNull { it.id == spotId } ?: return
        viewModelScope.launch {
            val moved = currentSpot.copy(
                x = newX.coerceIn(0.03f, 0.97f),
                y = newY.coerceIn(0.03f, 0.97f)
            )
            repository.createOrUpdateSpot(moved, _editorBitmap.value)
        }
    }

    fun updateSpotProperties(
        spotId: String,
        name: String,
        role: TlcSpotRole,
        lane: TlcLane,
        radius: Float? = null
    ) {
        val currentSpot = activePlateSpots.value.firstOrNull { it.id == spotId } ?: return
        viewModelScope.launch {
            val updated = currentSpot.copy(
                name = name.trim().ifEmpty { role.displayName },
                role = role,
                lane = lane,
                radius = radius?.coerceIn(0.015f, 0.15f) ?: currentSpot.radius
            )
            repository.createOrUpdateSpot(updated, _editorBitmap.value)
        }
    }

    fun updateSpotRadius(spotId: String, newRadius: Float) {
        val currentSpot = activePlateSpots.value.firstOrNull { it.id == spotId } ?: return
        val clamped = newRadius.coerceIn(0.015f, 0.15f)
        viewModelScope.launch {
            val updated = currentSpot.copy(radius = clamped)
            repository.createOrUpdateSpot(updated, _editorBitmap.value)
        }
    }

    fun deleteSpot(spotId: String) {
        val currentSpot = activePlateSpots.value.firstOrNull { it.id == spotId } ?: return
        viewModelScope.launch {
            if (_selectedSpotId.value == spotId) {
                _selectedSpotId.value = null
            }
            repository.deleteSpot(spotId = spotId, plateId = currentSpot.plateId)
        }
    }

    // -------------------------------------------------------------------------
    // Default Demo Reaction Seeding (mirrors PhAnalyzerViewModel default profiles)
    // -------------------------------------------------------------------------

    private suspend fun seedDefaultReactionProfilesIfEmpty() = withContext(Dispatchers.IO) {
        val existing = repository.allProfiles
        val currentList = DatabaseProviderHelper.getProfilesOnce(repository)
        if (currentList.isNotEmpty()) return@withContext

        val now = System.currentTimeMillis()
        val suzukiStartMillis = TlcTimeUtils.todayAt(hourOfDay = 9, minute = 30)
        val suzukiPlate2Millis = TlcTimeUtils.todayAt(hourOfDay = 10, minute = 15)
        val suzukiProfileId = "demo_suzuki_coupling_tlc"
        val suzukiProfile = TlcReactionProfile(
            id = suzukiProfileId,
            reactionName = "Suzuki Cross-Coupling (4-Bromoanisole + PhB(OH)₂)",
            solventSystem = "Hexane:EtOAc 8:2",
            stationaryPhase = TlcStationaryPhase.NORMAL_PHASE_SILICA,
            notes = "Pd(PPh₃)₄ (5 mol%), K₂CO₃, Dioxane/H₂O, 85 °C under N₂. UV-254 visualization.",
            createdAt = suzukiStartMillis,
            updatedAt = now,
            reactionStartMillis = suzukiStartMillis
        )
        repository.createOrUpdateProfile(suzukiProfile)

        // Plate 1: t = 0m (0% Not Started)
        val plate1Id = "demo_suzuki_plate_t0"
        val bmp1 = createSyntheticTlcPlateBitmap(progressFraction = 0.0f)
        val path1 = TlcImageStorage.saveBitmap(getApplication(), bmp1, plate1Id)
        val plate1 = TlcPlateEntry(
            id = plate1Id,
            profileId = suzukiProfileId,
            timestamp = suzukiStartMillis,
            timeLabel = TlcTimeUtils.formatPlateDisplayLabel(suzukiStartMillis, suzukiStartMillis),
            imagePath = path1,
            baselineY = 0.85f,
            solventFrontY = 0.15f,
            notes = "Initial check prior to heating; only aryl bromide starting material visible.",
            estimatedProgressPercent = 0,
            progressStatus = "0% (Not Started)"
        )
        repository.createOrUpdatePlate(plate1, recalculateSpotsRf = false)
        repository.replaceSpotsForPlate(
            plateId = plate1Id,
            spots = listOf(
                TlcSpot(
                    id = "spot_p1_sm_ref",
                    plateId = plate1Id,
                    x = 0.25f,
                    y = 0.62f,
                    radius = 0.042f,
                    name = "4-Bromoanisole (SM)",
                    role = TlcSpotRole.STARTING_MATERIAL,
                    lane = TlcLane.REACTANT_REF,
                    rfValue = TlcAnalyzerEngine.calculateRf(0.62f, 0.85f, 0.15f),
                    relativeIntensity = 0.78f
                ),
                TlcSpot(
                    id = "spot_p1_rxn_sm",
                    plateId = plate1Id,
                    x = 0.52f,
                    y = 0.62f,
                    radius = 0.042f,
                    name = "4-Bromoanisole (SM)",
                    role = TlcSpotRole.STARTING_MATERIAL,
                    lane = TlcLane.REACTION_MIX,
                    rfValue = TlcAnalyzerEngine.calculateRf(0.62f, 0.85f, 0.15f),
                    relativeIntensity = 0.80f
                )
            )
        )

        // Plate 2: t = 45m (64% In Progress)
        val plate2Id = "demo_suzuki_plate_t45"
        val bmp2 = createSyntheticTlcPlateBitmap(progressFraction = 0.64f)
        val path2 = TlcImageStorage.saveBitmap(getApplication(), bmp2, plate2Id)
        val plate2 = TlcPlateEntry(
            id = plate2Id,
            profileId = suzukiProfileId,
            timestamp = suzukiPlate2Millis,
            timeLabel = TlcTimeUtils.formatPlateDisplayLabel(suzukiStartMillis, suzukiPlate2Millis),
            imagePath = path2,
            baselineY = 0.85f,
            solventFrontY = 0.15f,
            notes = "Strong 4-methoxybiphenyl product spot at Rf 0.67; residual SM at Rf 0.33.",
            estimatedProgressPercent = 64,
            progressStatus = "64% (In Progress)"
        )
        repository.createOrUpdatePlate(plate2, recalculateSpotsRf = false)
        repository.replaceSpotsForPlate(
            plateId = plate2Id,
            spots = listOf(
                TlcSpot(
                    id = "spot_p2_sm_ref",
                    plateId = plate2Id,
                    x = 0.25f,
                    y = 0.62f,
                    radius = 0.04f,
                    name = "4-Bromoanisole (SM)",
                    role = TlcSpotRole.STARTING_MATERIAL,
                    lane = TlcLane.REACTANT_REF,
                    rfValue = TlcAnalyzerEngine.calculateRf(0.62f, 0.85f, 0.15f),
                    relativeIntensity = 0.75f
                ),
                TlcSpot(
                    id = "spot_p2_rxn_sm",
                    plateId = plate2Id,
                    x = 0.52f,
                    y = 0.62f,
                    radius = 0.032f,
                    name = "4-Bromoanisole (SM)",
                    role = TlcSpotRole.STARTING_MATERIAL,
                    lane = TlcLane.REACTION_MIX,
                    rfValue = TlcAnalyzerEngine.calculateRf(0.62f, 0.85f, 0.15f),
                    relativeIntensity = 0.27f
                ),
                TlcSpot(
                    id = "spot_p2_rxn_prod",
                    plateId = plate2Id,
                    x = 0.52f,
                    y = 0.38f,
                    radius = 0.044f,
                    name = "4-Methoxybiphenyl (Prod)",
                    role = TlcSpotRole.PRODUCT,
                    lane = TlcLane.REACTION_MIX,
                    rfValue = TlcAnalyzerEngine.calculateRf(0.38f, 0.85f, 0.15f),
                    relativeIntensity = 0.64f
                ),
                TlcSpot(
                    id = "spot_p2_cospot_sm",
                    plateId = plate2Id,
                    x = 0.77f,
                    y = 0.62f,
                    radius = 0.038f,
                    name = "4-Bromoanisole (SM)",
                    role = TlcSpotRole.STARTING_MATERIAL,
                    lane = TlcLane.CO_SPOT,
                    rfValue = TlcAnalyzerEngine.calculateRf(0.62f, 0.85f, 0.15f),
                    relativeIntensity = 0.65f
                ),
                TlcSpot(
                    id = "spot_p2_cospot_prod",
                    plateId = plate2Id,
                    x = 0.77f,
                    y = 0.38f,
                    radius = 0.04f,
                    name = "4-Methoxybiphenyl (Prod)",
                    role = TlcSpotRole.PRODUCT,
                    lane = TlcLane.CO_SPOT,
                    rfValue = TlcAnalyzerEngine.calculateRf(0.38f, 0.85f, 0.15f),
                    relativeIntensity = 0.60f
                )
            )
        )

        // Second demo profile: Reverse-Phase Peptide Deprotection (100% Complete)
        val peptideProfileId = "demo_peptide_boc_deprotection"
        val peptideStartMillis = TlcTimeUtils.todayAt(hourOfDay = 13, minute = 0)
        val peptidePlateMillis = TlcTimeUtils.todayAt(hourOfDay = 14, minute = 0)
        val peptideProfile = TlcReactionProfile(
            id = peptideProfileId,
            reactionName = "Boc-Deprotection of L-Phenylalanine Ester",
            solventSystem = "MeCN:H₂O (6:4 + 0.1% TFA)",
            stationaryPhase = TlcStationaryPhase.REVERSE_PHASE_C18,
            notes = "4M HCl in Dioxane, RT. Ninhydrin stain visualization on C18 RP-TLC.",
            createdAt = peptideStartMillis,
            updatedAt = now - 3_600_000L,
            reactionStartMillis = peptideStartMillis
        )
        repository.createOrUpdateProfile(peptideProfile)

        val plate3Id = "demo_peptide_plate_t60"
        val bmp3 = createSyntheticTlcPlateBitmap(progressFraction = 1.0f)
        val path3 = TlcImageStorage.saveBitmap(getApplication(), bmp3, plate3Id)
        val plate3 = TlcPlateEntry(
            id = plate3Id,
            profileId = peptideProfileId,
            timestamp = peptidePlateMillis,
            timeLabel = TlcTimeUtils.formatPlateDisplayLabel(peptideStartMillis, peptidePlateMillis),
            imagePath = path3,
            baselineY = 0.85f,
            solventFrontY = 0.15f,
            notes = "Boc-protected starting material completely consumed; free amine salt spot only.",
            estimatedProgressPercent = 100,
            progressStatus = "100% (Complete)"
        )
        repository.createOrUpdatePlate(plate3, recalculateSpotsRf = false)
        repository.replaceSpotsForPlate(
            plateId = plate3Id,
            spots = listOf(
                TlcSpot(
                    id = "spot_p3_sm_ref",
                    plateId = plate3Id,
                    x = 0.30f,
                    y = 0.66f,
                    radius = 0.04f,
                    name = "Boc-Phe-OMe (SM)",
                    role = TlcSpotRole.STARTING_MATERIAL,
                    lane = TlcLane.REACTANT_REF,
                    rfValue = TlcAnalyzerEngine.calculateRf(0.66f, 0.85f, 0.15f),
                    relativeIntensity = 0.72f
                ),
                TlcSpot(
                    id = "spot_p3_rxn_prod",
                    plateId = plate3Id,
                    x = 0.65f,
                    y = 0.34f,
                    radius = 0.045f,
                    name = "H-Phe-OMe (Prod)",
                    role = TlcSpotRole.PRODUCT,
                    lane = TlcLane.REACTION_MIX,
                    rfValue = TlcAnalyzerEngine.calculateRf(0.34f, 0.85f, 0.15f),
                    relativeIntensity = 0.86f
                )
            )
        )
    }

    companion object {
        /**
         * Generates a realistic UV-254 fluorescent green F254 silica TLC plate bitmap
         * with dark UV-quenched sample spots so users can test spot sampling and Rf tools immediately.
         */
        fun createSyntheticTlcPlateBitmap(
            width: Int = 540,
            height: Int = 820,
            progressFraction: Float = 0.6f
        ): Bitmap {
            val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)

            // UV-254 F254 green phosphor silica plate background
            val platePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = android.graphics.Color.rgb(168, 224, 152)
            }
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), platePaint)

            // Subtle pencil baseline at y = 0.85 and solvent front at y = 0.15
            val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = android.graphics.Color.argb(110, 60, 90, 60)
                strokeWidth = 2.5f
                style = Paint.Style.STROKE
                pathEffect = DashPathEffect(floatArrayOf(12f, 8f), 0f)
            }
            canvas.drawLine(24f, height * 0.85f, width - 24f, height * 0.85f, linePaint)
            canvas.drawLine(24f, height * 0.15f, width - 24f, height * 0.15f, linePaint)

            fun drawQuenchedSpot(normX: Float, normY: Float, normRadius: Float, darkness: Float) {
                val cx = normX * width
                val cy = normY * height
                val rPx = normRadius * minOf(width, height) * 1.25f
                val alpha = (darkness.coerceIn(0.1f, 0.95f) * 235).toInt()
                val spotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = RadialGradient(
                        cx,
                        cy,
                        rPx,
                        intArrayOf(
                            android.graphics.Color.argb(alpha, 28, 45, 32),
                            android.graphics.Color.argb((alpha * 0.65f).toInt(), 42, 70, 48),
                            android.graphics.Color.argb(0, 168, 224, 152)
                        ),
                        floatArrayOf(0f, 0.58f, 1f),
                        Shader.TileMode.CLAMP
                    )
                }
                canvas.drawCircle(cx, cy, rPx, spotPaint)
            }

            // Lane 1 (Reactant Ref at x = 0.25): Starting Material at y = 0.62
            drawQuenchedSpot(0.25f, 0.62f, 0.042f, 0.80f)

            // Lane 2 (Reaction Mix at x = 0.52): SM fades as progressFraction increases, Product grows at y = 0.38
            val smDarkness = (1f - progressFraction).coerceIn(0f, 1f)
            val prodDarkness = progressFraction.coerceIn(0f, 1f)
            if (smDarkness > 0.05f) {
                drawQuenchedSpot(0.52f, 0.62f, 0.040f, 0.25f + 0.60f * smDarkness)
            }
            if (prodDarkness > 0.05f) {
                drawQuenchedSpot(0.52f, 0.38f, 0.044f, 0.25f + 0.65f * prodDarkness)
            }

            // Lane 3 (Co-Spot at x = 0.77): both SM and Product if reaction started
            drawQuenchedSpot(0.77f, 0.62f, 0.038f, 0.68f)
            if (prodDarkness > 0.05f) {
                drawQuenchedSpot(0.77f, 0.38f, 0.040f, 0.62f)
            }

            return bitmap
        }
    }
}

private object DatabaseProviderHelper {
    suspend fun getProfilesOnce(repository: TlcRepository): List<TlcReactionProfile> {
        return repository.getAllProfilesOnce()
    }
}

class TlcAnalyzerViewModelFactory(
    private val application: Application
) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(TlcAnalyzerViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return TlcAnalyzerViewModel(application) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
    }
}
