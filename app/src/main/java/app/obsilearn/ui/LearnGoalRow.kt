package app.obsilearn.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.obsi.core.data.Activity
import app.obsi.core.phone.Haptics
import app.obsi.core.ui.DrawerMenu
import app.obsi.core.ui.MenuItem
import app.obsi.core.ui.StatsRow
import app.obsi.core.ui.ValueRing
import app.obsilearn.data.LearnGoal
import java.time.LocalDate

/**
 * Home's Stats row, with your daily goal on it once you set one (Settings > Courses and transcripts > Daily
 * goal): the ring fills as you learn today, with the minutes still to go in it, and a tick once met. Tap for
 * Stats. Hold it for your streak, and to change the goal, in a menu that grows from the row.
 * With no goal it is the plain Stats row every Obsi app has.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun GoalStatsRow(onOpen: () -> Unit) {
    val app = LocalApp.current
    val view = LocalView.current
    val learn by app.learn.state.collectAsState()
    val goal = learn.goalMinutes
    if (goal <= 0) { StatsRow(onOpen); return }
    val log by remember { Activity.log(app) }.state.collectAsState()
    val today = LocalDate.now()
    val secs = remember(log) { log.days.mapValues { it.value.sec } }
    val todaySec = secs[today.toString()] ?: 0
    val week = remember(secs, today) { (0L..6L).sumOf { secs[today.minusDays(it).toString()] ?: 0 } }
    var menu by remember { mutableStateOf(false) }
    val frac = LearnGoal.fraction(todaySec, goal)
    Box {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 56.dp)
                .combinedClickable(
                    onClick = onOpen,
                    onLongClick = { Haptics.hold(view); menu = true },
                    onLongClickLabel = "Streak and goal",
                )
                .padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ValueRing(
                LearnGoal.ringText(todaySec, goal), frac, size = 32.dp,
                label = LearnGoal.todayWords(todaySec, goal),
            )
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(LearnGoal.todayWords(todaySec, goal), style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${Activity.duration(week)} this week", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        DrawerMenu(expanded = menu, onDismissRequest = { menu = false }) {
            val streak = LearnGoal.streak(secs, goal, today)
            val best = LearnGoal.best(secs, goal)
            Row(Modifier.padding(horizontal = 16.dp, vertical = 10.dp).widthIn(max = 260.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.LocalFireDepartment, null, tint = if (streak > 0) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.outline)
                Spacer(Modifier.width(12.dp))
                Text(LearnGoal.streakWords(streak, best), style = MaterialTheme.typography.bodyMedium)
            }
            HorizontalDivider()
            Text(
                "Daily goal", Modifier.padding(start = 16.dp, top = 8.dp, bottom = 2.dp),
                style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            (LearnGoal.CHOICES + 0).forEach { m ->
                MenuItem(
                    text = { Text(if (m == 0) "No goal" else "$m min a day") },
                    leadingIcon = { if (m == goal) Icon(Icons.Rounded.Check, "Picked") else Spacer(Modifier.width(24.dp)) },
                    onClick = { menu = false; app.learn.update { it.copy(goalMinutes = m) } },
                )
            }
        }
    }
}
