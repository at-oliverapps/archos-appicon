package io.oliverapps.archos.appiconswitcher

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import io.oliverapps.archos.appicon.generated.GeneratedAppIcons
import io.oliverapps.archos.appicon.runtime.AppIconManager
import io.oliverapps.archos.appiconswitcher.ui.theme.AppIconSwitcherDemoTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            AppIconSwitcherDemoTheme {
                App()
            }
        }
    }
}

@Composable
fun App(modifier: Modifier = Modifier) {

    val context = LocalContext.current
    val icons = GeneratedAppIcons.all
    var activeIcon by remember {
        mutableStateOf(AppIconManager.getActiveIcon(context, icons) ?: GeneratedAppIcons.default)
    }

    Surface(modifier = modifier) {
        LazyColumn(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
            modifier = Modifier.fillMaxSize(),
            content = {

                items(items = icons, key = { it.id }) { icon ->

                    ToggleButton(
                        buttonSize = ToggleButtonSize.Medium,
                        checked = activeIcon.id == icon.id,
                        onCheckedChange = {
                            AppIconManager.switchIcon(
                                context = context,
                                allIcons = icons,
                                targetIcon = icon,
                                postpone = true
                            )
                            activeIcon = AppIconManager.getActiveIcon(context, icons) ?: icon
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
                    Spacer(Modifier.height(16.dp))
                    OutlinedButton(
                        onClick = {
                            AppIconManager.revertToDefault(
                                context = context,
                                postpone = true
                            )
                            activeIcon = AppIconManager.getActiveIcon(context, icons) ?: GeneratedAppIcons.default
                        }
                    ) {
                        Text("Revert to Default")
                    }
                }

            }
        )
    }

}