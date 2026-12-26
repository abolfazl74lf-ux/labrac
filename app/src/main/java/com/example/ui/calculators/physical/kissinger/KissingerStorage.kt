package com.example.ui.calculators.physical.kissinger

import android.content.Context
import android.content.SharedPreferences
import com.example.ui.calculators.physical.arrhenius.ArrheniusTempUnit
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken

data class PersistedKissingerDataset(
    val betaUnit: HeatingRateUnit = HeatingRateUnit.C_PER_MIN,
    val tempUnit: ArrheniusTempUnit = ArrheniusTempUnit.CELSIUS,
    val runs: List<KissingerRunRow>? = KissingerMathEngine.defaultSampleRuns(),
    // Step 1 upgrade: nullable fields for safe Gson migration of legacy Kissinger datasets
    val activeTab: String? = null,
    val tgaCurves: List<TgaCurve>? = null,
    val activeTgaCurveId: String? = null,
    val tgaCalibration: TgaCalibration2D? = null,
    val tgaTempUnit: String? = null,
    val tgaYMode: String? = null,
    val tgaTMinText: String? = null,
    val tgaTMaxText: String? = null,
    val tgaYMinText: String? = null,
    val tgaYMaxText: String? = null,
    val tgaUseGlobalBaseline: Boolean? = null,
    val tgaGlobalW0Text: String? = null,
    val tgaGlobalWInfText: String? = null,
    val extractedIsoMatrix: TgaIsoMatrix? = null,
    // Step 2: nullable fields for OFW/KAS & Isothermal Lifetime persistence
    val isoFocusMethod: String? = null,
    val isoChartMode: String? = null,
    val isoSourceLabel: String? = null,
    val isoLifetimeAlpha: Double? = null,
    val isoServiceTempText: String? = null
)

class KissingerStorage(private val prefs: SharedPreferences) {
    private val gson = Gson()
    private val type = object : TypeToken<PersistedKissingerDataset>() {}.type

    fun load(): PersistedKissingerDataset? {
        val raw = prefs.getString(KEY_DATA, null) ?: return null
        return runCatching {
            val parsed: PersistedKissingerDataset? = gson.fromJson(raw, type)
            parsed?.takeIf { !it.runs.isNullOrEmpty() && it.runs.size >= 2 }
        }.getOrNull()
    }

    fun save(dataset: PersistedKissingerDataset) {
        prefs.edit().putString(KEY_DATA, gson.toJson(dataset)).apply()
    }

    companion object {
        private const val PREFS_NAME = "kissinger_thermal_prefs"
        private const val KEY_DATA = "kissinger_dataset_json"

        fun fromContext(context: Context): KissingerStorage {
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            return KissingerStorage(prefs)
        }
    }
}
