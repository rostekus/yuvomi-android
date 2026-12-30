package dev.rostekus.yuvomi

import dev.rostekus.yuvomi.data.db.key
import dev.rostekus.yuvomi.data.db.lastDay
import dev.rostekus.yuvomi.data.db.likeEscape
import dev.rostekus.yuvomi.data.db.toDto
import dev.rostekus.yuvomi.data.db.toRow
import dev.rostekus.yuvomi.data.net.CalendarEventDto
import dev.rostekus.yuvomi.data.net.ShoppingItemDto
import dev.rostekus.yuvomi.data.net.CalendarResponseDto
import dev.rostekus.yuvomi.data.net.MealsResponseDto
import dev.rostekus.yuvomi.data.net.NotesResponseDto
import dev.rostekus.yuvomi.data.net.RecipesResponseDto
import dev.rostekus.yuvomi.data.net.ShoppingItemsResponseDto
import dev.rostekus.yuvomi.data.net.ShoppingListsResponseDto
import dev.rostekus.yuvomi.data.net.TaskDetailResponseDto
import dev.rostekus.yuvomi.data.net.TaskListResponseDto
import dev.rostekus.yuvomi.data.net.TaskOptionsResponseDto
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DtoAndCacheTest {

    private val json = Json { ignoreUnknownKeys = true; explicitNulls = false }

    @Test
    fun `new family module DTOs tolerate unknown fields`() {
        val dashboard = json.decodeFromString<dev.rostekus.yuvomi.data.net.DashboardResponseDto>("""{"openTaskCount":3,"urgentTasks":[],"todayMeals":[],"server_new":true}""")
        assertEquals(3, dashboard.openTaskCount)
        val notes = json.decodeFromString<NotesResponseDto>("""{"data":[{"id":1,"content":"Hello","color":"#eeeeee","pinned":0,"categories":[],"new_field":1}]}""")
        assertEquals("Hello", notes.data.single().content)
        val calendar = json.decodeFromString<CalendarResponseDto>("""{"data":[{"id":1,"title":"Dentist","start_datetime":"2026-01-01","new_field":true}],"from":"2026-01-01","to":"2026-01-31"}""")
        assertEquals("Dentist", calendar.data.single().title)
        val meals = json.decodeFromString<MealsResponseDto>("""{"data":[{"id":1,"date":"2026-01-01","meal_type":"dinner","title":"Soup","ingredients":[]}]}""")
        assertEquals("Soup", meals.data.single().title)
        val recipes = json.decodeFromString<RecipesResponseDto>("""{"data":[{"id":1,"title":"Bread","ingredients":[],"meal_types":[],"source":"native"}]}""")
        assertEquals("Bread", recipes.data.single().title)
    }

    @Test
    fun `shopping and task DTOs parse with unknown fields`() {
        val listsJson = """
            {
              "data": [
                {
                  "id": 1,
                  "name": "Groceries",
                  "item_total": 5,
                  "item_checked": 2,
                  "accepts_new_items": 1,
                  "future_server_field": "ignored"
                }
              ]
            }
        """.trimIndent()
        val lists = json.decodeFromString<ShoppingListsResponseDto>(listsJson)
        assertEquals(1, lists.data.size)
        assertEquals("Groceries", lists.data[0].name)

        val itemsJson = """
            {
              "data": [
                {
                  "id": 10,
                  "list_id": 1,
                  "name": "Milk",
                  "quantity": "2L",
                  "category": "Dairy",
                  "is_checked": 0,
                  "tags": [],
                  "extra_nested": {"a": 1}
                }
              ],
              "categories": [{"id": 3, "name": "Dairy", "icon": "milk", "sort_order": 1}],
              "version": 42
            }
        """.trimIndent()
        val items = json.decodeFromString<ShoppingItemsResponseDto>(itemsJson)
        assertEquals(1, items.data.size)
        assertEquals("Milk", items.data[0].name)
        assertEquals(42, items.version)

        val tasksJson = """
            {
              "data": [
                {
                  "id": 7,
                  "title": "Take out trash",
                  "priority": "high",
                  "status": "open",
                  "subtask_total": 2,
                  "subtask_done": 1,
                  "subtasks": [{"id": 8, "title": "Kitchen", "status": "done"}],
                  "unknown_field": true
                }
              ]
            }
        """.trimIndent()
        val tasks = json.decodeFromString<TaskListResponseDto>(tasksJson)
        assertEquals(1, tasks.data.size)
        assertEquals("Take out trash", tasks.data[0].title)
        assertEquals(1, tasks.data[0].subtasks.size)

        val detailJson = """
            {
              "data": {
                "id": 7,
                "title": "Take out trash",
                "description": "Before 8am",
                "category": "household",
                "priority": "high",
                "status": "open",
                "tags": ["weekly"],
                "subtasks": [],
                "documents": null,
                "new_field": 123
              }
            }
        """.trimIndent()
        val detail = json.decodeFromString<TaskDetailResponseDto>(detailJson)
        assertEquals("Before 8am", detail.data.description)

        val optionsJson = """
            {
              "users": [{"id": 1, "display_name": "Alex", "avatar_color": "#000000", "sort_order": 0}],
              "priorities": ["none", "low", "medium", "high", "urgent"],
              "statuses": ["open", "in_progress", "done"],
              "categories": [{"key": "misc", "name": null, "label_key": "cat.misc", "sort_order": 0}],
              "default_points": 5,
              "extra": "ignored"
            }
        """.trimIndent()
        val options = json.decodeFromString<TaskOptionsResponseDto>(optionsJson)
        assertEquals(1, options.users.size)
        assertEquals(5, options.defaultPoints)
    }

    @Test
    fun `task rows keep the full payload and filter columns`() {
        val dto = json.decodeFromString<TaskListResponseDto>(
            """{"data":[{"id":9,"title":"Buy soap","description":"lavender","priority":"high","status":"in_progress","assigned_to":4,"due_date":"2026-12-31","subtask_total":2,"subtask_done":1,"subtasks":[]}]}"""
        ).data.first()
        val row = dto.toRow(3)
        assertEquals(9, row.id)
        assertEquals("in_progress", row.status)
        assertEquals(4, row.assignedTo)
        assertEquals(3, row.position)
        val back = row.toDto()
        assertEquals(dto, back)
        assertEquals("high", back.priority)
        assertEquals(2, back.subtaskTotal)
    }

    @Test
    fun `shopping rows round trip`() {
        val list = json.decodeFromString<ShoppingListsResponseDto>(
            """{"data":[{"id":1,"name":"Weekly","item_total":3,"item_checked":1,"accepts_new_items":1}]}"""
        ).data.first()
        assertEquals(list, list.toRow(0).toDto())
        val item = ShoppingItemDto(id = 5, listId = 1, name = "Milk", quantity = "2", category = "Dairy", isChecked = 1)
        val row = item.toRow(7)
        assertEquals(1, row.listId)
        assertEquals(item, row.toDto())
    }

    @Test
    fun `event rows cover multi day events but not exclusive end dates`() {
        fun event(start: String, end: String?, allDay: Boolean) =
            CalendarEventDto(id = 1, title = "Trip", startDateTime = start, endDateTime = end, allDay = allDay)
        // timed event on one day
        assertEquals("2026-12-30", event("2026-12-30T09:00", "2026-12-30T10:00", false).lastDay())
        // all-day event with an exclusive end date: Dec 24 to Dec 26 covers 24 and 25
        assertEquals("2026-12-25", event("2026-12-24", "2026-12-26", true).lastDay())
        // timed event that ends exactly at midnight does not spill onto the next day
        assertEquals("2026-12-30", event("2026-12-30T22:00", "2026-12-31T00:00", false).lastDay())
        // no end date
        assertEquals("2026-12-30", event("2026-12-30", null, true).lastDay())
        // recurring instances of one series get different keys
        val a = event("2026-12-30", null, true).copy(recurrenceId = "2026-12-30")
        val b = event("2027-01-06", null, true).copy(recurrenceId = "2027-01-06")
        assertTrue(a.key() != b.key())
    }

    @Test
    fun `search input is escaped so wildcards match literally`() {
        assertEquals("100\\%", likeEscape("100%"))
        assertEquals("a\\_b", likeEscape("a_b"))
        assertEquals("c:\\\\dir", likeEscape("c:\\dir"))
    }
}
