package io.oliverapps.archos.appiconswitcher.components

import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

@Composable
fun FreezeToggleButton(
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
        Checkbox(
            colors = CheckboxDefaults.colors(
                checkedColor = MaterialTheme.colorScheme.onPrimary,
                checkmarkColor = MaterialTheme.colorScheme.primary
            ),
            checked = checked,
            onCheckedChange = null
        )
    },
    content = {
        Text("Freeze Switching")
    }
)