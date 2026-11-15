package io.oliverapps.archos.appicon.runtime

import android.app.Activity
import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.PowerManager
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

/**
 * Public runtime API for dynamic Android launcher icon switching, state querying, and auto-recovery.
 *
 * `AppIconManager` is completely zero-boilerplate: it automatically captures the application
 * [Context] at startup via [AppIconAutoRecoveryProvider] and automatically loads the generated icon
 * catalog from `GeneratedAppIcons`.
 *
 * ### Public API Surface:
 * 1. [icons] — Read-only list of all configured [AppIcon]s (auto-populated from `GeneratedAppIcons`).
 * 2. [defaultIcon] — The configured default [AppIcon] (`isDefault = true` in the Gradle DSL).
 * 3. [currentIcon] — Read the active icon, assign a new [AppIcon] to switch, or assign `null` to reset to [defaultIcon].
 * 4. [lockIconSwitching] — Set to `true` to freeze icon switches while users compose unsaved work, and `false` to unfreeze.
 *
 * ### Developer Cheat-Sheet:
 * ```kotlin
 * // 1. Reading all configured icons and the current icon
 * val allIcons = AppIconManager.icons
 * val activeIcon = AppIconManager.currentIcon
 *
 * // 2. Switching icon (safely postponed if in foreground, immediate if in background)
 * AppIconManager.currentIcon = GeneratedAppIcons.Red
 *
 * // 3. Resetting back to the default icon
 * AppIconManager.currentIcon = null
 * // Note: Reading AppIconManager.currentIcon immediately after setting null returns AppIconManager.defaultIcon!
 *
 * // 4. Freezing switches during critical/unsaved UI flow
 * DisposableEffect(Unit) {
 *     AppIconManager.lockIconSwitching = true
 *     onDispose {
 *         AppIconManager.lockIconSwitching = false
 *     }
 * }
 * ```
 */
object AppIconManager {

    private const val PREFS_NAME = "io.oliverapps.archos.appicon.prefs"
    private const val KEY_PENDING_TARGET = "pending_target_component"
    private const val KEY_PENDING_ALL_COMPONENTS = "pending_all_components"

    private val lifecycleRegistered = AtomicBoolean(false)
    private val startedActivityCount = AtomicInteger(0)
    private val switchingLocked = AtomicBoolean(false)

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var catalog: List<AppIcon> = emptyList()

    @Volatile
    private var pendingTargetComponent: String? = null

    @Volatile
    private var pendingAllComponents: Set<String>? = null

    /**
     * All [AppIcon]s configured in the `appIconSwitching { icons { ... } }` Gradle DSL,
     * in their declaration order.
     *
     * Automatically loads the generated `GeneratedAppIcons` registry on first access if not yet initialized.
     */
    val icons: List<AppIcon>
        get() = resolveCatalog()

    /**
     * The designated default [AppIcon] configured in the `appIconSwitching` Gradle DSL
     * (either the icon marked with `isDefault = true`, or the first declared icon).
     */
    val defaultIcon: AppIcon?
        get() {
            val all = resolveCatalog()
            return all.firstOrNull { it.isDefault } ?: all.firstOrNull()
        }

