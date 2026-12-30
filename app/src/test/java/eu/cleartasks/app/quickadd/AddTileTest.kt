package eu.cleartasks.app.quickadd

import android.app.StatusBarManager
import org.junit.Assert.assertEquals
import org.junit.Test

class AddTileTest {
    @Test
    fun `the system says whether the tile is there now`() {
        assertEquals(TileAnswer.ADDED, tileAnswer(StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED))
        assertEquals(TileAnswer.ALREADY_THERE, tileAnswer(StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED))
        assertEquals(TileAnswer.NOT_ADDED, tileAnswer(StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_NOT_ADDED))
    }

    @Test
    fun `an error and anything unknown mean that it was not added`() {
        assertEquals(TileAnswer.NOT_ADDED, tileAnswer(StatusBarManager.TILE_ADD_REQUEST_ERROR_APP_NOT_IN_FOREGROUND))
        assertEquals(TileAnswer.NOT_ADDED, tileAnswer(-1))
    }
}
