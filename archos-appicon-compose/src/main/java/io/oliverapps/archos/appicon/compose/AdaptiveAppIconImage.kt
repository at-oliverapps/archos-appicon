package io.oliverapps.archos.appicon.compose

import android.graphics.Canvas
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.graphics.createBitmap

/**
 * Renders an Android launcher icon resource ([iconRes]) with its system adaptive icon mask applied
 * (matching the device's OEM launcher icon shape, such as circle, squircle, or rounded square).
 *
 * For an unmasked variant that you can clip to a custom shape yourself (e.g. `Modifier.clip(RoundedCornerShape(12.dp))`),
 * use [AppIconImage] instead.
 *
 * ### Example Usage:
 * ```kotlin
 * AdaptiveAppIconImage(
 *     iconRes = appIcon.iconRes,
 *     contentDescription = appIcon.displayName,
 *     size = 24.dp
 * )
 * ```
 *
 * @param iconRes The `@DrawableRes` or `@MipmapRes` integer resource ID of the launcher icon.
 * @param contentDescription Text used by accessibility services to describe this icon.
 * @param modifier [Modifier] to be applied to the rendered [Image].
 * @param size The target width and height of the rendered icon. Defaults to `24.dp` (`ButtonDefaults.IconSize`).
 *
 * @see AppIconImage
 */
@Composable
fun AdaptiveAppIconImage(
    @DrawableRes iconRes: Int,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    size: Dp = 24.dp
) {
    val context = LocalContext.current
    val bitmap = remember(iconRes) {
        val drawable = ContextCompat.getDrawable(context, iconRes) ?: return@remember null
        val width = if (drawable.intrinsicWidth > 0) drawable.intrinsicWidth else 96
        val height = if (drawable.intrinsicHeight > 0) drawable.intrinsicHeight else 96

        val bmp = createBitmap(width, height)
        val canvas = Canvas(bmp)
        drawable.setBounds(0, 0, canvas.width, canvas.height)
        drawable.draw(canvas)
        bmp.asImageBitmap()
    }

    bitmap?.let {
        Image(
            bitmap = it,
            contentDescription = contentDescription,
            modifier = modifier.size(size)
        )
    }
}