    /**
     * Gets or sets the active launcher icon across the application.
     *
     * - **Read (`get`)**: Returns the currently active (or pending) [AppIcon]. If an icon switch
     *   (or a reset via `currentIcon = null`) is currently queued while the user is in the app,
     *   this immediately returns the pending [AppIcon] (or [defaultIcon] when reset to `null`)
     *   so UI controls update instantaneously.
     * - **Write (`set(AppIcon)`)**: Queues an icon switch, postponed automatically until the user
     *   leaves the app if called while in the foreground, or applied immediately if the app is already
     *   running in the background (e.g. from a `WorkManager` worker or `BroadcastReceiver`).
     * - **Reset (`set(null)`)**: Reverts to the default launcher icon ([defaultIcon]) configured in the Gradle build script.
     *
     * ### Example (Compose UI):
     * ```kotlin
     * val icons = AppIconManager.icons
     * var activeIcon by remember {
     *     mutableStateOf(AppIconManager.currentIcon)
     * }
     *
     * // Switch to a selected icon:
     * AppIconManager.currentIcon = selectedIcon
     * activeIcon = AppIconManager.currentIcon
     *
     * // Reset to default using null:
     * OutlinedButton(
     *     onClick = {
     *         AppIconManager.currentIcon = null
     *         activeIcon = AppIconManager.currentIcon // Immediately resolves to the default AppIcon!
     *     }
     * ) {
     *     Text("Revert to Default")
     * }
     * ```
     */
    var currentIcon: AppIcon?
        get() {
            val all = resolveCatalog()
            val ctx = appContext ?: return all.firstOrNull { it.isDefault } ?: all.firstOrNull()
            val pending = getPendingTargetComponent(ctx)
            if (pending != null) {
                all.firstOrNull { it.componentClassName == pending }?.let { return it }
            }
            val activeNames = getActiveLauncherComponentNames(ctx.packageManager, ctx.packageName).toSet()
            return all.firstOrNull { it.componentClassName in activeNames }
                ?: all.firstOrNull { it.isDefault }
                ?: all.firstOrNull()
        }
        set(value) {
            val ctx = appContext ?: return
            val all = resolveCatalog()
            if (value != null) {
                switchIconInternal(ctx, all, value, postpone = true)
            } else {
                revertToDefaultInternal(ctx, all, postpone = true)
            }
        }

    /**
     * Locks or unlocks all launcher icon switches globally across the app process.
     *
     * Set `lockIconSwitching = true` when the user enters a critical flow with unsaved state
     * (for example, composing a calendar event or editing a note) so that even if the user
     * temporarily leaves the app (e.g. to copy text from Messages) while a midnight/weather background
     * job triggers an icon update, the app task in Android Recents will **not** be killed.
     *
     * Set `lockIconSwitching = false` once the user saves or exits that flow:
     * - If the app is already in the background, any queued icon switch is applied immediately.
     * - If the app is currently in the foreground, any queued icon switch will be applied as soon
     *   as the user voluntarily navigates away from the app.
     *
     * @see currentIcon
     */
    var lockIconSwitching: Boolean
        get() = switchingLocked.get()
        set(value) {
            switchingLocked.set(value)
            if (!value && !isAppInForeground()) {
                appContext?.let { ctx ->
                    if (isScreenInteractive(ctx)) {
                        applyPendingSwitchIfAny(ctx)
                    }
                }
            }
        }

    // --- Internal Wiring & Lifecycle Engine ---

    /**
     * Called automatically by [AppIconAutoRecoveryProvider] at process startup.
     */
    internal fun attachContext(context: Context) {
        val app = context.applicationContext as? Application
        if (app != null) {
            appContext = app
            ensureLifecycleRegistered(app)
        } else {
            appContext = context
        }
    }

    /**
     * Called automatically by `GeneratedAppIcons`'s `init` block when the generated registry class loads.
     */
    @JvmStatic
    fun registerCatalog(icons: List<AppIcon>) {
        catalog = icons
    }

    private fun resolveCatalog(): List<AppIcon> {
        if (catalog.isNotEmpty()) return catalog
        val candidates = listOf(
            "io.oliverapps.archos.appicon.generated.GeneratedAppIcons",
            "io.oliverapps.archos.appicon.runtime.GeneratedAppIcons"
        )
        for (className in candidates) {
            try {
                Class.forName(className)
                if (catalog.isNotEmpty()) return catalog
            } catch (_: Throwable) {
            }
        }
        return catalog
    }

