package io.oliverapps.archos.appicon.runtime

import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.database.Cursor
import android.net.Uri

/**
 * Internal zero-boilerplate startup initializer and self-healing recovery provider.
 *
 * Registered in `AndroidManifest.xml` with high initialization order (`initOrder = 100`). Runs
 * automatically during app process creation before any `Activity` or `Application.onCreate` executes.
 *
 * ### Responsibilities:
 * 1. **Context Auto-Capture & Lifecycle Tracking**: Captures the application `Context` via
 *    [AppIconManager.attachContext] and wires `Application.ActivityLifecycleCallbacks` on startup
 *    so [AppIconManager.currentIcon] and [AppIconManager.lockIconSwitching] work without requiring
 *    manual initialization or a `Context` parameter.
 * 2. **Deterministic Fallback**: If an active `<activity-alias>` was deleted or renamed in an app update,
 *    queries the system launcher resolution; if zero launcher activities are enabled, immediately
 *    restores the default icon alias recorded in [META_DEFAULT_COMPONENT] metadata.
 * 3. **Duplicate Prevention**: If an app update introduces multiple active launcher aliases, keeps the
 *    user's explicitly enabled alias and disables the remainder to prevent duplicate launcher icons.
 */
class AppIconAutoRecoveryProvider : ContentProvider() {

    override fun onCreate(): Boolean {
        val ctx = context?.applicationContext ?: context ?: return true
        AppIconManager.attachContext(ctx)
        recoverIfNeeded(ctx)
        return true
    }

    override fun query(uri: Uri, p: Array<out String>?, s: String?, sa: Array<out String>?, o: String?): Cursor? = null
    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0

    companion object {
        /**
         * Manifest `<meta-data>` key pointing to the default `<activity-alias>` class name.
         * Injected into the merged manifest at build time by the ArchOS Gradle plugin.
         */
        const val META_DEFAULT_COMPONENT = "io.oliverapps.archos.appicon.DEFAULT_COMPONENT"

        internal fun recoverIfNeeded(context: Context) {
            val pm = context.packageManager
            val pkg = context.packageName

            try {
                // 1. Query what launcher activities the system can currently resolve for this app
                val activeNames = AppIconManager.getActiveLauncherComponentNames(pm, pkg)

                // 2. If NO launcher is currently active (e.g. an active alias was renamed or removed)
                if (activeNames.isEmpty()) {
                    val targetComponentName = AppIconManager.resolveDefaultComponentName(pm, pkg)
                    if (targetComponentName != null) {
                        pm.setComponentEnabledSetting(
                            ComponentName(pkg, targetComponentName),
                            PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                            PackageManager.DONT_KILL_APP
                        )
                    }
                } else if (activeNames.size > 1) {
                    // 3. If multiple launcher aliases are active (e.g. a new default icon was added in
                    //    an update while a user-selected alias was already explicitly enabled), keep
                    //    the user's explicitly enabled alias and disable the rest to prevent duplicate icons.
                    val explicitlyEnabled = activeNames.firstOrNull { name ->
                        pm.getComponentEnabledSetting(ComponentName(pkg, name)) ==
                            PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                    } ?: activeNames.first()

                    activeNames.filter { it != explicitlyEnabled }.forEach { name ->
                        pm.setComponentEnabledSetting(
                            ComponentName(pkg, name),
                            PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                            PackageManager.DONT_KILL_APP
                        )
                    }
                }
            } catch (_: Throwable) {
                // Fail silently; never crash app startup
            }
        }
    }
}

/**
 * Wakes the app immediately after an APK update ([Intent.ACTION_MY_PACKAGE_REPLACED]) so launcher
 * icon recovery runs right at install/update time even before the user opens the app.
 *
 * This ensures that if an active icon was renamed or removed in the new version, the home screen
 * icon is already healed back to the default icon before the user ever taps on it.
 */
class AppIconPackageReplacedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            AppIconManager.attachContext(context)
            AppIconAutoRecoveryProvider.recoverIfNeeded(context)
        }
    }
}