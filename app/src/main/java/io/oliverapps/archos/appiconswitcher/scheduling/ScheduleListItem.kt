package io.oliverapps.archos.appiconswitcher.scheduling

import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.oliverapps.archos.appicon.compose.AdaptiveAppIconImage
import io.oliverapps.archos.appiconswitcher.ScheduledIconChange
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ScheduleListItem(
    item: ScheduledIconChange,
    modifier: Modifier = Modifier
) {

    val dateTimeFormatter = remember { SimpleDateFormat("MMM d, yyyy • HH:mm", Locale.getDefault()) }

    ScheduleListItem(
        item = item,
        formattedTime = dateTimeFormatter.format(Date(item.scheduledTimeMillis)),
        modifier = modifier
    )

}

@Composable
private fun ScheduleListItem(
    item: ScheduledIconChange,
    formattedTime: String,
    modifier: Modifier
) = ListItem(
    modifier = modifier,
    colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    leadingContent = {
        AdaptiveAppIconImage(
            iconRes = item.icon.iconRes,
            contentDescription = item.icon.displayName,
            size = 40.dp
        )
    },
    content = {
        Text(item.icon.displayName)
    },
    supportingContent = {
        Text(formattedTime)
    },
    trailingContent = {
        Text(item.state.name)
    }
)