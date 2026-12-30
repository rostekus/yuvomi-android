package dev.rostekus.yuvomi.widget

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.items
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import dev.rostekus.yuvomi.LaunchAction
import dev.rostekus.yuvomi.MainActivity
import dev.rostekus.yuvomi.YuvomiApp
import dev.rostekus.yuvomi.data.net.DashboardResponseDto
import kotlinx.coroutines.flow.first
import dev.rostekus.yuvomi.data.net.ShoppingItemDto
import androidx.glance.appwidget.components.Scaffold
import androidx.glance.appwidget.components.TitleBar
import androidx.glance.layout.size
import androidx.glance.ImageProvider
import androidx.glance.Image
import androidx.glance.appwidget.components.FilledButton

private fun openApp(context: Context, action: String?) = actionStartActivity(
    Intent(context, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        if (action != null) putExtra(LaunchAction.EXTRA, action)
        this.action = "dev.rostekus.yuvomi.WIDGET_${action ?: "open"}"
    }
)

/** Refreshes every Yuvomi widget on the home screen. */
suspend fun updateAllWidgets(context: Context) {
    runCatching { TodayWidget().updateAll(context) }
    runCatching { ShoppingWidget().updateAll(context) }
}

@Composable
private fun SignedOut(context: Context) {
    Column(GlanceModifier.fillMaxSize().padding(16.dp).clickable(openApp(context, null)), verticalAlignment = Alignment.CenterVertically) {
        Text("Open Yuvomi to sign in", style = TextStyle(color = GlanceTheme.colors.onSurface))
    }
}

// ---- Today widget: events, tasks, shopping count -------------------------------------------

class TodayWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val app = context.applicationContext as YuvomiApp
        val signedIn = !app.secretStore.getDeviceCredential().isNullOrBlank()
        val data: DashboardResponseDto? = if (!signedIn) null else
            app.familyRepository.dashboard().getOrNull()?.data ?: app.familyRepository.cachedDashboard()?.data
        provideContent {
            GlanceTheme {
                if (!signedIn || data == null) SignedOut(context) else TodayContent(context, data)
            }
        }
    }
}

@Composable
private fun TodayContent(context: Context, d: DashboardResponseDto) {
    Column(GlanceModifier.fillMaxSize().background(GlanceTheme.colors.widgetBackground).padding(14.dp)) {
        Row(GlanceModifier.fillMaxWidth().clickable(openApp(context, null)), verticalAlignment = Alignment.CenterVertically) {
            Text("Today", style = TextStyle(color = GlanceTheme.colors.primary, fontWeight = FontWeight.Bold, fontSize = 18.sp), modifier = GlanceModifier.defaultWeight())
            Text("${d.openTaskCount} tasks · ${d.shoppingOpenCount} to buy", style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 12.sp))
        }
        Spacer(GlanceModifier.height(8.dp))
        LazyColumn(GlanceModifier.fillMaxSize()) {
            if (d.upcomingEvents.isEmpty() && d.urgentTasks.isEmpty()) item {
                Text("Nothing urgent. Enjoy your day!", style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant))
            }
            items(d.upcomingEvents.take(4)) { e ->
                Row(GlanceModifier.fillMaxWidth().padding(vertical = 3.dp).clickable(openApp(context, LaunchAction.OPEN_CALENDAR))) {
                    Text(e.startDateTime.substringAfter('T', "").take(5).ifBlank { "All day" }, style = TextStyle(color = GlanceTheme.colors.primary, fontSize = 13.sp), modifier = GlanceModifier.padding(end = 8.dp))
                    Text(e.title, maxLines = 1, style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 14.sp))
                }
            }
            items(d.urgentTasks.take(4)) { t ->
                Row(GlanceModifier.fillMaxWidth().padding(vertical = 3.dp).clickable(openApp(context, LaunchAction.OPEN_TASKS))) {
                    Text("☐", style = TextStyle(color = GlanceTheme.colors.tertiary, fontSize = 14.sp), modifier = GlanceModifier.padding(end = 8.dp))
                    Text(t.title, maxLines = 1, style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 14.sp))
                }
            }
        }
    }
}

class TodayWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = TodayWidget()
}

// ---- Shopping widget: tap an item to check it off -------------------------------------------

private val ItemIdKey = ActionParameters.Key<Int>("item_id")

class ShoppingWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val app = context.applicationContext as YuvomiApp
        val signedIn = !app.secretStore.getDeviceCredential().isNullOrBlank()
        var listName = "Shopping"
        var items: List<ShoppingItemDto> = emptyList()
        if (signedIn) {
            app.shoppingRepository.syncLists()   // no-op when fresh; offline we just show what is stored
            val lists = app.shoppingRepository.observeLists().first()
            // First list that still has something left to buy, otherwise the first list.
            val list = lists.firstOrNull { it.itemTotal > it.itemChecked } ?: lists.firstOrNull()
            if (list != null) {
                listName = list.name
                items = app.shoppingRepository.observeItems(list.id).first().filter { it.isChecked == 0 }
            }
        }
        provideContent {
            GlanceTheme {
                if (!signedIn) SignedOut(context) else Column(GlanceModifier.fillMaxSize().background(GlanceTheme.colors.widgetBackground).padding(14.dp)) {
                    Row(GlanceModifier.fillMaxWidth().clickable(openApp(context, LaunchAction.OPEN_SHOPPING)), verticalAlignment = Alignment.CenterVertically) {
                        Text(listName, maxLines = 1, style = TextStyle(color = GlanceTheme.colors.primary, fontWeight = FontWeight.Bold, fontSize = 18.sp), modifier = GlanceModifier.defaultWeight())
                        Text("${items.size} left", style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 12.sp))
                    }
                    Spacer(GlanceModifier.height(8.dp))
                    LazyColumn(GlanceModifier.fillMaxSize()) {
                        if (items.isEmpty()) item { Text("All done 🎉", style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant)) }
                        items(items.take(30)) { item ->
                            Row(GlanceModifier.fillMaxWidth().padding(vertical = 4.dp).clickable(actionRunCallback<CheckItemAction>(actionParametersOf(ItemIdKey to item.id))),
                                verticalAlignment = Alignment.CenterVertically) {
                                Text("○", style = TextStyle(color = GlanceTheme.colors.primary, fontSize = 16.sp), modifier = GlanceModifier.padding(end = 10.dp))
                                Text(item.name + (item.quantity?.takeIf { it.isNotBlank() }?.let { "  · $it" } ?: ""), maxLines = 1, style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 14.sp))
                            }
                        }
                    }
                }
            }
        }
    }
}

class CheckItemAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val app = context.applicationContext as YuvomiApp
        val id = parameters[ItemIdKey] ?: return
        app.shoppingRepository.toggleChecked(id, true)
        app.shoppingRepository.syncLists(force = true)
        ShoppingWidget().update(context, glanceId)
    }
}

class ShoppingWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = ShoppingWidget()
}
