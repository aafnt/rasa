package com.rasa.app.navigation

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.rasa.app.core.design.LocalReduceMotion
import com.rasa.app.core.design.RasaBackground
import com.rasa.app.feature.analytics.AnalyticsScreen
import com.rasa.app.feature.backup.BackupScreen
import com.rasa.app.feature.common.LocalSnackbar
import com.rasa.app.feature.dashboard.DashboardScreen
import com.rasa.app.feature.habits.*
import com.rasa.app.feature.journal.*
import com.rasa.app.feature.metrics.MetricEditScreen
import com.rasa.app.feature.metrics.MetricsScreen
import com.rasa.app.feature.periods.PeriodEditScreen
import com.rasa.app.feature.periods.PeriodsScreen
import com.rasa.app.feature.report.ReportScreen
import com.rasa.app.feature.settings.SettingsLinks
import com.rasa.app.feature.settings.SettingsScreen
import com.rasa.app.feature.tracker.TrackerScreen

object Routes {
    const val TODAY = "today"
    const val TRACKER = "tracker"
    const val JOURNAL = "journal"
    const val ANALYTICS = "analytics"
    const val SETTINGS = "settings"

    const val HABITS = "habits"
    const val HABIT_EDIT = "habit_edit/{id}"
    const val HABIT_DETAIL = "habit_detail/{id}"
    const val METRICS = "metrics"
    const val METRIC_EDIT = "metric_edit/{id}"
    const val CATEGORIES = "categories"
    const val CAUSES = "causes"
    const val EVENT_EDIT = "event_edit/{id}"
    const val PERIODS = "periods"
    const val PERIOD_EDIT = "period_edit/{id}"
    const val REPORT = "report?periodId={periodId}&habitId={habitId}"
    const val BACKUP = "backup"

    fun habitEdit(id: Long) = "habit_edit/$id"
    fun habitDetail(id: Long) = "habit_detail/$id"
    fun metricEdit(id: Long) = "metric_edit/$id"
    fun eventEdit(id: Long) = "event_edit/$id"
    fun periodEdit(id: Long) = "period_edit/$id"
    fun report(periodId: Long? = null, habitId: Long? = null) = "report?periodId=${periodId ?: -1}&habitId=${habitId ?: -1}"
}

private data class Tab(val route: String, val label: String, val icon: ImageVector)

private val tabs = listOf(
    Tab(Routes.TODAY, "امروز", Icons.Rounded.Today),
    Tab(Routes.TRACKER, "جدول", Icons.Rounded.GridView),
    Tab(Routes.JOURNAL, "وقایع", Icons.Rounded.AutoStories),
    Tab(Routes.ANALYTICS, "تحلیل", Icons.Rounded.Insights),
    Tab(Routes.SETTINGS, "تنظیمات", Icons.Rounded.Settings)
)

private fun idArg() = listOf(navArgument("id") { type = NavType.LongType })
private fun NavBackStackEntry.id(): Long = arguments?.getLong("id") ?: 0L

