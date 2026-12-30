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
    val priority: String? = null,
    val category: String? = null,
    @SerialName("assigned_to") val assignedTo: Int? = null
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
