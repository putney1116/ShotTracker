package com.example.shottracker.feature.history

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.shottracker.domain.handicap.NotCountedReason
import com.example.shottracker.domain.model.Round
import com.example.shottracker.domain.model.RoundStatus
import com.example.shottracker.domain.model.Tee
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(
    onRoundClick: (Long) -> Unit,
    onBack: () -> Unit,
    viewModel: HistoryViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var roundToDelete by remember { mutableStateOf<Round?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Round History") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        if (uiState.rounds.isEmpty() && !uiState.isLoading) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "No rounds yet",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item { Spacer(modifier = Modifier.height(8.dp)) }

                item {
                    HandicapIndexCard(
                        handicapIndex = uiState.handicapIndex,
                        eligibleRoundCount = uiState.handicapEligibleRoundCount,
                        formulaDescription = uiState.handicapFormulaDescription
                    )
                }

                item {
                    RoundFilterRow(
                        filter = uiState.filter,
                        courseOptions = uiState.courseOptions,
                        teeOptions = uiState.teeOptions,
                        onDateChange = viewModel::setDateFilter,
                        onCourseChange = viewModel::setCourseFilter,
                        onTeeChange = viewModel::setTeeFilter,
                        onClear = viewModel::clearFilters
                    )
                }

                // The handicap index is computed from the 20 most recent counting rounds.
                // Once that window is full, a thin divider separates it from older rounds.
                // A filtered list has gaps, so the divider is only shown on the full list.
                val rounds = uiState.visibleRounds
                val lastWindowIndex = rounds.indexOfLast { it.id in uiState.handicapWindowRoundIds }
                val showWindowDivider = !uiState.filter.isActive &&
                    uiState.handicapWindowRoundIds.size >= 20 &&
                    lastWindowIndex < rounds.lastIndex
                val splitAt = if (showWindowDivider) lastWindowIndex + 1 else rounds.size

                if (uiState.showNoMatchesMessage) {
                    item {
                        Text(
                            text = "No rounds match these filters",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 32.dp),
                            textAlign = TextAlign.Center
                        )
                    }
                }

                items(rounds.take(splitAt), key = { it.id }) { round ->
                    RoundHistoryCard(
                        round = round,
                        differential = uiState.differentialsById[round.id],
                        isHandicapCounted = round.id in uiState.handicapCountedRoundIds,
                        notCountedReason = uiState.notCounted[round.id],
                        onClick = { onRoundClick(round.id) },
                        onDelete = { roundToDelete = round }
                    )
                }
                if (showWindowDivider) {
                    item {
                        HorizontalDivider(
                            modifier = Modifier.padding(vertical = 4.dp),
                            color = MaterialTheme.colorScheme.outline
                        )
                    }
                    items(rounds.drop(splitAt), key = { it.id }) { round ->
                        RoundHistoryCard(
                            round = round,
                            differential = uiState.differentialsById[round.id],
                            isHandicapCounted = round.id in uiState.handicapCountedRoundIds,
                            notCountedReason = uiState.notCounted[round.id],
                            onClick = { onRoundClick(round.id) },
                            onDelete = { roundToDelete = round }
                        )
                    }
                }

                item { Spacer(modifier = Modifier.height(8.dp)) }
            }
        }

        // Delete confirmation dialog
        roundToDelete?.let { round ->
            AlertDialog(
                onDismissRequest = { roundToDelete = null },
                title = { Text("Delete Round?") },
                text = { Text("Are you sure you want to delete this round at ${round.courseName}? This cannot be undone.") },
                confirmButton = {
                    TextButton(
                        onClick = {
                            viewModel.deleteRound(round.id)
                            roundToDelete = null
                        }
                    ) {
                        Text("Delete", color = MaterialTheme.colorScheme.error)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { roundToDelete = null }) {
                        Text("Cancel")
                    }
                }
            )
        }
    }
}

