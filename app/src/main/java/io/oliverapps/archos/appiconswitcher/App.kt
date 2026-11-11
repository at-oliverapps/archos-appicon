package io.oliverapps.archos.appiconswitcher

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import io.oliverapps.archos.appicon.generated.GeneratedAppIcons
import io.oliverapps.archos.appicon.runtime.AppIconManager
import io.oliverapps.archos.appiconswitcher.ui.theme.AppIconSwitcherDemoTheme

@Composable
fun App(modifier: Modifier = Modifier) {

    val toggleButtonHeight = ToggleButtonSize.Medium
    val buttonHeight = toggleButtonHeight.height

    val context = LocalContext.current
    val icons = GeneratedAppIcons.all

    var activeIcon by remember {
        mutableStateOf(AppIconManager.getActiveIcon(context, icons) ?: GeneratedAppIcons.default)
    }

    LaunchedEffect(activeIcon) {
        AppIconManager.switchIcon(
            context = context,
            allIcons = icons,
            targetIcon = activeIcon,
            postpone = true
        )
    }

    var freeze by rememberSaveable {
        mutableStateOf(AppIconManager.lockIconSwitching)
    }

    LaunchedEffect(freeze) {
        AppIconManager.lockIconSwitching = freeze
    }

    AppIconSwitcherDemoTheme {
        Surface(modifier = modifier) {
            LazyColumn(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
                modifier = Modifier.fillMaxSize(),
                content = {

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
                        Spacer(Modifier.height(0.dp))
                    }

                    item {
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
                                    colors = CheckboxDefaults.colors(checkedColor = MaterialTheme.colorScheme.onPrimary, checkmarkColor = MaterialTheme.colorScheme.primary),
                                    checked = freeze,
                                    onCheckedChange = null
                                )
                            },
                            content = {
                                Text("Freeze Switching")
                            }
                        )
                    }

                }
            )
        }
    }

}
