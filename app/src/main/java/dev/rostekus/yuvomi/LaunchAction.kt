package dev.rostekus.yuvomi

import kotlinx.coroutines.flow.MutableStateFlow

/** Action requested by a launcher shortcut / widget / quick tile, consumed by the screen that handles it. */
object LaunchAction {
    val pending = MutableStateFlow<String?>(null)
    const val NEW_TASK = "new_task"
    const val NEW_SHOPPING_ITEM = "new_shopping"
    const val OPEN_SEARCH = "search"
    const val OPEN_CALENDAR = "calendar"
    const val OPEN_TASKS = "tasks"
    const val OPEN_SHOPPING = "shopping"
    const val EXTRA = "yuvomi_action"
}
