package io.oliverapps.archos.appiconswitcher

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
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonSize
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import io.oliverapps.archos.appicon.generated.GeneratedAppIcons
import io.oliverapps.archos.appicon.runtime.AppIconManager
import io.oliverapps.archos.appiconswitcher.ui.theme.AppIconSwitcherDemoTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun App(modifier: Modifier = Modifier) {

    val toggleButtonHeight = ToggleButtonSize.Medium
    val buttonHeight = toggleButtonHeight.height

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val icons = GeneratedAppIcons.all

    var activeIcon by remember {
        mutableStateOf(AppIconManager.currentIcon ?: GeneratedAppIcons.default)
    }

    // Sync activeIcon when the app returns to the foreground (without triggering a redundant switch)
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                AppIconManager.currentIcon?.let { current ->
                    if (activeIcon.id != current.id) {
                        activeIcon = current
                    }
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    var freeze by rememberSaveable {
        mutableStateOf(AppIconManager.lockIconSwitching)
    }

    LaunchedEffect(freeze) {
        AppIconManager.lockIconSwitching = freeze
    }

    var showScheduleSheet by rememberSaveable {
        mutableStateOf(false)
    }

    // Observe scheduled WorkManager icon changes
    val scheduledChanges by remember(context) {
        ScheduledIconWorker.observeScheduledChanges(context)
    }.collectAsState(initial = emptyList())

    // Refresh activeIcon when a scheduled worker finishes
    LaunchedEffect(scheduledChanges.size) {
        AppIconManager.currentIcon?.let { current ->
            if (activeIcon.id != current.id) {
                activeIcon = current
            }
        }
    }

    val dateTimeFormatter = remember { SimpleDateFormat("MMM d, yyyy • HH:mm", Locale.getDefault()) }

    AppIconSwitcherDemoTheme {
        Scaffold(
            modifier = modifier.fillMaxSize(),
            floatingActionButton = {
                ExtendedFloatingActionButton(
                    onClick = { showScheduleSheet = true }
                ) {
                    Text("+ Add Schedule")
                }
            }
        ) { innerPadding ->
            Surface(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                LazyColumn(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
                    contentPadding = PaddingValues(
                        start = 20.dp,
                        top = 24.dp,
                        end = 20.dp,
                        bottom = 96.dp
                    ),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(items = icons, key = { it.id }) { icon ->
                        ToggleButton(
                            buttonSize = toggleButtonHeight,
                            checked = activeIcon.id == icon.id,
                            onCheckedChange = {
                                activeIcon = icon
                                AppIconManager.currentIcon = icon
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
                        Spacer(Modifier.height(0.dp))
                    }

                    item {
                        OutlinedButton(
                            modifier = Modifier.height(buttonHeight),
                            onClick = {
                                activeIcon = GeneratedAppIcons.default
                                AppIconManager.currentIcon = null
                            }
                        ) {
                            Text("Revert to Default", style = ButtonDefaults.textStyleFor(buttonHeight))
                        }
                    }

                    item {
                        Spacer(Modifier.height(0.dp))
                    }

                    item {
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

                    // Scheduled WorkManager items list with SwipeToDismissBox
                    if (scheduledChanges.isNotEmpty()) {
                        item {
                            HorizontalDivider(modifier = Modifier.padding(vertical = 16.dp))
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

        if (showScheduleSheet) {
            ScheduleIconChangeBottomSheet(
                onDismissRequest = { showScheduleSheet = false },
                onSchedule = { icon, scheduledTimeMillis ->
                    ScheduledIconWorker.schedule(
                        context = context,
                        icon = icon,
                        scheduledTimeMillis = scheduledTimeMillis
                    )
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
