package com.music.kinaavi.ui.replay.year

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class ReplaySeasonGateTest {

    @Test
    fun `yearly replay button appears strictly from Jan 1 through Jan 3`() {
        assertNull(ReplayYear.yearShown(LocalDate.of(2026, 6, 15)))
        assertNull(ReplayYear.yearShown(LocalDate.of(2026, 12, 30)))
        // Owner decision: no December-31 early reveal — unlock is Jan 1 00:00.
        assertNull(ReplayYear.yearShown(LocalDate.of(2026, 12, 31)))
        assertEquals(2026, ReplayYear.yearShown(LocalDate.of(2027, 1, 1)))
        assertEquals(2026, ReplayYear.yearShown(LocalDate.of(2027, 1, 3)))
        assertNull(ReplayYear.yearShown(LocalDate.of(2027, 1, 4)))
        assertNull(ReplayYear.yearShown(LocalDate.of(2027, 1, 8)))
    }

    @Test
    fun `monthly replay card appears only during month-end window`() {
        assertFalse(ReplayYear.isMonthlyReplayWindow(LocalDate.of(2026, 2, 14)))
        assertTrue(ReplayYear.isMonthlyReplayWindow(LocalDate.of(2026, 2, 26)))
        assertTrue(ReplayYear.isMonthlyReplayWindow(LocalDate.of(2026, 2, 28)))
        assertFalse(ReplayYear.isMonthlyReplayWindow(LocalDate.of(2026, 12, 28)))
        assertTrue(ReplayYear.isMonthlyReplayWindow(LocalDate.of(2026, 12, 29)))
        assertTrue(ReplayYear.isMonthlyReplayWindow(LocalDate.of(2026, 12, 31)))
    }
}