@Composable
fun RasaNavHost() {
    val nav = rememberNavController()
    val snack = remember { SnackbarHostState() }
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    val showBar = route in tabs.map { it.route }
    val reduce = LocalReduceMotion.current
    val dur = if (reduce) 0 else 280

    CompositionLocalProvider(LocalSnackbar provides snack) {
        RasaBackground {
            Scaffold(
                containerColor = androidx.compose.ui.graphics.Color.Transparent,
                snackbarHost = { SnackbarHost(snack) },
                bottomBar = {
                    if (showBar) NavigationBar(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f)) {
                        tabs.forEach { t ->
                            NavigationBarItem(
                                selected = route == t.route,
                                onClick = {
                                    nav.navigate(t.route) {
                                        popUpTo(Routes.TODAY) { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = { Icon(t.icon, t.label) },
                                label = { Text(t.label) }
                            )
                        }
                    }
                }
            ) { pad ->
                NavHost(
                    nav, startDestination = Routes.TODAY, modifier = Modifier.padding(pad),
                    enterTransition = { fadeIn(tween(dur)) + slideInHorizontally(tween(dur)) { it / 12 } },
                    exitTransition = { fadeOut(tween(dur)) },
                    popEnterTransition = { fadeIn(tween(dur)) },
                    popExitTransition = { fadeOut(tween(dur)) + slideOutHorizontally(tween(dur)) { it / 12 } }
                ) { graph(nav) }
            }
        }
    }
}

private fun NavGraphBuilder.graph(nav: NavHostController) {
    val back: () -> Unit = { nav.popBackStack() }

    composable(Routes.TODAY) {
        DashboardScreen(
            onOpenPeriods = { nav.navigate(Routes.periodEdit(0)) },
            onOpenHabits = { nav.navigate(Routes.habitEdit(0)) },
            onOpenMetrics = { nav.navigate(Routes.METRICS) },
            onOpenJournal = { nav.navigate(Routes.JOURNAL) { launchSingleTop = true } }
        )
    }
    composable(Routes.TRACKER) {
        TrackerScreen(onOpenPeriods = { nav.navigate(Routes.periodEdit(0)) }, onOpenHabits = { nav.navigate(Routes.habitEdit(0)) })
    }
    composable(Routes.JOURNAL) {
        JournalScreen(onAdd = { nav.navigate(Routes.eventEdit(0)) }, onEdit = { nav.navigate(Routes.eventEdit(it)) }, onCauses = { nav.navigate(Routes.CAUSES) })
    }
    composable(Routes.ANALYTICS) {
        AnalyticsScreen(onReport = { nav.navigate(Routes.report(periodId = it)) }, onOpenPeriods = { nav.navigate(Routes.periodEdit(0)) })
    }
    composable(Routes.SETTINGS) {
        SettingsScreen(
            SettingsLinks(
                onPeriods = { nav.navigate(Routes.PERIODS) }, onHabits = { nav.navigate(Routes.HABITS) },
                onMetrics = { nav.navigate(Routes.METRICS) }, onCategories = { nav.navigate(Routes.CATEGORIES) },
                onCauses = { nav.navigate(Routes.CAUSES) }, onBackup = { nav.navigate(Routes.BACKUP) },
                onReport = { nav.navigate(Routes.report()) }
            )
        )
    }

    composable(Routes.HABITS) {
        HabitsScreen(back, onAdd = { nav.navigate(Routes.habitEdit(0)) }, onEdit = { nav.navigate(Routes.habitEdit(it)) }, onDetail = { nav.navigate(Routes.habitDetail(it)) })
    }
    composable(Routes.HABIT_EDIT, idArg()) { HabitEditScreen(it.id(), back) }
    composable(Routes.HABIT_DETAIL, idArg()) {
        val id = it.id()
        HabitDetailScreen(id, back, onEdit = { nav.navigate(Routes.habitEdit(id)) }, onReport = { h -> nav.navigate(Routes.report(habitId = h)) })
    }
    composable(Routes.METRICS) { MetricsScreen(back, onAdd = { nav.navigate(Routes.metricEdit(0)) }, onEdit = { nav.navigate(Routes.metricEdit(it)) }) }
    composable(Routes.METRIC_EDIT, idArg()) { MetricEditScreen(it.id(), back) }
    composable(Routes.CATEGORIES) { CategoriesScreen(back) }
    composable(Routes.CAUSES) { CausesScreen(back) }
    composable(Routes.EVENT_EDIT, idArg()) { EventEditScreen(it.id(), back) }
    composable(Routes.PERIODS) {
        PeriodsScreen(back, onAdd = { nav.navigate(Routes.periodEdit(0)) }, onEdit = { nav.navigate(Routes.periodEdit(it)) }, onReport = { nav.navigate(Routes.report(periodId = it)) })
    }
    composable(Routes.PERIOD_EDIT, idArg()) { PeriodEditScreen(it.id(), back) }
    composable(
        Routes.REPORT,
        listOf(
            navArgument("periodId") { type = NavType.LongType; defaultValue = -1L },
            navArgument("habitId") { type = NavType.LongType; defaultValue = -1L }
        )
    ) {
        val p = it.arguments?.getLong("periodId") ?: -1L
        val h = it.arguments?.getLong("habitId") ?: -1L
        ReportScreen(p.takeIf { v -> v > 0 }, h.takeIf { v -> v > 0 }, back)
    }
    composable(Routes.BACKUP) { BackupScreen(back) }
}
