package io.oliverapps.archos.appiconswitcher.components

import androidx.compose.foundation.layout.height
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp

@Composable
fun ResetButton(
    modifier: Modifier = Modifier,
    buttonHeight: Dp = ButtonDefaults.MediumContainerHeight,
    onClick: () -> Unit
) = OutlinedButton(
    contentPadding = ButtonDefaults.contentPaddingFor(buttonHeight = buttonHeight),
    shapes = ButtonDefaults.shapesFor(buttonHeight),
    modifier = modifier.height(buttonHeight),
    onClick = onClick
) {
    Text("Revert to Default", style = ButtonDefaults.textStyleFor(buttonHeight))
}