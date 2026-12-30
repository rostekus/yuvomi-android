package dev.rostekus.yuvomi.data.net

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class VersionResponseDto(
    val product: String = "",
    @SerialName("client_api") val clientApi: Int = 0,
    @SerialName("app_name") val appName: String = "Yuvomi",
    @SerialName("setup_required") val setupRequired: Boolean = false,
    @SerialName("password_reset_enabled") val passwordResetEnabled: Boolean = false,
    val version: String? = null
)

@Serializable
data class LoginRequestDto(
    val username: String,
    val password: String
)

@Serializable
data class UserDto(
    val id: Int,
    val username: String,
    @SerialName("display_name") val displayName: String,
    val role: String = "member"
)

@Serializable
data class LoginResponseDto(
    val user: UserDto? = null,
    val csrfToken: String? = null,
    val twoFactorRequired: Boolean? = null
)

@Serializable
data class DeviceCreateRequestDto(
    val name: String,
    val platform: String,
    @SerialName("device_id") val deviceId: String
)

@Serializable
data class SignedInDeviceDto(
    val id: Int,
    val name: String,
    val platform: String,
    @SerialName("created_at") val createdAt: String,
    val current: Boolean = true
)

@Serializable
data class DeviceCreateResponseDto(
    val data: SignedInDeviceDto,
    val credential: String
)

// Shopping DTOs

@Serializable
data class ShoppingListSummaryDto(
    val id: Int,
    val name: String,
    @SerialName("item_total") val itemTotal: Int = 0,
    @SerialName("item_checked") val itemChecked: Int = 0,
    @SerialName("accepts_new_items") val acceptsNewItems: Int = 1,
    @SerialName("updated_at") val updatedAt: String = ""
)

@Serializable
data class ShoppingListsResponseDto(
    val data: List<ShoppingListSummaryDto>
)

@Serializable
data class ShoppingCategoryDto(
    val id: Int,
    val name: String,
    val icon: String = "tag",
    @SerialName("sort_order") val sortOrder: Int = 0
)

@Serializable
data class ShoppingItemDto(
    val id: Int,
    @SerialName("list_id") val listId: Int,
    val name: String,
    val quantity: String? = null,
    val category: String = "",
    @SerialName("is_checked") val isChecked: Int = 0,
    val notes: String? = null,
    @SerialName("sort_order") val sortOrder: Int = 0,
    @SerialName("updated_at") val updatedAt: String = ""
)

@Serializable
data class ShoppingItemsResponseDto(
    val data: List<ShoppingItemDto>,
    val list: ShoppingListSummaryDto? = null,
    val categories: List<ShoppingCategoryDto> = emptyList(),
    val version: Int = 0
)

@Serializable
data class ShoppingItemCreateRequestDto(
    val name: String,
    val quantity: String? = null,
    val category: String? = null
)

@Serializable
data class ShoppingItemUpdateRequestDto(
    @SerialName("is_checked") val isChecked: Int? = null,
    val name: String? = null,
    val quantity: String? = null
)

@Serializable
data class ShoppingItemResponseDto(
    val data: ShoppingItemDto
)

// Task DTOs

@Serializable
data class TaskSubtaskSummaryDto(
    val id: Int,
    val title: String,
    val status: String
)

@Serializable
data class TaskUserDto(
    val id: Int,
    @SerialName("display_name") val displayName: String,
    @SerialName("avatar_color") val avatarColor: String = "#607D8B",
    @SerialName("sort_order") val sortOrder: Int? = null
)

@Serializable
data class TaskCategoryDto(
    val key: String,
    val name: String? = null,
    @SerialName("label_key") val labelKey: String? = null,
    @SerialName("sort_order") val sortOrder: Int = 0
)

@Serializable
data class TaskOptionsResponseDto(
    val users: List<TaskUserDto> = emptyList(),
    val priorities: List<String> = emptyList(),
    val statuses: List<String> = emptyList(),
    val categories: List<TaskCategoryDto> = emptyList(),
    @SerialName("default_points") val defaultPoints: Int = 0
)

@Serializable
data class TaskListItemDto(
    val id: Int,
    val title: String,
    val description: String? = null,
    val category: String = "misc",
    val priority: String = "none",
    val status: String = "open",
    @SerialName("due_date") val dueDate: String? = null,
    @SerialName("due_time") val dueTime: String? = null,
    @SerialName("assigned_to") val assignedTo: Int? = null,
    @SerialName("assigned_name") val assignedName: String? = null,
    @SerialName("created_by") val createdBy: Int = 0,
    val locked: Int = 0,
    @SerialName("external_rrule") val externalRrule: String? = null,
    @SerialName("subtask_total") val subtaskTotal: Int = 0,
    @SerialName("subtask_done") val subtaskDone: Int = 0,
    val subtasks: List<TaskSubtaskSummaryDto> = emptyList(),
    @SerialName("updated_at") val updatedAt: String = ""
)

