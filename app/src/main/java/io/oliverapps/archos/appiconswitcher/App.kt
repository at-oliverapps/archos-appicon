package io.oliverapps.archos.appiconswitcher

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.ToggleButtonSize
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import io.oliverapps.archos.appicon.runtime.AppIconManager
import io.oliverapps.archos.appiconswitcher.scheduling.ScheduleIconChangeBottomSheet
import io.oliverapps.archos.appiconswitcher.scheduling.ScheduleListItemWithSwipeActions
import io.oliverapps.archos.appiconswitcher.ui.theme.AppIconSwitcherDemoTheme

@Composable
fun App(modifier: Modifier = Modifier) {

    val toggleButtonHeight = ToggleButtonSize.Medium
    val buttonHeight = toggleButtonHeight.height

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val icons = AppIconManager.icons

    var activeIcon by remember {
        mutableStateOf(AppIconManager.currentIcon)
    }

    // Sync activeIcon when the app returns to the foreground
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                activeIcon = AppIconManager.currentIcon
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
        activeIcon = AppIconManager.currentIcon
    }

    AppIconSwitcherDemoTheme {
        Scaffold(
            modifier = modifier.fillMaxSize(),
            floatingActionButton = {
                ExtendedFloatingActionButton(
                    onClick = { showScheduleSheet = true }
                ) {
                    Text("New Schedule")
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
                    contentPadding = PaddingValues(16.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(items = icons, key = { it.id }) { icon ->
                        ToggleButton(
                            buttonSize = toggleButtonHeight,
                            checked = activeIcon?.id == icon.id,
                            onCheckedChange = {
                                AppIconManager.currentIcon = icon
                                activeIcon = AppIconManager.currentIcon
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
                            shapes = ButtonDefaults.shapesFor(buttonHeight),
                            modifier = Modifier.height(buttonHeight),
                            onClick = {
                                AppIconManager.currentIcon = null
                                activeIcon = AppIconManager.currentIcon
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
                            shapes = ToggleButtonDefaults.shapesFor(toggleButtonHeight),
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
                            ScheduleListItemWithSwipeActions(item = item) {
                                ScheduledIconWorker.cancel(context, item.workId)
                            }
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
