package io.oliverapps.archos.appiconswitcher.components

import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.oliverapps.archos.appicon.compose.AdaptiveAppIconImage
import io.oliverapps.archos.appicon.runtime.AppIcon

@Composable
fun AppIconToggleButton(
    appIcon: AppIcon,
    checked: Boolean,
    modifier: Modifier = Modifier,
    toggleButtonSize: ToggleButtonSize = ToggleButtonSize.Medium,
    onCheckedChange: (Boolean) -> Unit
) = ToggleButton(
    modifier = modifier,
    buttonSize = toggleButtonSize,
    checked = checked,
    onCheckedChange = onCheckedChange,
    icon = {
        AdaptiveAppIconImage(appIcon.iconRes, appIcon.displayName)
    },
    content = {
        Text(appIcon.displayName)
    }
)