@Composable
private fun HandicapIndexCard(
    handicapIndex: Double?,
    eligibleRoundCount: Int,
    formulaDescription: String?
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Handicap Index",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f)
                )
                Spacer(modifier = Modifier.height(4.dp))
                if (handicapIndex == null) {
                    Text(
                        text = if (eligibleRoundCount == 0) "No rated rounds yet"
                        else "Need at least 3 rated rounds (have $eligibleRoundCount)",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f)
                    )
                } else if (formulaDescription != null) {
                    Text(
                        text = formulaDescription,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f)
                    )
                }
            }
            if (handicapIndex != null) {
                Text(
                    text = String.format("%.1f", handicapIndex),
                    style = MaterialTheme.typography.displaySmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
        }
    }
}

@Composable
private fun RoundHistoryCard(
    round: Round,
    differential: Double?,
    isHandicapCounted: Boolean,
    notCountedReason: NotCountedReason?,
    onClick: () -> Unit,
    onDelete: () -> Unit
) {
    val dateFormatter = DateTimeFormatter.ofPattern("MMM d, yyyy")
    val timeFormatter = DateTimeFormatter.ofPattern("h:mm a")

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        colors = CardDefaults.cardColors(
            containerColor = when (round.status) {
                RoundStatus.IN_PROGRESS -> MaterialTheme.colorScheme.primaryContainer
                RoundStatus.COMPLETED -> MaterialTheme.colorScheme.surface
                RoundStatus.ABANDONED -> MaterialTheme.colorScheme.surfaceVariant
            }
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = round.courseName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = roundCardDateLine(round.startDateTime.format(dateFormatter), notCountedReason),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (round.status == RoundStatus.IN_PROGRESS) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "In Progress",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                if ((round.totalAdjustment ?: 0) > 0) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Adjusted Score: ${(round.totalScore ?: 0) - round.totalAdjustment!!}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                differential?.let {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Differential: ${String.format("%.1f", it)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isHandicapCounted) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                round.pcc?.takeIf { it != 0 }?.let { pcc ->
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "PCC: ${if (pcc > 0) "+$pcc" else "$pcc"}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Column(horizontalAlignment = Alignment.End) {
                if (round.totalScore != null) {
                    Text(
                        text = "${round.totalScore}",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold
                    )
                    round.scoreToPar?.let { scoreToPar ->
                        Text(
                            text = if (scoreToPar >= 0) "+$scoreToPar" else "$scoreToPar",
                            style = MaterialTheme.typography.bodyMedium,
                            color = when {
                                scoreToPar < 0 -> MaterialTheme.colorScheme.primary
                                scoreToPar > 0 -> MaterialTheme.colorScheme.error
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                } else {
                    Text(
                        text = "${round.holesPlayed} holes",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }

                IconButton(onClick = onDelete) {
                    Icon(
                        Icons.Default.Delete,
                        contentDescription = "Delete",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

private val FILTER_DATE_FORMAT = DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.US)

/**
 * Filter chips for the round list: date, course, tee, and Clear when any is set.
 * Scrolls sideways so long course names never wrap or squeeze the other chips.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RoundFilterRow(
    filter: RoundFilter,
    courseOptions: List<String>,
    teeOptions: List<Tee>,
    onDateChange: (DateFilter) -> Unit,
    onCourseChange: (String?) -> Unit,
    onTeeChange: (Long?) -> Unit,
    onClear: () -> Unit
) {
    var showDateRangePicker by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        FilterDropdownChip(
            label = when (val date = filter.date) {
                DateFilter.AllTime -> "All time"
                DateFilter.ThisYear -> "This year"
                DateFilter.Last12Months -> "Last 12 months"
                is DateFilter.Custom ->
                    "${date.start.format(FILTER_DATE_FORMAT)} – ${date.end.format(FILTER_DATE_FORMAT)}"
            },
            selected = filter.date != DateFilter.AllTime
        ) { dismiss ->
            DropdownMenuItem(
                text = { Text("All time") },
                onClick = { onDateChange(DateFilter.AllTime); dismiss() }
            )
            DropdownMenuItem(
                text = { Text("This year") },
                onClick = { onDateChange(DateFilter.ThisYear); dismiss() }
            )
            DropdownMenuItem(
                text = { Text("Last 12 months") },
                onClick = { onDateChange(DateFilter.Last12Months); dismiss() }
            )
            DropdownMenuItem(
                text = { Text("Custom range") },
                onClick = { showDateRangePicker = true; dismiss() }
            )
        }

        FilterDropdownChip(
            label = filter.courseName ?: "All courses",
            selected = filter.courseName != null
        ) { dismiss ->
            DropdownMenuItem(
                text = { Text("All courses") },
                onClick = { onCourseChange(null); dismiss() }
            )
            courseOptions.forEach { courseName ->
                DropdownMenuItem(
                    text = { Text(courseName) },
                    onClick = { onCourseChange(courseName); dismiss() }
                )
            }
        }

        FilterDropdownChip(
            label = teeOptions.firstOrNull { it.id == filter.teeId }?.name ?: "All tees",
            selected = filter.teeId != null,
            // Tees belong to a course, so there is nothing to pick until one is chosen.
            enabled = filter.courseName != null
        ) { dismiss ->
            DropdownMenuItem(
                text = { Text("All tees") },
                onClick = { onTeeChange(null); dismiss() }
            )
            teeOptions.forEach { tee ->
                DropdownMenuItem(
                    text = { Text(tee.name) },
                    onClick = { onTeeChange(tee.id); dismiss() }
                )
            }
        }

        if (filter.isActive) {
            TextButton(onClick = onClear) { Text("Clear") }
        }
    }

    if (showDateRangePicker) {
        val current = filter.date as? DateFilter.Custom
        val pickerState = rememberDateRangePickerState(
            initialSelectedStartDateMillis = current?.start?.toPickerMillis(),
            initialSelectedEndDateMillis = current?.end?.toPickerMillis()
        )
        val start = pickerState.selectedStartDateMillis
        // Picking only one day means a one-day range.
        val end = pickerState.selectedEndDateMillis ?: start
        DatePickerDialog(
            onDismissRequest = { showDateRangePicker = false },
            confirmButton = {
                TextButton(
                    enabled = start != null && end != null,
                    onClick = {
                        if (start != null && end != null) {
                            onDateChange(DateFilter.Custom(start.toPickerDate(), end.toPickerDate()))
                        }
                        showDateRangePicker = false
                    }
                ) { Text("OK") }
            },
            dismissButton = {
                TextButton(onClick = { showDateRangePicker = false }) { Text("Cancel") }
            }
        ) {
            // The range picker is a scrolling list and needs a bounded height inside a dialog.
            DateRangePicker(
                state = pickerState,
                modifier = Modifier.height(480.dp),
                title = {
                    Text(
                        text = "Custom range",
                        modifier = Modifier.padding(start = 24.dp, end = 12.dp, top = 16.dp)
                    )
                }
            )
        }
    }
}

/** A chip that opens a dropdown menu. [menu] receives a function that closes the menu. */
@Composable
private fun FilterDropdownChip(
    label: String,
    selected: Boolean,
    enabled: Boolean = true,
    menu: @Composable (dismiss: () -> Unit) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        FilterChip(
            selected = selected,
            enabled = enabled,
            onClick = { expanded = true },
            label = { Text(label, maxLines = 1) },
            trailingIcon = {
                Icon(
                    imageVector = Icons.Default.ArrowDropDown,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
            }
        )
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            menu { expanded = false }
        }
    }
}

// The Material date pickers report a chosen day as UTC midnight of that day.
private fun LocalDate.toPickerMillis(): Long = atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

private fun Long.toPickerDate(): LocalDate = Instant.ofEpochMilli(this).atZone(ZoneOffset.UTC).toLocalDate()
