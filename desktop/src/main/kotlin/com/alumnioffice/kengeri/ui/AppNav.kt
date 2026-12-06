package com.alumnioffice.kengeri.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.alumnioffice.kengeri.comms.Messaging
import com.alumnioffice.kengeri.platform.NavHostController
import com.alumnioffice.kengeri.ui.alumni.AlumniEditScreen
import com.alumnioffice.kengeri.ui.alumni.AlumniListScreen
import com.alumnioffice.kengeri.ui.alumni.DepartmentsScreen
import com.alumnioffice.kengeri.ui.birthday.BirthdayScreen
import com.alumnioffice.kengeri.ui.community.MentorsScreen
import com.alumnioffice.kengeri.ui.community.NewsScreen
import com.alumnioffice.kengeri.ui.community.OpportunitiesScreen
import com.alumnioffice.kengeri.ui.endowment.EndowmentScreen
import com.alumnioffice.kengeri.ui.endowment.FundDetailScreen
import com.alumnioffice.kengeri.ui.events.EventDetailScreen
import com.alumnioffice.kengeri.ui.events.EventsDashboardScreen
import com.alumnioffice.kengeri.ui.execom.ExecomScreen
import com.alumnioffice.kengeri.ui.events.EventEditScreen
import com.alumnioffice.kengeri.ui.events.EventsScreen
import com.alumnioffice.kengeri.ui.home.HomeScreen
import com.alumnioffice.kengeri.ui.reports.ReportEditScreen
import com.alumnioffice.kengeri.ui.reports.ReportsScreen
import com.alumnioffice.kengeri.ui.reports.AnnualReportScreen
import com.alumnioffice.kengeri.ui.settings.SettingsScreen

private data class Tab(val route: String, val label: String, val icon: ImageVector)

private val TABS = listOf(
    Tab("home", "Home", Icons.Filled.Dashboard),
    Tab("alumni", "Alumni", Icons.Filled.Groups),
    Tab("endowment", "Endowment", Icons.Filled.AccountBalance),
    Tab("birthdays", "Birthdays", Icons.Filled.Cake),
    Tab("events", "Events", Icons.Filled.Event),
    Tab("reports", "Reports", Icons.Filled.Description),
    Tab("jobs", "Jobs", Icons.Filled.Work),
    Tab("news", "News", Icons.Filled.Newspaper),
    Tab("mentors", "Mentors", Icons.Filled.School),
    Tab("settings", "Settings", Icons.Filled.Settings),
)

/** Same as the phone app's helper; on the PC every tab is a top-level page. */
fun NavHostController.goTab(route: String) { stack.clear(); stack.add(route) }

@Composable
fun AppNav(nav: NavHostController = remember { NavHostController() }) {
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(Unit) {
        Messaging.messages.collect { msg ->
            val caption = Messaging.pendingCaption
            if (caption != null) {
                Messaging.pendingCaption = null
                val r = snackbar.showSnackbar(msg, actionLabel = "Copy caption", duration = SnackbarDuration.Long)
                if (r == SnackbarResult.ActionPerformed) { Messaging.copyText(caption); snackbar.showSnackbar("Caption copied. Paste it with the flyer.") }
            } else snackbar.showSnackbar(msg, withDismissAction = true)
        }
    }
    val route = nav.current
    val top = route.substringBefore('/')
    val activeTab = when (top) {
        "dept", "alumniEdit" -> "alumni"
        "fund" -> "endowment"
        "event", "eventEdit", "eventsDashboard" -> "events"
        "report", "annual-report" -> "reports"
        else -> top
    }
    Scaffold(snackbarHost = { SnackbarHost(snackbar) }) { pad ->
        Row(Modifier.fillMaxSize().padding(pad)) {
            NavigationRail(Modifier.fillMaxHeight()) {
                Spacer(Modifier.height(8.dp))
                TABS.forEach { t ->
                    NavigationRailItem(
                        selected = activeTab == t.route,
                        onClick = { nav.goTab(t.route) },
                        icon = { Icon(t.icon, contentDescription = t.label) },
                        label = { Text(t.label) },
                    )
                }
            }
            Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.TopStart) {
                val parts = route.split('/')
                key(route) {
                    when (parts[0]) {
                        "home" -> HomeScreen(nav)
                        "alumni" -> DepartmentsScreen(nav)
                        "dept" -> AlumniListScreen(nav, parts.getOrElse(1) { "all" })
                        "alumniEdit" -> AlumniEditScreen(nav, parts.getOrElse(1) { "new" }, parts.getOrElse(2) { "-" })
                        "endowment" -> EndowmentScreen(nav)
                        "fund" -> FundDetailScreen(nav, parts.getOrElse(1) { "" })
                        "birthdays" -> BirthdayScreen(nav)
                        "events" -> EventsScreen(nav)
                        "event" -> EventDetailScreen(nav, parts.getOrElse(1) { "" })
                        "eventsDashboard" -> EventsDashboardScreen(nav)
                        "execom" -> ExecomScreen(nav)
                        "eventEdit" -> EventEditScreen(nav, parts.getOrElse(1) { "new" })
                        "reports" -> ReportsScreen(nav)
                        "annual-report" -> AnnualReportScreen(nav)
                        "report" -> ReportEditScreen(nav, parts.getOrElse(1) { "new" }, parts.getOrElse(2) { "-" })
                        "jobs" -> OpportunitiesScreen(nav)
                        "news" -> NewsScreen(nav)
                        "mentors" -> MentorsScreen(nav)
                        "settings" -> SettingsScreen(nav)
                        else -> HomeScreen(nav)
                    }
                }
            }
        }
    }
}
