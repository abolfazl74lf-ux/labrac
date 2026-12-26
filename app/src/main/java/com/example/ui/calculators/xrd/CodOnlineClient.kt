package com.example.ui.calculators.xrd

import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.roundToInt

data class CodSearchCandidate(
    val codId: String,
    val formula: String,
    val name: String,
    val spaceGroup: String,
    val a: Double?,
    val b: Double?,
    val c: Double?
)

/**
 * Free, zero-API-key client for the Crystallography Open Database (COD) REST API.
 * Queries JSON metadata, deduplicates identical space-group + cell-parameter duplicates,
 * and downloads/simulates CIF powder patterns with bounded concurrency (4 at a time).
 */
object CodOnlineClient {
    private const val BASE_URL = "https://www.crystallography.net/cod"
    private const val TIMEOUT_MS = 12_000
    private const val MAX_CONCURRENT_CIFS = 4

    fun buildSearchUrl(
        includedElements: List<String>,
        strictElementsOnly: Boolean,
        textQuery: String,
        formulaQuery: String
    ): String {
        val params = mutableListOf("format=json")
        includedElements.forEachIndexed { idx, el ->
            val enc = URLEncoder.encode(el.trim(), "UTF-8")
            params += "el${idx + 1}=$enc"
        }
        if (strictElementsOnly && includedElements.isNotEmpty()) {
            params += "strictmax=${includedElements.size}"
        }
        val cleanText = textQuery.trim()
        if (cleanText.isNotEmpty()) {
            params += "text=${URLEncoder.encode(cleanText, "UTF-8")}"
        }
        val cleanFormula = formulaQuery.trim()
        if (cleanFormula.isNotEmpty()) {
            params += "formula=${URLEncoder.encode(cleanFormula, "UTF-8")}"
        }
        return "$BASE_URL/result?${params.joinToString("&")}"
    }

    suspend fun searchDistinctCandidates(
        includedElements: List<String>,
        strictElementsOnly: Boolean,
        textQuery: String,
        formulaQuery: String
    ): Result<List<CodSearchCandidate>> = withContext(Dispatchers.IO) {
        runCatching {
            val urlStr = buildSearchUrl(includedElements, strictElementsOnly, textQuery, formulaQuery)
            val body = httpGet(urlStr)
            parseAndDeduplicateResults(body)
        }
    }

    fun parseAndDeduplicateResults(jsonBody: String): List<CodSearchCandidate> {
        val trimmed = jsonBody.trim()
        if (trimmed.isEmpty() || trimmed == "[]") return emptyList()
        val arr = JsonParser.parseString(trimmed).asJsonArray
        val seenKeys = mutableSetOf<String>()
        val out = mutableListOf<CodSearchCandidate>()

        for (el in arr) {
            if (!el.isJsonObject) continue
            val obj = el.asJsonObject
            val codId = obj.get("file")?.takeUnless { it.isJsonNull }?.asString?.trim() ?: continue
            if (codId.isEmpty()) continue
            val formula = obj.get("formula")?.takeUnless { it.isJsonNull }?.asString
                ?.replace("-", "")?.trim().orEmpty()
            val mineral = obj.get("mineral")?.takeUnless { it.isJsonNull }?.asString?.trim().orEmpty()
            val chemName = obj.get("chemname")?.takeUnless { it.isJsonNull }?.asString?.trim().orEmpty()
            val sg = obj.get("sg")?.takeUnless { it.isJsonNull }?.asString?.trim().orEmpty().ifEmpty { "—" }
            val a = obj.get("a")?.takeUnless { it.isJsonNull }?.asString?.let { CifPowderSimulator.parseCifDouble(it) }
            val b = obj.get("b")?.takeUnless { it.isJsonNull }?.asString?.let { CifPowderSimulator.parseCifDouble(it) }
            val c = obj.get("c")?.takeUnless { it.isJsonNull }?.asString?.let { CifPowderSimulator.parseCifDouble(it) }

            // Deduplicate identical space-group + rounded cell parameters, keeping distinct polymorphs
            val dedupKey = "${sg.replace(" ", "").lowercase()}|" +
                "${a?.let { (it * 10).roundToInt() } ?: 0}|" +
                "${b?.let { (it * 10).roundToInt() } ?: 0}|" +
                "${c?.let { (it * 10).roundToInt() } ?: 0}"
            if (!seenKeys.add(dedupKey)) continue

            val displayName = when {
                mineral.isNotEmpty() -> mineral
                chemName.isNotEmpty() -> chemName
                formula.isNotEmpty() -> formula
                else -> "COD #$codId"
            }
            out += CodSearchCandidate(
                codId = codId,
                formula = formula.ifEmpty { displayName },
                name = displayName,
                spaceGroup = sg,
                a = a,
                b = b,
                c = c
            )
        }
        return out
    }

    suspend fun fetchAndSimulateBatch(
        candidates: List<CodSearchCandidate>,
        wavelengthA: Double,
        twoThetaMin: Double,
        twoThetaMax: Double,
        onProgress: (completed: Int, total: Int) -> Unit
    ): List<XrdReferencePhase> = coroutineScope {
        val semaphore = Semaphore(MAX_CONCURRENT_CIFS)
        val completed = AtomicInteger(0)
        val total = candidates.size
        candidates.map { cand ->
            async(Dispatchers.IO) {
                semaphore.withPermit {
                    val phase = runCatching {
                        val cif = httpGet("$BASE_URL/${cand.codId}.cif")
                        val parsed = CifPowderSimulator.parseCif(cif) ?: return@runCatching null
                        CifPowderSimulator.simulatePowderPhase(
                            structure = parsed,
                            id = "COD-${cand.codId}",
                            name = cand.name,
                            formula = cand.formula,
                            source = "COD #${cand.codId}",
                            wavelengthA = wavelengthA,
                            twoThetaMin = twoThetaMin.coerceAtMost(10.0),
                            twoThetaMax = twoThetaMax.coerceAtLeast(80.0)
                        )
                    }.getOrNull()
                    onProgress(completed.incrementAndGet(), total)
                    phase
                }
            }
        }.awaitAll().filterNotNull()
    }

    private fun httpGet(urlString: String): String {
        val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = TIMEOUT_MS
            readTimeout = TIMEOUT_MS
            setRequestProperty("User-Agent", "LabRAC-XRD/1.0")
            setRequestProperty("Accept", "application/json, text/plain, */*")
        }
        try {
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (code !in 200..299) {
                throw IllegalStateException("COD server returned HTTP $code")
            }
            return text
        } finally {
            conn.disconnect()
        }
    }
}
