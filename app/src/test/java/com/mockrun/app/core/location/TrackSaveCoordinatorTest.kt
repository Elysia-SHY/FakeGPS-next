package com.mockrun.app.core.location

import org.junit.Assert.*
import org.junit.Test

class TrackSaveCoordinatorTest {
    @Test fun duplicateStopWaitsForTheSaveAndUsesLatestCommandId() {
        val saves = TrackSaveCoordinator()
        saves.onCommand(1)
        saves.begin()
        saves.onCommand(2)
        assertNull(saves.stopIdIfIdle(recording = false))
        saves.complete()
        assertEquals(2, saves.stopIdIfIdle(recording = false))
    }

    @Test fun completingAnOldSaveCannotStopANewSessionOrAnotherSave() {
        val saves = TrackSaveCoordinator()
        saves.onCommand(7)
        saves.begin()
        saves.onCommand(8)
        saves.complete()
        assertNull(saves.stopIdIfIdle(recording = true))
        saves.begin()
        saves.begin()
        saves.complete()
        assertNull(saves.stopIdIfIdle(recording = false))
        saves.complete()
        assertEquals(8, saves.stopIdIfIdle(recording = false))
    }
}
