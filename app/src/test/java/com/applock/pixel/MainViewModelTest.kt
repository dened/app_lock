package com.applock.pixel

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MainViewModelTest {

    @Test
    fun `parent unlock is kept in memory until the app really leaves foreground`() {
        val viewModel = MainViewModel()

        assertFalse(viewModel.parentUnlocked)
        viewModel.onUnlocked()
        assertTrue(viewModel.parentUnlocked)

        viewModel.onAppLeftForeground()
        assertFalse(viewModel.parentUnlocked)
    }
}