    private fun switchIconInternal(
        context: Context,
        allIcons: List<AppIcon>,
        targetIcon: AppIcon,
        postpone: Boolean
    ) {
        val pm = context.packageManager
        val pkg = context.packageName
        val allComponentNames = allIcons.map { it.componentClassName }.toSet()

        val shouldDefer = switchingLocked.get() || (postpone && isAppInForeground())
        if (shouldDefer) {
            val activeNames = getActiveLauncherComponentNames(pm, pkg)
            if (activeNames.size == 1 && activeNames.single() == targetIcon.componentClassName) {
                clearPendingSwitch(context)
                return
            }
            savePendingSwitch(context, targetIcon.componentClassName, allComponentNames)
            return
        }

        clearPendingSwitch(context)
        applyComponentSwitch(pm, pkg, targetIcon.componentClassName, allComponentNames)
    }

    private fun revertToDefaultInternal(
        context: Context,
        allIcons: List<AppIcon>,
        postpone: Boolean
    ) {
        val pm = context.packageManager
        val pkg = context.packageName
        val defaultComponent = allIcons.firstOrNull { it.isDefault }?.componentClassName
            ?: resolveDefaultComponentName(pm, pkg)
            ?: return
        val allComponentNames = allIcons.map { it.componentClassName }.toSet().ifEmpty { null }

        val shouldDefer = switchingLocked.get() || (postpone && isAppInForeground())
        if (shouldDefer) {
            val activeNames = getActiveLauncherComponentNames(pm, pkg)
            if (activeNames.size == 1 && activeNames.single() == defaultComponent) {
                clearPendingSwitch(context)
                return
            }
            savePendingSwitch(context, defaultComponent, allComponentNames)
            return
        }

        clearPendingSwitch(context)
        applyComponentSwitch(pm, pkg, defaultComponent, allComponentNames)
    }

    internal fun isAppInForeground(): Boolean = startedActivityCount.get() > 0

