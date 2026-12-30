package dev.rostekus.yuvomi

import dev.rostekus.yuvomi.data.net.ApiClient
import dev.rostekus.yuvomi.data.net.CalendarResponseDto
import dev.rostekus.yuvomi.data.net.MealsResponseDto
import dev.rostekus.yuvomi.data.net.NotesResponseDto
import dev.rostekus.yuvomi.data.net.RecipesResponseDto
import dev.rostekus.yuvomi.data.net.ShoppingItemsResponseDto
import dev.rostekus.yuvomi.data.net.ShoppingListsResponseDto
import dev.rostekus.yuvomi.data.net.TaskDetailResponseDto
import dev.rostekus.yuvomi.data.net.TaskListResponseDto
import dev.rostekus.yuvomi.data.net.TaskOptionsResponseDto
import dev.rostekus.yuvomi.data.repo.ShoppingRepository
import dev.rostekus.yuvomi.data.repo.TaskRepository
import dev.rostekus.yuvomi.data.store.JsonCache
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files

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
    fun `offline falls back to json cache for shopping and tasks`() = runTest {
        val tempDir = Files.createTempDirectory("yuvomi_cache_test").toFile()
        try {
            val server = MockWebServer()
            server.start()
            val origin = "http://${server.hostName}:${server.port}"

            server.enqueue(
                MockResponse(
                    code = 200,
                    body = """{"data":[{"id":1,"name":"Weekly","item_total":3,"item_checked":1,"accepts_new_items":1}]}"""
                )
            )
            server.enqueue(
                MockResponse(
                    code = 200,
                    body = """{"data":[{"id":9,"title":"Buy soap","priority":"none","status":"open","subtask_total":0,"subtask_done":0,"subtasks":[]}]}"""
                )
            )

            val apiClient = ApiClient(
                originProvider = { origin },
                headersProvider = { emptyList() },
                tokenProvider = { "token" },
                onUnauthorized = {}
            )
            val cache = JsonCache(tempDir)
            val shoppingRepo = ShoppingRepository(apiClient, cache)
            val taskRepo = TaskRepository(apiClient, cache)

            val onlineShopping = shoppingRepo.refreshLists().getOrThrow()
            assertEquals(false, onlineShopping.isOffline)
            assertEquals("Weekly", onlineShopping.data.first().name)

            val onlineTasks = taskRepo.refreshTasks(null, listOf("open", "in_progress")).getOrThrow()
            assertEquals(false, onlineTasks.isOffline)
            assertEquals("Buy soap", onlineTasks.data.first().title)

            // Shut down server to simulate offline
            server.close()

            val offlineShopping = shoppingRepo.refreshLists().getOrThrow()
            assertTrue(offlineShopping.isOffline)
            assertEquals("Weekly", offlineShopping.data.first().name)

            val offlineTasks = taskRepo.refreshTasks(null, listOf("open", "in_progress")).getOrThrow()
            assertTrue(offlineTasks.isOffline)
            assertEquals("Buy soap", offlineTasks.data.first().title)
        } finally {
            tempDir.deleteRecursively()
        }
    }
}
