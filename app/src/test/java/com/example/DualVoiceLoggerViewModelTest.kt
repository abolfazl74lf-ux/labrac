package com.example

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.example.ui.audiologger.DualVoiceLoggerViewModel
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class DualVoiceLoggerViewModelTest {

    @Test
    fun testUpdateCurrentSessionTitleEmitsToStateFlowAndPersistsOnSave() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val viewModel = DualVoiceLoggerViewModel(app)

        viewModel.startNewSession("Voice Log Session 1")
        assertEquals("Voice Log Session 1", viewModel.currentSession.value?.title)

        val observedTitles = mutableListOf<String?>()
        val job = launch {
            viewModel.currentSession.take(4).collect { session ->
                observedTitles.add(session?.title)
            }
        }

        // Wait briefly for initial collection
        kotlinx.coroutines.yield()

        viewModel.updateCurrentSessionTitle("")
        kotlinx.coroutines.yield()
        viewModel.updateCurrentSessionTitle("Titration")
        kotlinx.coroutines.yield()
        viewModel.updateCurrentSessionTitle("Titration Run 4")
        kotlinx.coroutines.yield()
        job.cancel()

        assertEquals("Titration Run 4", viewModel.currentSession.value?.title)
        assertEquals(
            listOf("Voice Log Session 1", "", "Titration", "Titration Run 4"),
            observedTitles
        )

        val saved = viewModel.saveCurrentSession(viewModel.currentSession.value!!.title)
        assertNotNull(saved)
        assertEquals("Titration Run 4", saved!!.title)
        assertEquals("Titration Run 4", viewModel.savedSessions.value.first().title)

        // Verify persistence across ViewModel recreation
        val reloadedVm = DualVoiceLoggerViewModel(app)
        assertEquals("Titration Run 4", reloadedVm.savedSessions.value.first().title)
    }
}