@Serializable
data class TaskListResponseDto(
    val data: List<TaskListItemDto>
)

@Serializable
data class TaskDetailDto(
    val id: Int,
    val title: String,
    val description: String? = null,
    val category: String = "misc",
    val priority: String = "none",
    val status: String = "open",
    @SerialName("start_date") val startDate: String? = null,
    @SerialName("due_date") val dueDate: String? = null,
    @SerialName("due_time") val dueTime: String? = null,
    @SerialName("assigned_to") val assignedTo: Int? = null,
    @SerialName("assigned_name") val assignedName: String? = null,
    @SerialName("created_by") val createdBy: Int = 0,
    @SerialName("created_by_name") val createdByName: String? = null,
    val locked: Int = 0,
    val points: Int = 0,
    val visibility: String = "all",
    @SerialName("external_rrule") val externalRrule: String? = null,
    @SerialName("is_recurring") val isRecurring: Int = 0,
    @SerialName("recurrence_rule") val recurrenceRule: String? = null,
    @SerialName("recurrence_from_completion") val recurrenceFromCompletion: Int = 0,
    val tags: List<String> = emptyList(),
    val subtasks: List<TaskListItemDto> = emptyList(),
    @SerialName("updated_at") val updatedAt: String = ""
)

@Serializable
data class TaskDetailResponseDto(
    val data: TaskDetailDto
)

@Serializable
data class TaskCreateRequestDto(
    val title: String,
    val description: String? = null,
    @SerialName("due_date") val dueDate: String? = null,
    @SerialName("due_time") val dueTime: String? = null,
    val priority: String? = null,
    val category: String? = null,
    @SerialName("assigned_to") val assignedTo: Int? = null
)

@Serializable
data class TaskSubtaskCreateRequestDto(
    val title: String,
    @SerialName("parent_task_id") val parentTaskId: Int
)

@Serializable
data class TaskStatusRequestDto(
    val status: String
)

@Serializable
data class TaskStatusResultDto(
    val id: Int,
    val status: String,
    @SerialName("archived_at") val archivedAt: String? = null,
    @SerialName("next_due_date") val nextDueDate: String? = null
)

@Serializable
data class TaskStatusResponseDto(
    val data: TaskStatusResultDto
)

// Home dashboard
@Serializable
data class DashboardUserDto(
    val id: Int,
    @SerialName("display_name") val displayName: String,
    @SerialName("avatar_color") val avatarColor: String = "#6C3AED"
)

@Serializable
data class DashboardEventDto(
    val id: Int,
    val title: String,
    @SerialName("start_datetime") val startDateTime: String = "",
    @SerialName("end_datetime") val endDateTime: String? = null,
    val all_day: Boolean = false,
    val location: String? = null
)

@Serializable
data class DashboardMealDto(
    val id: Int,
    val title: String,
    val date: String = "",
    @SerialName("meal_type") val mealType: String = "dinner"
)

@Serializable
data class DashboardResponseDto(
    val users: List<DashboardUserDto> = emptyList(),
    @SerialName("upcomingEvents") val upcomingEvents: List<DashboardEventDto> = emptyList(),
    @SerialName("urgentTasks") val urgentTasks: List<TaskListItemDto> = emptyList(),
    @SerialName("openTaskCount") val openTaskCount: Int = 0,
    @SerialName("overdueTaskCount") val overdueTaskCount: Int = 0,
    @SerialName("todayMeals") val todayMeals: List<DashboardMealDto> = emptyList(),
    val birthdays: List<kotlinx.serialization.json.JsonElement> = emptyList(),
    @SerialName("pinnedNotes") val pinnedNotes: List<NoteDto> = emptyList(),
    @SerialName("shoppingOpenCount") val shoppingOpenCount: Int = 0
)

// Notes
@Serializable
data class NoteCategoryDto(val id: Int, val name: String, val scope: String = "personal")

@Serializable
data class NoteDto(
    val id: Int,
    val title: String? = null,
    val content: String,
    val color: String = "#FFEB3B",
    val pinned: Int = 0,
    val visibility: String = "all",
    val locked: Int = 0,
    @SerialName("created_by") val createdBy: Int = 0,
    @SerialName("creator_name") val creatorName: String? = null,
    val categories: List<NoteCategoryDto> = emptyList(),
    @SerialName("updated_at") val updatedAt: String = ""
)

@Serializable data class NotesResponseDto(val data: List<NoteDto>)
@Serializable data class NoteResponseDto(val data: NoteDto)

