package io.oliverapps.archos.appiconswitcher

import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonSize
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.oliverapps.archos.appicon.generated.GeneratedAppIcons
import io.oliverapps.archos.appicon.runtime.AppIcon
import io.oliverapps.archos.appicon.runtime.AppIconManager
import io.oliverapps.archos.appiconswitcher.ui.theme.AppIconSwitcherDemoTheme
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun App(modifier: Modifier = Modifier) {

    val toggleButtonHeight = ToggleButtonSize.Medium
    val buttonHeight = toggleButtonHeight.height

    val context = LocalContext.current
    val icons = GeneratedAppIcons.all

    var activeIcon by remember {
        mutableStateOf(AppIconManager.currentIcon ?: GeneratedAppIcons.default)
    }

    LaunchedEffect(activeIcon) {
        AppIconManager.currentIcon = activeIcon
    }

    var freeze by rememberSaveable {
        mutableStateOf(AppIconManager.lockIconSwitching)
    }

    LaunchedEffect(freeze) {
        AppIconManager.lockIconSwitching = freeze
    }

    // Observe scheduled WorkManager icon changes
    val scheduledChanges by remember(context) {
        ScheduledIconWorker.observeScheduledChanges(context)
    }.collectAsState(initial = emptyList())

    // Refresh activeIcon when a scheduled worker finishes
    LaunchedEffect(scheduledChanges.size) {
        AppIconManager.currentIcon?.let { activeIcon = it }
    }

    // Schedule builder state
    var selectedScheduleIcon by remember { mutableStateOf(GeneratedAppIcons.default) }
    var dropdownExpanded by remember { mutableStateOf(false) }

    val initialCalendar = remember {
        Calendar.getInstance().apply { add(Calendar.MINUTE, 1) }
    }
    var selectedYear by rememberSaveable { mutableStateOf(initialCalendar.get(Calendar.YEAR)) }
    var selectedMonth by rememberSaveable { mutableStateOf(initialCalendar.get(Calendar.MONTH)) }
    var selectedDay by rememberSaveable { mutableStateOf(initialCalendar.get(Calendar.DAY_OF_MONTH)) }
    var selectedHour by rememberSaveable { mutableStateOf(initialCalendar.get(Calendar.HOUR_OF_DAY)) }
    var selectedMinute by rememberSaveable { mutableStateOf(initialCalendar.get(Calendar.MINUTE)) }

    var showDatePicker by rememberSaveable { mutableStateOf(false) }
    var showTimePicker by rememberSaveable { mutableStateOf(false) }

    val scheduledTargetMillis = remember(selectedYear, selectedMonth, selectedDay, selectedHour, selectedMinute) {
        Calendar.getInstance().apply {
            set(Calendar.YEAR, selectedYear)
            set(Calendar.MONTH, selectedMonth)
            set(Calendar.DAY_OF_MONTH, selectedDay)
            set(Calendar.HOUR_OF_DAY, selectedHour)
            set(Calendar.MINUTE, selectedMinute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    val dateFormatter = remember { SimpleDateFormat("EEE, MMM d, yyyy", Locale.getDefault()) }
    val timeFormatter = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }
    val dateTimeFormatter = remember { SimpleDateFormat("MMM d, yyyy • HH:mm", Locale.getDefault()) }

    AppIconSwitcherDemoTheme {
        Scaffold(modifier = modifier.fillMaxSize()) { innerPadding ->
            Surface(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                LazyColumn(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 24.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    item {
                        Text(
                            text = "Immediate / Postponed Switch",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(bottom = 4.dp)
                        )
                    }

                    items(items = icons, key = { it.id }) { icon ->
                        ToggleButton(
                            buttonSize = toggleButtonHeight,
                            checked = activeIcon.id == icon.id,
                            onCheckedChange = {
                                activeIcon = icon
                            },
                            icon = {
                                AppIconImage(icon.iconRes, icon.displayName)
                            },
                            content = {
                                Text(icon.displayName)
                            }
                        )
                    }

                    item {
                        Spacer(Modifier.height(4.dp))
                        OutlinedButton(
                            modifier = Modifier.height(buttonHeight),
                            onClick = {
                                activeIcon = GeneratedAppIcons.default
                            }
                        ) {
                            Text("Revert to Default", style = ButtonDefaults.textStyleFor(buttonHeight))
                        }
                    }

                    item {
                        Spacer(Modifier.height(4.dp))
                        ToggleButton(
                            buttonSize = toggleButtonHeight,
                            checked = freeze,
                            onCheckedChange = {
                                freeze = it
                            },
                            icon = {
                                Checkbox(
                                    colors = CheckboxDefaults.colors(
                                        checkedColor = MaterialTheme.colorScheme.onPrimary,
                                        checkmarkColor = MaterialTheme.colorScheme.primary
                                    ),
                                    checked = freeze,
                                    onCheckedChange = null
                                )
                            },
                            content = {
                                Text("Freeze Switching")
                            }
                        )
                    }

                    item {
                        HorizontalDivider(modifier = Modifier.padding(vertical = 16.dp))
                        Text(
                            text = "Schedule Icon Change (WorkManager)",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(Modifier.height(8.dp))
                    }

                    // Dropdown to choose icon for scheduling
                    item {
                        ExposedDropdownMenuBox(
                            expanded = dropdownExpanded,
                            onExpandedChange = { dropdownExpanded = it },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            OutlinedTextField(
                                value = selectedScheduleIcon.displayName,
                                onValueChange = {},
                                readOnly = true,
                                label = { Text("Icon to Schedule") },
                                leadingIcon = {
                                    AppIconImage(
                                        iconRes = selectedScheduleIcon.iconRes,
                                        contentDescription = selectedScheduleIcon.displayName
                                    )
                                },
                                trailingIcon = {
                                    ExposedDropdownMenuDefaults.TrailingIcon(expanded = dropdownExpanded)
                                },
                                colors = ExposedDropdownMenuDefaults.outlinedTextFieldColors(),
                                modifier = Modifier
                                    .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                                    .fillMaxWidth()
                            )

                            ExposedDropdownMenu(
                                expanded = dropdownExpanded,
                                onDismissRequest = { dropdownExpanded = false }
                            ) {
                                icons.forEach { icon ->
                                    DropdownMenuItem(
                                        text = { Text(icon.displayName) },
                                        leadingIcon = {
                                            AppIconImage(
                                                iconRes = icon.iconRes,
                                                contentDescription = icon.displayName
                                            )
                                        },
                                        onClick = {
                                            selectedScheduleIcon = icon
                                            dropdownExpanded = false
                                        }
                                    )
                                }
                            }
                        }
                    }

                    // Date and Time Picker triggers
                    item {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            OutlinedButton(
                                onClick = { showDatePicker = true },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(dateFormatter.format(Date(scheduledTargetMillis)))
                            }

                            OutlinedButton(
                                onClick = { showTimePicker = true },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(timeFormatter.format(Date(scheduledTargetMillis)))
                            }
                        }
                    }

                    // Schedule Button
                    item {
                        Button(
                            onClick = {
                                ScheduledIconWorker.schedule(
                                    context = context,
                                    icon = selectedScheduleIcon,
                                    scheduledTimeMillis = scheduledTargetMillis
                                )
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Schedule Icon Switch")
                        }
                    }

                    // Scheduled WorkManager items list with SwipeToDismissBox
                    if (scheduledChanges.isNotEmpty()) {
                        item {
                            Spacer(Modifier.height(12.dp))
                            Text(
                                text = "Scheduled Changes (Swipe to Delete)",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        items(
                            items = scheduledChanges,
                            key = { it.workId }
                        ) { item ->
                            ScheduledChangeSwipeItem(
                                item = item,
                                formattedTime = dateTimeFormatter.format(Date(item.scheduledTimeMillis)),
                                onDismiss = {
                                    ScheduledIconWorker.cancel(context, item.workId)
                                }
                            )
                        }
                    }
                }
            }
        }

        // Material 3 DatePickerDialog
        if (showDatePicker) {
            val initialUtcMillis = remember(selectedYear, selectedMonth, selectedDay) {
                Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
                    set(Calendar.YEAR, selectedYear)
                    set(Calendar.MONTH, selectedMonth)
                    set(Calendar.DAY_OF_MONTH, selectedDay)
                    set(Calendar.HOUR_OF_DAY, 0)
                    set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }.timeInMillis
            }
            val datePickerState = rememberDatePickerState(initialSelectedDateMillis = initialUtcMillis)

            DatePickerDialog(
                onDismissRequest = { showDatePicker = false },
                confirmButton = {
                    TextButton(
                        onClick = {
                            datePickerState.selectedDateMillis?.let { utcMillis ->
                                val utcCal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
                                    timeInMillis = utcMillis
                                }
                                selectedYear = utcCal.get(Calendar.YEAR)
                                selectedMonth = utcCal.get(Calendar.MONTH)
                                selectedDay = utcCal.get(Calendar.DAY_OF_MONTH)
                            }
                            showDatePicker = false
                        }
                    ) {
                        Text("OK")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showDatePicker = false }) {
                        Text("Cancel")
                    }
                }
            ) {
                DatePicker(state = datePickerState)
            }
        }

        // Material 3 TimePicker Dialog
        if (showTimePicker) {
            val timePickerState = rememberTimePickerState(
                initialHour = selectedHour,
                initialMinute = selectedMinute,
                is24Hour = DateFormat.is24HourFormat(context)
            )

            AlertDialog(
                onDismissRequest = { showTimePicker = false },
                title = { Text("Select Time") },
                text = {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        TimePicker(state = timePickerState)
                    }
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            selectedHour = timePickerState.hour
                            selectedMinute = timePickerState.minute
                            showTimePicker = false
                        }
                    ) {
                        Text("OK")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showTimePicker = false }) {
                        Text("Cancel")
                    }
                }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ScheduledChangeSwipeItem(
    item: ScheduledIconChange,
    formattedTime: String,
    onDismiss: () -> Unit
) {
    val dismissState = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            if (value == SwipeToDismissBoxValue.StartToEnd || value == SwipeToDismissBoxValue.EndToStart) {
                onDismiss()
                true
            } else {
                false
            }
        }
    )

    SwipeToDismissBox(
        state = dismissState,
        backgroundContent = {
            val alignment = when (dismissState.dismissDirection) {
                SwipeToDismissBoxValue.StartToEnd -> Alignment.CenterStart
                else -> Alignment.CenterEnd
            }
            Box(
                contentAlignment = alignment,
                modifier = Modifier
                    .fillMaxSize()
                    .clip(CardDefaults.shape)
                    .background(MaterialTheme.colorScheme.errorContainer)
                    .padding(horizontal = 20.dp)
            ) {
                Text(
                    text = "Delete",
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        modifier = Modifier.fillMaxWidth()
    ) {
        Card(
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant
            ),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                AppIconImage(
                    iconRes = item.icon.iconRes,
                    contentDescription = item.icon.displayName
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.icon.displayName,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = formattedTime,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = item.state.name,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}
