package dev.rostekus.yuvomi.data.db

import dev.rostekus.yuvomi.data.net.CalendarEventDto
import dev.rostekus.yuvomi.data.net.NoteDto
import dev.rostekus.yuvomi.data.net.RecipeDto
import dev.rostekus.yuvomi.data.net.ShoppingItemDto
import dev.rostekus.yuvomi.data.net.ShoppingListSummaryDto
import dev.rostekus.yuvomi.data.net.TaskListItemDto
import kotlinx.serialization.json.Json
import java.time.LocalDate

private val codec = Json { ignoreUnknownKeys = true; explicitNulls = false; encodeDefaults = true }

fun TaskListItemDto.toRow(position: Int) = TaskRow(id, title, description, status, assignedTo, dueDate, position, codec.encodeToString(TaskListItemDto.serializer(), this))
fun TaskRow.toDto(): TaskListItemDto = codec.decodeFromString(TaskListItemDto.serializer(), json)

fun ShoppingListSummaryDto.toRow(position: Int) = ShoppingListRow(id, name, position, codec.encodeToString(ShoppingListSummaryDto.serializer(), this))
fun ShoppingListRow.toDto(): ShoppingListSummaryDto = codec.decodeFromString(ShoppingListSummaryDto.serializer(), json)

fun ShoppingItemDto.toRow(position: Int) = ShoppingItemRow(id, listId, name, notes, position, codec.encodeToString(ShoppingItemDto.serializer(), this))
fun ShoppingItemRow.toDto(): ShoppingItemDto = codec.decodeFromString(ShoppingItemDto.serializer(), json)

fun NoteDto.toRow(position: Int) = NoteRow(id, title, content, position, codec.encodeToString(NoteDto.serializer(), this))
fun NoteRow.toDto(): NoteDto = codec.decodeFromString(NoteDto.serializer(), json)

fun RecipeDto.toRow(position: Int) = RecipeRow(id, title, ingredients.joinToString(" ") { it.name }, position, codec.encodeToString(RecipeDto.serializer(), this))
fun RecipeRow.toDto(): RecipeDto = codec.decodeFromString(RecipeDto.serializer(), json)

fun CalendarEventDto.firstDay(): String = startDateTime.take(10)

/** Last calendar day an event covers. Exclusive all-day / midnight end dates do not spill onto the next day. */
fun CalendarEventDto.lastDay(): String {
    val start = runCatching { LocalDate.parse(startDateTime.take(10)) }.getOrNull() ?: return startDateTime.take(10)
    val end = endDateTime?.take(10)?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: return start.toString()
    val exclusive = end.isAfter(start) && (allDay || endDateTime?.substringAfter('T', "")?.startsWith("00:00") == true)
    val last = if (exclusive) end.minusDays(1) else end
    return maxOf(start, last).toString()
}

fun CalendarEventDto.key() = "${id}_${recurrenceId.orEmpty()}"
fun CalendarEventDto.toRow() = EventRow(key(), title, location, description, firstDay(), lastDay(), codec.encodeToString(CalendarEventDto.serializer(), this))
fun EventRow.toDto(): CalendarEventDto = codec.decodeFromString(CalendarEventDto.serializer(), json)