// Calendar agenda
@Serializable
data class CalendarEventDto(
    val id: Int,
    val title: String,
    @SerialName("start_datetime") val startDateTime: String,
    @SerialName("end_datetime") val endDateTime: String? = null,
    @SerialName("all_day") val allDay: Boolean = false,
    val description: String? = null,
    val location: String? = null,
    val color: String? = null,
    @SerialName("cal_color") val calendarColor: String? = null,
    @SerialName("local_calendar_id") val localCalendarId: Int? = null,
    @SerialName("recurrence_id") val recurrenceId: String? = null,
    @SerialName("is_recurring_instance") val recurringInstance: Int = 0,
    @SerialName("can_override_occurrence") val canOverrideOccurrence: Boolean = false,
    @SerialName("can_detach_occurrence") val canDetachOccurrence: Boolean = false,
    @SerialName("created_by") val createdBy: Int = 0,
    @SerialName("external_source") val externalSource: String? = null,
    @SerialName("recurrence_rule") val recurrenceRule: String? = null
)

@Serializable
data class CalendarResponseDto(val data: List<CalendarEventDto>, val from: String = "", val to: String = "")

@Serializable
data class CalendarEventResponseDto(val data: CalendarEventDto)

@Serializable
data class LocalCalendarDto(val id: Int, val name: String, val color: String? = null, @SerialName("is_default") val isDefault: Boolean = false)

@Serializable
data class LocalCalendarsResponseDto(val data: List<LocalCalendarDto>)

// Meals and recipes
@Serializable
data class MealIngredientDto(
    val id: Int,
    val name: String,
    val quantity: String? = null,
    val category: String? = null,
    @SerialName("on_shopping_list") val onShoppingList: Int = 0
)

@Serializable
data class MealDto(
    val id: Int,
    val date: String,
    @SerialName("meal_type") val mealType: String,
    val title: String,
    val notes: String? = null,
    @SerialName("recipe_id") val recipeId: Int? = null,
    @SerialName("cook_user_id") val cookUserId: Int? = null,
    @SerialName("cook_name") val cookName: String? = null,
    @SerialName("start_time") val startTime: String? = null,
    @SerialName("duration_minutes") val durationMinutes: Int? = null,
    val ingredients: List<MealIngredientDto> = emptyList(),
    @SerialName("recurrence_end_date") val recurrenceEndDate: String? = null
)

@Serializable
data class MealsResponseDto(val data: List<MealDto>, @SerialName("weekStart") val weekStart: String = "", @SerialName("weekEnd") val weekEnd: String = "")

@Serializable
data class MealResponseDto(val data: MealDto)

@Serializable
data class RecipeIngredientDto(val name: String, val quantity: String? = null, val category: String? = null)

@Serializable
data class RecipeDto(
    val id: Int,
    val title: String,
    val notes: String? = null,
    val preparation: String? = null,
    @SerialName("recipe_url") val recipeUrl: String? = null,
    val servings: Int? = null,
    @SerialName("meal_types") val mealTypes: List<String> = emptyList(),
    val ingredients: List<RecipeIngredientDto> = emptyList(),
    val source: String = "native",
    @SerialName("has_own_image") val hasOwnImage: Boolean = false
)

@Serializable
data class RecipesResponseDto(val data: List<RecipeDto>)

@Serializable
data class RecipeResponseDto(val data: RecipeDto)

@Serializable data class UpcomingReminderDto(
    val id: Int,
    @SerialName("entity_type") val entityType: String,
    @SerialName("entity_id") val entityId: Int,
    @SerialName("entity_title") val entityTitle: String = "Reminder",
    @SerialName("remind_at") val remindAt: String,
    @SerialName("fires_at") val firesAt: String = "",
    @SerialName("target_url") val targetUrl: String? = null
)
@Serializable data class UpcomingRemindersResponseDto(val data: List<UpcomingReminderDto>)

@Serializable data class ShoppingSuggestionDto(val name: String, val category: String? = null, val quantity: String? = null)
@Serializable data class ShoppingSuggestionsResponseDto(val data: List<ShoppingSuggestionDto>)
@Serializable data class ShoppingCategoriesResponseDto(val data: List<ShoppingCategoryDto>)
@Serializable data class TaskCommentDto(
    val id: Int, @SerialName("task_id") val taskId: Int, @SerialName("user_id") val userId: Int,
    val comment: String, @SerialName("author_name") val authorName: String = "", @SerialName("author_color") val authorColor: String = "#6C3AED",
    @SerialName("created_at") val createdAt: String = "", @SerialName("updated_at") val updatedAt: String = ""
)
@Serializable data class TaskCommentsResponseDto(val data: List<TaskCommentDto>)
@Serializable data class TaskCommentResponseDto(val data: TaskCommentDto)
@Serializable data class NoteCategoriesResponseDto(val data: List<NoteCategoryDto>)