    internal fun ensureLifecycleRegistered(app: Application) {
        if (!lifecycleRegistered.compareAndSet(false, true)) return

        val prefs = app.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        pendingTargetComponent = prefs.getString(KEY_PENDING_TARGET, null)
        pendingAllComponents = prefs.getStringSet(KEY_PENDING_ALL_COMPONENTS, null)

        app.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {}
            override fun onActivityStarted(activity: Activity) {
                startedActivityCount.incrementAndGet()
            }
            override fun onActivityResumed(activity: Activity) {}
            override fun onActivityPaused(activity: Activity) {}
            override fun onActivityStopped(activity: Activity) {
                val remaining = startedActivityCount.decrementAndGet().coerceAtLeast(0)
                startedActivityCount.set(remaining)

                // Only apply the postponed icon switch when:
                // 1. All visible activities have stopped (remaining == 0)
                // 2. It is not a configuration change (rotation/theme change)
                // 3. No critical UI flow has locked icon switching via AppIconManager.lockIconSwitching = true
                // 4. The screen is interactive (user navigated away rather than screen timing out)
                if (
                    remaining == 0 &&
                    !activity.isChangingConfigurations &&
                    !switchingLocked.get() &&
                    isScreenInteractive(activity)
                ) {
                    applyPendingSwitchIfAny(activity.applicationContext)
                }
            }
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}
            override fun onActivityDestroyed(activity: Activity) {}
        })
    }

    private fun isScreenInteractive(context: Context): Boolean {
        val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        return powerManager?.isInteractive ?: true
    }

    internal fun applyPendingSwitchIfAny(context: Context): Boolean {
        if (switchingLocked.get()) return false
        val target = getPendingTargetComponent(context) ?: return false
        val allComponents = pendingAllComponents
            ?: context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getStringSet(KEY_PENDING_ALL_COMPONENTS, null)
            ?: resolveCatalog().map { it.componentClassName }.toSet().ifEmpty { null }

        clearPendingSwitch(context)
        applyComponentSwitch(context.packageManager, context.packageName, target, allComponents)
        return true
    }

    private fun applyComponentSwitch(
        pm: PackageManager,
        pkg: String,
        targetComponent: String,
        allComponents: Set<String>?
    ) {
        val activeNames = getActiveLauncherComponentNames(pm, pkg)
        if (activeNames.size == 1 && activeNames.single() == targetComponent) return

        // On Android 14+ (API 34+), PackageManager.SYNCHRONOUS (flag 0x2) flushes component state
        // and updates LauncherApps caches synchronously before returning.
        val flags = if (android.os.Build.VERSION.SDK_INT >= 34) {
            PackageManager.DONT_KILL_APP or PackageManager.SYNCHRONOUS
        } else {
            PackageManager.DONT_KILL_APP
        }

        val defaultComponent = resolveDefaultComponentName(pm, pkg)
        val targetState = if (targetComponent == defaultComponent) {
            // The default alias has android:enabled="true" in AndroidManifest.xml.
            // Restoring it to COMPONENT_ENABLED_STATE_DEFAULT returns PackageManager to its clean
            // manifest-defined state (while still fall-backing to ENABLED if needed).
            PackageManager.COMPONENT_ENABLED_STATE_DEFAULT
        } else {
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED
        }

        // Enable target component first to prevent zero enabled components
        pm.setComponentEnabledSetting(
            ComponentName(pkg, targetComponent),
            targetState,
            flags
        )

        // Ensure the target actually resolved as enabled (in case DEFAULT wasn't enabled in manifest)
        if (targetState == PackageManager.COMPONENT_ENABLED_STATE_DEFAULT &&
            targetComponent !in getActiveLauncherComponentNames(pm, pkg)
        ) {
            pm.setComponentEnabledSetting(
                ComponentName(pkg, targetComponent),
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                flags
            )
        }

        // Disable all other known or currently active components
        val toDisable = (allComponents.orEmpty() + activeNames).filter { it != targetComponent }
        toDisable.forEach { componentName ->
            pm.setComponentEnabledSetting(
                ComponentName(pkg, componentName),
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                flags
            )
        }
    }

    private fun getPendingTargetComponent(context: Context): String? {
        pendingTargetComponent?.let { return it }
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val stored = prefs.getString(KEY_PENDING_TARGET, null)
        if (stored != null) {
            pendingTargetComponent = stored
            pendingAllComponents = prefs.getStringSet(KEY_PENDING_ALL_COMPONENTS, null)
        }
        return stored
    }

    private fun savePendingSwitch(context: Context, targetComponent: String, allComponents: Set<String>?) {
        pendingTargetComponent = targetComponent
        pendingAllComponents = allComponents
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_PENDING_TARGET, targetComponent)
            .apply {
                if (allComponents != null) putStringSet(KEY_PENDING_ALL_COMPONENTS, allComponents)
                else remove(KEY_PENDING_ALL_COMPONENTS)
            }
            .apply()
    }

    private fun clearPendingSwitch(context: Context) {
        pendingTargetComponent = null
        pendingAllComponents = null
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .remove(KEY_PENDING_TARGET)
            .remove(KEY_PENDING_ALL_COMPONENTS)
            .apply()
    }

    internal fun getActiveLauncherComponentNames(pm: PackageManager, pkg: String): List<String> {
        val launcherIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
            setPackage(pkg)
        }
        return pm.queryIntentActivities(launcherIntent, 0).map { it.activityInfo.name }
    }

    internal fun resolveDefaultComponentName(pm: PackageManager, pkg: String): String? {
        val appInfo = pm.getApplicationInfo(pkg, PackageManager.GET_META_DATA)
        val configuredDefault = appInfo.metaData
            ?.getString(AppIconAutoRecoveryProvider.META_DEFAULT_COMPONENT)
            ?.takeIf { it.isNotBlank() }

        if (configuredDefault != null) return configuredDefault

        val packageInfo = pm.getPackageInfo(
            pkg,
            PackageManager.GET_ACTIVITIES or PackageManager.MATCH_DISABLED_COMPONENTS
        )
        val aliases = packageInfo.activities?.filter { it.targetActivity != null }.orEmpty()
        return (aliases.firstOrNull { it.enabled }
            ?: aliases.firstOrNull()
            ?: packageInfo.activities?.firstOrNull())?.name
    }
}
