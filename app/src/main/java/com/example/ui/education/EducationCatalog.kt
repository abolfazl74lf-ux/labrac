package com.example.ui.education

/**
 * Central tutorial catalog for LabRAC Education.
 *
 * Adding or updating a tutorial takes seconds:
 * - Set `videoUrl` to a YouTube, Aparat, Vimeo, or direct `.mp4` link.
 * - For offline bundled videos in `res/raw/`, set `sourceType = VideoSourceType.LOCAL_RAW`
 *   and put the raw resource name (without extension) in `videoUrl`.
 * - Leave `videoUrl = ""` to gracefully display a "Coming Soon" placeholder dialog.
 */
object EducationCatalog {

    val videos: List<EducationVideo> = listOf(
        EducationVideo(
            id = "getting_started_labrac",
            title = "Getting Started with LabRAC",
            description = "Quick tour of LabRAC's core calculators, search, favorites, offline notebook, and backup workflows.",
            category = EducationCategory.GETTING_STARTED,
            durationLabel = "04:30",
            level = "Beginner",
            sourceType = VideoSourceType.WEB_EMBED,
            // TODO: Paste your YouTube, Aparat, or direct MP4 URL here
            videoUrl = "",
            thumbnailUrl = null,
            linkedToolId = null,
            isFeatured = true
        ),
        EducationVideo(
            id = "nanoparticle_particle_ruler",
            title = "Nanoparticle Size Analysis with Particle Ruler",
            description = "Calibrate TEM/SEM micrographs, separate clustered particles, export CSV size distributions, and compute CV.",
            category = EducationCategory.LAB_TECHNIQUES,
            durationLabel = "06:15",
            level = "Intermediate",
            sourceType = VideoSourceType.WEB_EMBED,
            // TODO: Paste your YouTube, Aparat, or direct MP4 URL here
            videoUrl = "",
            thumbnailUrl = null,
            linkedToolId = "digital_ruler",
            isFeatured = false
        ),
        EducationVideo(
            id = "ftir_raman_nmr_digitizer",
            title = "FT-IR, Raman & NMR Spectrum Digitizer Walkthrough",
            description = "Set 2D axis crosshairs, trace spectral curves or pin peak tips, and run offline compound matching.",
            category = EducationCategory.SPECTROSCOPY,
            durationLabel = "08:20",
            level = "Lab Pro",
            sourceType = VideoSourceType.WEB_EMBED,
            // TODO: Paste your YouTube, Aparat, or direct MP4 URL here
            videoUrl = "",
            thumbnailUrl = null,
            linkedToolId = "ir_lookup",
            isFeatured = true
        ),
        EducationVideo(
            id = "uv_vis_band_gap_tauc",
            title = "UV-Vis Band Gap & Tauc Plot Tutorial",
            description = "Digitize absorbance spectra, apply direct or indirect Tauc transforms, and extract accurate optical E₉ values.",
            category = EducationCategory.SPECTROSCOPY,
            durationLabel = "05:50",
            level = "Intermediate",
            sourceType = VideoSourceType.WEB_EMBED,
            // TODO: Paste your YouTube, Aparat, or direct MP4 URL here
            videoUrl = "",
            thumbnailUrl = null,
            linkedToolId = "uv_vis_band_gap",
            isFeatured = false
        ),
        EducationVideo(
            id = "tlc_rf_tracking_timeline",
            title = "TLC Rf Tracking & Reaction Timeline",
            description = "Track multi-plate reaction progress, measure retention factors from photos, and organize timepoint logs.",
            category = EducationCategory.SPECTROSCOPY,
            durationLabel = "05:10",
            level = "Beginner",
            sourceType = VideoSourceType.WEB_EMBED,
            // TODO: Paste your YouTube, Aparat, or direct MP4 URL here
            videoUrl = "",
            thumbnailUrl = null,
            linkedToolId = "tlc_analyzer",
            isFeatured = false
        ),
        EducationVideo(
            id = "kinetic_shelf_life_arrhenius",
            title = "Kinetic Shelf-Life & Arrhenius Stability Guide",
            description = "Fit 0th/1st/2nd order degradation kinetics, extract Eₐ and t₉₀ from Arrhenius plots, and run Q₁₀/ASAP projections.",
            category = EducationCategory.KINETICS_STABILITY,
            durationLabel = "09:05",
            level = "Lab Pro",
            sourceType = VideoSourceType.WEB_EMBED,
            // TODO: Paste your YouTube, Aparat, or direct MP4 URL here
            videoUrl = "",
            thumbnailUrl = null,
            linkedToolId = "kinetic_shelf_life_stability",
            isFeatured = true
        )
    )

    fun resolveLinkedToolLabel(linkedToolId: String?): String? {
        return when (linkedToolId) {
            "digital_ruler" -> "Particle Ruler"
            "nanoparticle_analyzer" -> "Nanoparticle Analyzer"
            "ir_lookup" -> "FT-IR Analyzer"
            "raman_analyzer" -> "Raman Analyzer"
            "uv_vis_band_gap" -> "UV-Vis Analyzer"
            "tlc_analyzer" -> "TLC Analyzer"
            "kinetic_shelf_life_stability" -> "Shelf-Life Lab"
            null -> null
            else -> "Open Tool"
        }
    }
}
