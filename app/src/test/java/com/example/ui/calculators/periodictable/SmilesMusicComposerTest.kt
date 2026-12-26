package com.example.ui.calculators.periodictable

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class SmilesMusicComposerTest {

    private val elementBySymbol = PeriodicTableViewModel.elementDatabase.associateBy { it.symbol }

    private fun buildScalePitches(scale: MusicalScale, minMidi: Int = 55, maxMidi: Int = 76): List<Int> =
        (minMidi..maxMidi).filter { (it % 12) in scale.semitoneOffsets }

    @Test
    fun caffeinePlaysAtCalmTempoAroundElevenToFourteenSeconds() {
        val caffeine = "CN1C=NC2=C1C(=O)N(C(=O)N2C)C"
        for (scale in MusicalScale.entries) {
            val score = SmilesMusicComposer.compose(caffeine, scale, elementBySymbol)
            assertTrue("Score should not be empty", score.isNotEmpty())
            val totalMs = score.sumOf { it.durationMs }
            assertTrue(
                "Caffeine in $scale should take 10.5s..14.5s (actual ${totalMs}ms)",
                totalMs in 10_500L..14_500L
            )
        }
    }

    @Test
    fun melodyStaysWithinWarmRegisterAndMovesSmoothlyWithoutOctaveLeaps() {
        val presets = listOf(
            "O",
            "[Na+][Cl-]",
            "C(C1C(C(C(O1)O)O)O)O",
            "CN1C=NC2=C1C(=O)N(C(=O)N2C)C",
            "CC(=O)OC1=CC=CC=C1C(=O)O",
            "c1ccccc1"
        )
        for (scale in MusicalScale.entries) {
            val scalePitches = buildScalePitches(scale)
            for (smiles in presets) {
                val score = SmilesMusicComposer.compose(smiles, scale, elementBySymbol)
                val nonRestNotes = score.filter { !it.isRest }
                assertTrue(nonRestNotes.isNotEmpty())

                // Every melody note must sit inside warm register G3 (55) .. E5 (76)
                for (ev in nonRestNotes) {
                    for (midi in ev.melodyNotes) {
                        assertTrue(
                            "Melody pitch $midi out of G3..E5 in $smiles ($scale)",
                            midi in 55..76
                        )
                    }
                    assertTrue(
                        "Melody velocity ${ev.velocity} out of gentle range",
                        ev.velocity in 0.70f..0.85f
                    )
                }

                // All non-final melody steps (except Cadence I chord) move by <= 2 scale degrees
                val melodicLine = nonRestNotes.dropLast(1)
                for (i in 1 until melodicLine.size) {
                    val prevMidi = melodicLine[i - 1].melodyNotes.first()
                    val currMidi = melodicLine[i].melodyNotes.first()
                    val prevIdx = scalePitches.indexOf(prevMidi)
                    val currIdx = scalePitches.indexOf(currMidi)
                    assertTrue("Pitch $prevMidi should be in scale $scale", prevIdx >= 0)
                    assertTrue("Pitch $currMidi should be in scale $scale", currIdx >= 0)
                    val degreeJump = abs(currIdx - prevIdx)
                    assertTrue(
                        "Consecutive melody leap too large in $smiles ($scale): $prevMidi -> $currMidi ($degreeJump steps)",
                        degreeJump in 1..2
                    )
                    assertTrue(
                        "Consecutive notes jumped >= octave in $smiles ($scale): $prevMidi -> $currMidi",
                        abs(currMidi - prevMidi) < 12
                    )
                }
            }
        }
    }

    @Test
    fun harmonyIsSparseSingleBassOnBeatOneAndRolledDyadsOnlyOnProminentBonds() {
        val aspirin = "CC(=O)OC1=CC=CC=C1C(=O)O"
        val score = SmilesMusicComposer.compose(aspirin, MusicalScale.MAJOR, elementBySymbol)
        val nonFinalNotes = score.filter { !it.isRest }.dropLast(1)

        var beatIndex = 0
        for (ev in nonFinalNotes) {
            if (beatIndex % 4 == 0) {
                assertEquals("Beat 1 of phrase should have single bass root", 1, ev.accompanimentNotes.size)
                assertTrue(
                    "Bass root ${ev.accompanimentNotes[0]} must be in C3..A3 (48..57)",
                    ev.accompanimentNotes[0] in 48..57
                )
                assertTrue(
                    "Bass velocity ${ev.accompanimentVelocity} should be soft (0.28..0.36)",
                    ev.accompanimentVelocity in 0.28f..0.36f
                )
            } else {
                assertTrue("Non-downbeats should have no bass notes", ev.accompanimentNotes.isEmpty())
            }

            if (ev.isChordEvent) {
                assertEquals("Prominent double/triple bond should use 2-note dyad", 2, ev.melodyNotes.size)
                assertTrue("Dyad strumSpreadMs should be 35..45ms", ev.strumSpreadMs in 35L..45L)
            } else {
                assertEquals("Standard melody event should be single clean note", 1, ev.melodyNotes.size)
                assertEquals(0L, ev.strumSpreadMs)
            }
            beatIndex++
        }
    }

    @Test
    fun phraseBreathsAndFinalRitardandoAndRolledTonicCadenceAreApplied() {
        val caffeine = "CN1C=NC2=C1C(=O)N(C(=O)N2C)C"
        val score = SmilesMusicComposer.compose(caffeine, MusicalScale.PENTATONIC, elementBySymbol)

        val rests = score.filter { it.isRest }
        assertTrue("Caffeine should include phrase & branch breath rests", rests.size >= 4)
        for (rest in rests) {
            assertTrue("Breath rest ${rest.durationMs}ms should be 180..260ms", rest.durationMs in 180L..260L)
        }

        val cadence = score.last()
        assertFalse(cadence.isRest)
        assertEquals("Cadence I", cadence.label)
        assertEquals("Final cadence chord should be root(C4=60)->5th(G4=67)->3rd(E4=64)", listOf(60, 67, 64), cadence.melodyNotes)
        assertEquals(45L, cadence.strumSpreadMs)
        assertTrue("Final tonic chord should ring >= 1000ms", cadence.durationMs >= 1000L)
        assertEquals(listOf(48), cadence.accompanimentNotes)

        // Last 3 non-rest notes before Cadence I must be stretched (ritardando)
        val preCadenceNotes = score.dropLast(1).filter { !it.isRest }.takeLast(3)
        assertEquals(3, preCadenceNotes.size)
        assertTrue("Last note should have substantial ritardando", preCadenceNotes[2].durationMs >= 650L)
    }

    @Test
    fun recordedTapHelpersPreserveExactNotesClampedTimingAndBackspaceSync() {
        // First tap has 0ms gap; subsequent taps clamp cleanly into 140..1100ms
        assertEquals(0L, clampRecordedTapGapMs(elapsedMs = 5000L, hasPreviousTap = false))
        assertEquals(140L, clampRecordedTapGapMs(elapsedMs = 45L, hasPreviousTap = true))
        assertEquals(420L, clampRecordedTapGapMs(elapsedMs = 420L, hasPreviousTap = true))
        assertEquals(1100L, clampRecordedTapGapMs(elapsedMs = 3400L, hasPreviousTap = true))

        // Exact MIDI pitch is preserved when scale hasn't changed, and adapts when switched
        val pd = elementBySymbol.getValue("Pd")
        val pentMidi = ElementPitchMapper.getMidiNote(pd, MusicalScale.PENTATONIC)
        val majorMidi = ElementPitchMapper.getMidiNote(pd, MusicalScale.MAJOR)
        val tap = RecordedElementTap(
            symbol = "Pd",
            midiNote = pentMidi,
            frequencyHz = ElementPitchMapper.midiToFrequencyHz(pentMidi).toFloat(),
            gapBeforeMs = 0L,
            recordedScale = MusicalScale.PENTATONIC
        )
        assertEquals(pentMidi, resolveRecordedTapMidi(tap, MusicalScale.PENTATONIC, pd))
        assertEquals(majorMidi, resolveRecordedTapMidi(tap, MusicalScale.MAJOR, pd))

        // Backspace removes two-letter & one-letter symbols accurately
        assertEquals("PdRh", removeLastElementFromFormula("PdRhW", "W"))
        assertEquals("Pd", removeLastElementFromFormula("PdRh", "Rh"))
        assertEquals("Pd", removeLastElementFromFormula("PdRh", null))
        assertEquals("", removeLastElementFromFormula("P", null))
    }
}
