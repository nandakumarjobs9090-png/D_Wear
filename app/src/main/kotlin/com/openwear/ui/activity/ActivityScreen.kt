package com.openwear.ui.activity

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.automirrored.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.openwear.ui.components.*
import com.openwear.ui.theme.*
import com.openwear.viewmodel.ActivityViewModel

@Composable
fun ActivityScreen(
    viewModel: ActivityViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    var selectedSportFilter by remember { mutableStateOf("All") }
    val ctx = androidx.compose.ui.platform.LocalContext.current

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .background(MaterialTheme.colorScheme.background),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        contentPadding = PaddingValues(bottom = 100.dp, top = 8.dp)
    ) {
        item {
            // Header
            Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
                Text(
                    "Fitness",
                    style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onBackground
                )
            }
        }

        // Today's stats
        item {
            TodayStepsCard(
                steps = uiState.todaySteps,
                goal = uiState.stepsGoal,
                calories = uiState.todayCalories,
                distanceKm = uiState.todayDistanceKm,
                activeMinutes = uiState.activeMinutes
            )
        }

        // Weekly chart
        item {
            WeeklyStepsCard(
                stepData = uiState.weeklyStepData,
                labels = uiState.weekLabels,
                goal = uiState.stepsGoal
            )
        }

        // Metrics grid
        item {
            MetricsGrid(
                calories = uiState.todayCalories,
                distanceKm = uiState.todayDistanceKm,
                activeMinutes = uiState.activeMinutes
            )
        }

        // Workouts control & history
        item {
            WorkoutControlCard(
                isActive = uiState.isWorkoutActive,
                realtime = uiState.workoutRealtime,
                favorites = uiState.favoriteWorkouts,
                onStart = viewModel::startWorkout,
                onStop = viewModel::stopWorkout,
                onToggleFavorite = viewModel::toggleFavoriteWorkout
            )
        }

        if (uiState.recentWorkouts.isNotEmpty()) {
            val sportFilters = listOf("All") + uiState.recentWorkouts.map { it.type }.distinct()
            val filteredWorkouts = if (selectedSportFilter == "All") {
                uiState.recentWorkouts
            } else {
                uiState.recentWorkouts.filter { it.type == selectedSportFilter }
            }
            item {
                Column(modifier = Modifier.padding(horizontal = 20.dp)) {
                    SectionHeader(title = "Recent Workouts (${filteredWorkouts.size})")
                    Spacer(Modifier.height(6.dp))
                    androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(sportFilters.size) { idx ->
                            val filter = sportFilters[idx]
                            FilterChip(
                                selected = selectedSportFilter == filter,
                                onClick = { selectedSportFilter = filter },
                                label = { Text(filter, maxLines = 1) }
                            )
                        }
                    }
                }
            }
            items(filteredWorkouts) { workout ->
                StatCard(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(workout.type, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            val durMin = ((workout.endTimestamp - workout.startTimestamp) / 60_000L).coerceAtLeast(1)
                            Text(
                                "${durMin}m · ${workout.steps} steps · ${workout.calories} kcal",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            val totalZoneSec = workout.zoneLightSec + workout.zoneModerateSec + workout.zoneVigorousSec + workout.zonePeakSec
                            if (totalZoneSec > 0) {
                                Text(
                                    "Zones: L ${workout.zoneLightSec / 60}m · M ${workout.zoneModerateSec / 60}m · V ${workout.zoneVigorousSec / 60}m · P ${workout.zonePeakSec / 60}m",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TealPrimary
                                )
                            }
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            if (workout.avgHeartRate > 0) {
                                Text("${workout.avgHeartRate} avg", style = MaterialTheme.typography.labelMedium, color = CoralPrimary)
                            }
                            if (workout.maxHeartRate > 0) {
                                Text("${workout.maxHeartRate} max", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            TextButton(
                                onClick = { viewModel.exportWorkoutGpx(ctx, workout) },
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                                modifier = Modifier.height(26.dp)
                            ) {
                                Text("GPX", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            }
            uiState.gpxMessage?.let { msg ->
                item {
                    Text(
                        msg,
                        style = MaterialTheme.typography.bodySmall,
                        color = TealPrimary,
                        modifier = Modifier.padding(horizontal = 20.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun TodayStepsCard(
    steps: Int,
    goal: Int,
    calories: Int,
    distanceKm: Float,
    activeMinutes: Int
) {
    val progress = (steps.toFloat() / goal).coerceIn(0f, 1f)

    StatCard(modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 20.dp)) {
        SectionHeader(title = "Today's Steps")
        Spacer(Modifier.height(20.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center
        ) {
            RingProgressIndicator(
                progress = progress,
                size = 180.dp,
                strokeWidth = 18.dp,
                primaryColor = GreenPrimary
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = steps.toString(),
                        style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "of $goal",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        Spacer(Modifier.height(20.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            StepSubStat(Icons.Default.LocalFireDepartment, "$calories", "Cal", OrangePrimary)
            StepSubStat(Icons.Default.Place, "${"%.2f".format(distanceKm)}", "km", TealPrimary)
            StepSubStat(Icons.Default.Timer, "$activeMinutes", "min", BluePrimary)
        }
    }
}

@Composable
private fun StepSubStat(icon: ImageVector, value: String, label: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(icon, null, tint = color, modifier = Modifier.size(22.dp))
        Spacer(Modifier.height(4.dp))
        Text(value, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun WeeklyStepsCard(
    stepData: List<Int>,
    labels: List<String>,
    goal: Int
) {
    StatCard(modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 20.dp)) {
        SectionHeader(title = "Last 7 Days")
        Spacer(Modifier.height(16.dp))
        if (stepData.isNotEmpty()) {
            WeeklyBarChart(
                values = stepData.map { it.toFloat() },
                labels = labels,
                barColor = GreenPrimary,
                goalLine = goal.toFloat(),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(100.dp)
            )
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceAround
            ) {
                labels.forEachIndexed { i, label ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            label.take(1),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(80.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    "Sync watch to see weekly data",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun MetricsGrid(calories: Int, distanceKm: Float, activeMinutes: Int) {
    Column(
        modifier = Modifier.padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        SectionHeader(title = "Key Metrics")
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            MetricTile(
                label = "Calories",
                value = "$calories",
                unit = "kcal burned",
                icon = { Icon(Icons.Default.LocalFireDepartment, null, tint = OrangePrimary, modifier = Modifier.size(14.dp)) },
                color = OrangePrimary,
                modifier = Modifier.weight(1f)
            )
            MetricTile(
                label = "Distance",
                value = "${"%.2f".format(distanceKm)}",
                unit = "kilometers",
                icon = { Icon(Icons.AutoMirrored.Filled.DirectionsWalk, null, tint = TealPrimary, modifier = Modifier.size(14.dp)) },
                color = TealPrimary,
                modifier = Modifier.weight(1f)
            )
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            MetricTile(
                label = "Active Time",
                value = "$activeMinutes",
                unit = "minutes",
                icon = { Icon(Icons.Default.Timer, null, tint = BluePrimary, modifier = Modifier.size(14.dp)) },
                color = BluePrimary,
                modifier = Modifier.weight(1f)
            )
            MetricTile(
                label = "Goal",
                value = "8,000",
                unit = "steps target",
                icon = { Icon(Icons.Default.Flag, null, tint = GreenPrimary, modifier = Modifier.size(14.dp)) },
                color = GreenPrimary,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun WorkoutControlCard(
    isActive: Boolean,
    realtime: com.openwear.ble.WorkoutRealtimeSync?,
    favorites: Set<String>,
    onStart: (Int) -> Unit,
    onStop: () -> Unit,
    onToggleFavorite: (String) -> Unit
) {
    StatCard(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            SectionHeader(title = "Watch Workouts")
            if (!isActive) {
                Text("Hold to pin", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.height(10.dp))
        if (isActive) {
            Text(
                "Active: ${realtime?.sportName ?: "Workout"}",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = TealPrimary
            )
            Spacer(Modifier.height(6.dp))
            Text(
                "HR: ${realtime?.hr ?: 0} bpm · Steps: ${realtime?.steps ?: 0} · ${realtime?.calories ?: 0} kcal",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(12.dp))
            Button(
                onClick = onStop,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = CoralPrimary),
                shape = RoundedCornerShape(10.dp)
            ) {
                Text("Stop Workout")
            }
        } else {
            val workouts = listOf(
                0x23 to "Outdoor Walk",
                0x01 to "Outdoor Run",
                0x02 to "Outdoor Cycle",
                0x03 to "Jump Rope",
                0x04 to "Swimming",
                0x05 to "Badminton",
                0x06 to "Table Tennis",
                0x08 to "Mountaineer",
                0x0A to "Basketball",
                0x0B to "Football",
                0x13 to "Yoga",
                0x16 to "Gymnastics",
                0x19 to "Freestyle",
                0x25 to "Skiing",
                0x19 to "Strength"
            )
            val favItems = workouts.filter { favorites.contains(it.second) }.distinctBy { it.second }
            if (favItems.isNotEmpty()) {
                Text("Quick Start Favorites", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = TealPrimary)
                Spacer(Modifier.height(6.dp))
                androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(favItems.size) { idx ->
                        val (sportId, label) = favItems[idx]
                        Button(
                            onClick = { onStart(sportId) },
                            colors = ButtonDefaults.buttonColors(containerColor = TealPrimary),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Icon(Icons.Default.Star, null, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                workouts.chunked(3).forEach { rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        rowItems.forEach { (sportId, label) ->
                            val isFav = favorites.contains(label)
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .combinedClickable(
                                        onClick = { onStart(sportId) },
                                        onLongClick = { onToggleFavorite(label) }
                                    ),
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(
                                    1.dp,
                                    if (isFav) TealPrimary else MaterialTheme.colorScheme.outlineVariant
                                ),
                                color = if (isFav) TealPrimary.copy(alpha = 0.08f) else Color.Transparent
                            ) {
                                Box(
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 10.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        if (isFav) "★ $label" else label,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isFav) TealPrimary else MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
