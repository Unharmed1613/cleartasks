package eu.cleartasks.app.quickadd

import android.app.StatusBarManager
import android.content.ComponentName
import android.content.Context
import android.graphics.drawable.Icon
import android.os.Build
import eu.cleartasks.app.R

enum class TileAnswer { ADDED, ALREADY_THERE, NOT_ADDED }

/** What the system answered; an error, or anything unknown, means that the tile was not added. */
fun tileAnswer(result: Int): TileAnswer = when (result) {
    StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED -> TileAnswer.ADDED
    StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED -> TileAnswer.ALREADY_THERE
    else -> TileAnswer.NOT_ADDED
}

/** Asks the user whether [QuickAddTile] is to be among their quick settings. */
fun interface TileRequest {
    fun ask(onAnswer: (TileAnswer) -> Unit)
}

/** Null below Android 13, where there is no such question. */
fun systemTileRequest(context: Context): TileRequest? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return null
    val statusBar = context.getSystemService(StatusBarManager::class.java) ?: return null
    return TileRequest { onAnswer ->
        statusBar.requestAddTileService(
            ComponentName(context, QuickAddTile::class.java),
            context.getString(R.string.add_task),
            Icon.createWithResource(context, R.drawable.ic_add),
            context.mainExecutor,
        ) { onAnswer(tileAnswer(it)) }
    }
}
