package io.oliverapps.archos.appicon.compose

import android.graphics.Canvas
import android.graphics.drawable.AdaptiveIconDrawable
import android.os.Build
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
import kotlin.math.roundToInt

/**
 * Renders an **unmasked** variant of an Android launcher icon resource ([iconRes]) so you can
 * clip or shape it yourself using standard Compose modifiers (e.g. `Modifier.clip(RoundedCornerShape(8.dp))`
 * or `Modifier.clip(CircleShape)`).
 *
 * On Android 8.0+ (API 26+), when [iconRes] resolves to an [AdaptiveIconDrawable], this composable
 * draws its `background` and `foreground` layers directly without applying the OEM system mask,
 * cropping out the outer 25% adaptive safe-zone inset so the unmasked square fills the entire bounds
 * at the exact same visual scale as a masked icon.
 *
 * If you want the icon rendered with the device's native OEM launcher mask applied automatically,
 * use [AdaptiveAppIconImage] instead.
 *
 * ### Example Usage:
 * ```kotlin
 * AppIconImage(
 *     iconRes = appIcon.iconRes,
 *     contentDescription = appIcon.displayName,
 *     size = 40.dp,
 *     modifier = Modifier.clip(RoundedCornerShape(10.dp))
 * )
 * ```
 *
 * @param iconRes The `@DrawableRes` or `@MipmapRes` integer resource ID of the launcher icon.
 * @param contentDescription Text used by accessibility services to describe this icon.
 * @param modifier [Modifier] to be applied to the rendered [Image] (such as `Modifier.clip(...)`).
 * @param size The target width and height of the rendered icon. Defaults to `24.dp` (`ButtonDefaults.IconSize`).
 *
 * @see AdaptiveAppIconImage
 */
@Composable
fun AppIconImage(
    @DrawableRes iconRes: Int,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    size: Dp = 24.dp
) {
    val context = LocalContext.current
    val bitmap = remember(iconRes) {
        val drawable = ContextCompat.getDrawable(context, iconRes) ?: return@remember null
        val width = if (drawable.intrinsicWidth > 0) drawable.intrinsicWidth else 108
        val height = if (drawable.intrinsicHeight > 0) drawable.intrinsicHeight else 108

        val bmp = createBitmap(width, height)
        val canvas = Canvas(bmp)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && drawable is AdaptiveIconDrawable) {
            // AdaptiveIconDrawable layers are 108dp total with a 72dp visible viewport
            // (an extra 1/4 inset on each side of the visible bounds for launcher motion effects).
            val insetX = (width * AdaptiveIconDrawable.getExtraInsetFraction()).roundToInt()
            val insetY = (height * AdaptiveIconDrawable.getExtraInsetFraction()).roundToInt()

            drawable.background?.let { bg ->
                bg.setBounds(-insetX, -insetY, width + insetX, height + insetY)
                bg.draw(canvas)
            }
            drawable.foreground?.let { fg ->
                fg.setBounds(-insetX, -insetY, width + insetX, height + insetY)
                fg.draw(canvas)
            }
        } else {
            drawable.setBounds(0, 0, canvas.width, canvas.height)
            drawable.draw(canvas)
        }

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
