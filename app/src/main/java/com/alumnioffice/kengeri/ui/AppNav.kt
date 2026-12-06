package com.alumnioffice.kengeri.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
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
)

fun NavHostController.goTab(route: String) = navigate(route) {
    popUpTo(graph.findStartDestination().id) { saveState = true }
    launchSingleTop = true
    restoreState = true
}

@Composable
fun AppNav(startTab: String?) {
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val current = entry?.destination?.route
    Scaffold(
        bottomBar = {
            NavigationBar {
                TABS.forEach { t ->
                    NavigationBarItem(
                        selected = current == t.route,
                        onClick = { nav.goTab(t.route) },
                        icon = { Icon(t.icon, contentDescription = t.label) },
                        label = { Text(t.label, maxLines = 1) },
                    )
                }
            }
        },
    ) { pad ->
        NavHost(
            navController = nav,
            startDestination = if (startTab != null && TABS.any { it.route == startTab }) startTab else "home",
            modifier = Modifier.padding(pad),
        ) {
            composable("home") { HomeScreen(nav) }
            composable("alumni") { DepartmentsScreen(nav) }
            composable("dept/{id}") { AlumniListScreen(nav, it.arguments?.getString("id") ?: "all") }
            composable("alumniEdit/{id}/{dept}") {
                AlumniEditScreen(nav, it.arguments?.getString("id") ?: "new", it.arguments?.getString("dept") ?: "")
            }
            composable("endowment") { EndowmentScreen(nav) }
            composable("fund/{id}") { FundDetailScreen(nav, it.arguments?.getString("id") ?: "") }
            composable("birthdays") { BirthdayScreen(nav) }
            composable("events") { EventsScreen(nav) }
            composable("eventsDashboard") { EventsDashboardScreen(nav) }
            composable("execom") { ExecomScreen(nav) }
            composable("event/{id}") { EventDetailScreen(nav, it.arguments?.getString("id") ?: "") }
            composable("eventEdit/{id}") { EventEditScreen(nav, it.arguments?.getString("id") ?: "new") }
            composable("reports") { ReportsScreen(nav) }
            composable("annual-report") { AnnualReportScreen(nav) }
            composable("report/{id}/{event}") {
                ReportEditScreen(nav, it.arguments?.getString("id") ?: "new", it.arguments?.getString("event") ?: "-")
            }
            composable("jobs") { OpportunitiesScreen(nav) }
            composable("news") { NewsScreen(nav) }
            composable("mentors") { MentorsScreen(nav) }
            composable("settings") { SettingsScreen(nav) }
        }
    }
}
