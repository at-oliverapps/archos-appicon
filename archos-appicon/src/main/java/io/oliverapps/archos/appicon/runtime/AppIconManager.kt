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
 * `AppIconManager` coordinates with the compile-time ArchOS App Icon Gradle plugin, which registers
 * `<activity-alias>` entries and metadata in `AndroidManifest.xml`. It manages toggling components via
 * [PackageManager], ensuring:
 * 1. The app always has at least one active launcher icon entry point so launcher icons never vanish.
 * 2. Icon changes can be deferred until the user exits the app ([postpone] = `true`) to prevent
 *    launchers from abruptly terminating the foreground task.
 * 3. Icon switches can be frozen ([lockSwitching]`(true)`) while users compose unsaved work.
 * 4. Screen-off / lock events never kill foreground activities mid-thought.
 *
 * ### Basic Usage:
 * ```kotlin
 * // 1. Query all icons and current active icon
 * val icons = GeneratedAppIcons.all
 * val current = AppIconManager.getActiveIcon(context, icons) ?: GeneratedAppIcons.default
 *
 * // 2. Switch icon (postponed until user leaves the app)
 * AppIconManager.switchIcon(
 *     context = context,
 *     allIcons = icons,
 *     targetIcon = targetIcon,
 *     postpone = true
 * )
 *
 * // 3. Revert to default icon (e.g., when a subscription ends)
 * AppIconManager.revertToDefault(context, postpone = true)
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
    private var pendingTargetComponent: String? = null

    @Volatile
    private var pendingAllComponents: Set<String>? = null

    /**
     * Locks or unlocks all launcher icon switches globally across the app process.
     *
     * Call `AppIconManager.lockSwitching(true)` when the user enters a critical flow with unsaved
     * state (for example, composing a calendar event or editing a note) so that even if the user
     * temporarily leaves the app (e.g. to copy text from Messages) while a midnight/weather background
     * job triggers an icon update, the app task in Android Recents will **not** be killed.
     *
     * Call `AppIconManager.lockSwitching(false)` once the user saves or exits that flow:
     * - If the app is already in the background, any queued icon switch is applied immediately.
     * - If the app is currently in the foreground, any queued icon switch will be applied as soon
     *   as the user voluntarily navigates away from the app.
     *
     * ### Example in Jetpack Compose:
     * ```kotlin
     * @Composable
     * fun ComposeEventScreen(onSaved: () -> Unit) {
     *     // Automatically freeze icon switching while this screen is in the backstack
     *     DisposableEffect(Unit) {
     *         AppIconManager.lockSwitching(true)
     *         onDispose {
     *             AppIconManager.lockSwitching(false)
     *         }
     *     }
     *     // ... screen UI
     * }
     * ```
     *
     * ### Example in Android Activity:
     * ```kotlin
     * class EditEventActivity : ComponentActivity() {
     *     override fun onCreate(savedInstanceState: Bundle?) {
     *         super.onCreate(savedInstanceState)
     *         AppIconManager.lockSwitching(true)
     *     }
     *
     *     override fun onDestroy() {
     *         super.onDestroy()
     *         AppIconManager.lockSwitching(false)
     *     }
     * }
     * ```
     *
     * @param locked `true` to freeze all icon switches; `false` to unfreeze and process queued changes.
     * @see isSwitchingLocked
     * @see switchIcon
     */
    fun lockSwitching(locked: Boolean) {
        switchingLocked.set(locked)
        if (!locked && !isAppInForeground()) {
            appContext?.let { ctx ->
                if (isScreenInteractive(ctx)) {
                    applyPendingSwitchIfAny(ctx)
                }
            }
        }
    }

    /**
     * Returns `true` if icon switching is currently frozen via [lockSwitching]`(true)`.
     *
     * While locked, any call to [switchIcon] or [revertToDefault] is queued in memory and persisted
     * to disk, deferring execution until [lockSwitching]`(false)` is invoked.
     *
     * @return `true` if icon switching is locked, `false` otherwise.
     * @see lockSwitching
     */
    fun isSwitchingLocked(): Boolean = switchingLocked.get()

    /**
     * Switches the active launcher icon to [targetIcon] and disables all other aliases in [allIcons].
     *
     * If [postpone] is `true` and the user currently has the app open in the foreground, the
     * icon change is queued and applied the moment the user navigates away (e.g. presses Home,
     * swipes up, or switches apps with the screen on). This eliminates the Android platform issue
     * where disabling the currently active `<activity-alias>` immediately terminates the foreground task.
     *
     * If the app is already running in the background (such as inside a `WorkManager` worker or
     * `JobService`), the icon is changed immediately regardless of [postpone].
     *
     * ### Example (Settings Screen Icon Picker):
     * ```kotlin
     * AppIconManager.switchIcon(
     *     context = context,
     *     allIcons = GeneratedAppIcons.all,
     *     targetIcon = selectedIcon,
     *     postpone = true // Keeps the Settings screen open smoothly
     * )
     * ```
     *
     * ### Example (Background Weather / Calendar Worker):
     * ```kotlin
     * class WeatherWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
     *     override suspend fun doWork(): Result {
     *         val target = if (isRaining()) GeneratedAppIcons.Rainy else GeneratedAppIcons.Sunny
     *         AppIconManager.switchIcon(
     *             context = applicationContext,
     *             allIcons = GeneratedAppIcons.all,
     *             targetIcon = target,
     *             postpone = true // Won't interrupt the user if they happen to be in the app
     *         )
     *         return Result.success()
     *     }
     * }
     * ```
     *
     * @param context An Android [Context] (Activity, Service, Application, or Worker context).
     * @param allIcons The complete list of icons (usually `GeneratedAppIcons.all`).
     * @param targetIcon The [AppIcon] to activate as the new launcher icon.
     * @param postpone If `true`, defers the switch until the user leaves the app when in the foreground.
     *   Defaults to `false`.
     *
     * @see revertToDefault
     * @see lockSwitching
     * @see getActiveIcon
     */
    @JvmOverloads
    fun switchIcon(
        context: Context,
        allIcons: List<AppIcon>,
        targetIcon: AppIcon,
        postpone: Boolean = false
    ) {
        ensureLifecycleRegistered(context)
        val pm = context.packageManager
        val pkg = context.packageName
        val allComponentNames = allIcons.map { it.componentClassName }.toSet()

        val shouldDefer = switchingLocked.get() || (postpone && isAppInForeground())
        if (shouldDefer) {
            val activeNames = getActiveLauncherComponentNames(pm, pkg)
            if (activeNames.size == 1 && activeNames.single() == targetIcon.componentClassName) {
                // Target is already the real active component in PackageManager; cancel any queued switch.
                clearPendingSwitch(context)
                return
            }
            savePendingSwitch(
                context = context,
                targetComponent = targetIcon.componentClassName,
                allComponents = allComponentNames
            )
            return
        }

        clearPendingSwitch(context)
        applyComponentSwitch(
            pm = pm,
            pkg = pkg,
            targetComponent = targetIcon.componentClassName,
            allComponents = allComponentNames
        )
    }

    /**
     * Reverts the launcher icon back to the default icon configured with `isDefault = true` in
     * the Gradle build script (`appIconSwitching { icons { ... } }`).
     *
     * Reads the default component name directly from `AndroidManifest.xml` metadata injected at
     * compile time, so caller code does not need a reference to `GeneratedAppIcons`. This makes it
     * ideal for billing repositories, subscription verification workers, or push notification handlers.
     *
     * Safe to call repeatedly: if the default icon is already active, this is a no-op and avoids
     * unnecessary `PackageManager` IPC or launcher re-indexes.
     *
     * ### Example (Billing / Subscription Expiration):
     * ```kotlin
     * class SubscriptionManager(private val context: Context) {
     *     fun onSubscriptionExpired() {
     *         // Instantly restores the default icon if a premium icon was active
     *         AppIconManager.revertToDefault(context, postpone = true)
     *     }
     * }
     * ```
     *
     * @param context An Android [Context].
     * @param postpone If `true`, defers the switch until the user leaves the app if currently
     *   in the foreground. Defaults to `false`.
     *
     * @see isDefaultActive
     * @see switchIcon
     */
    @JvmOverloads
    fun revertToDefault(
        context: Context,
        postpone: Boolean = false
    ) {
        ensureLifecycleRegistered(context)
        val pm = context.packageManager
        val pkg = context.packageName

        val defaultComponent = resolveDefaultComponentName(pm, pkg) ?: return

        val shouldDefer = switchingLocked.get() || (postpone && isAppInForeground())
        if (shouldDefer) {
            val activeNames = getActiveLauncherComponentNames(pm, pkg)
            if (activeNames.size == 1 && activeNames.single() == defaultComponent) {
                clearPendingSwitch(context)
                return
            }
            savePendingSwitch(
                context = context,
                targetComponent = defaultComponent,
                allComponents = null
            )
            return
        }

        clearPendingSwitch(context)
        applyComponentSwitch(
            pm = pm,
            pkg = pkg,
            targetComponent = defaultComponent,
            allComponents = null
        )
    }

    /**
     * Overload of [revertToDefault] accepting explicit [allIcons] and [defaultIcon] references.
     *
     * Convenient when your UI already has [GeneratedAppIcons] in scope and wants strongly-typed
     * symmetry with [switchIcon].
     *
     * ### Example:
     * ```kotlin
     * OutlinedButton(
     *     onClick = {
     *         AppIconManager.revertToDefault(
     *             context = context,
     *             allIcons = GeneratedAppIcons.all,
     *             defaultIcon = GeneratedAppIcons.default,
     *             postpone = true
     *         )
     *     }
     * ) {
     *     Text("Reset Icon")
     * }
     * ```
     *
     * @param context An Android [Context].
     * @param allIcons List of all icons configured for the app.
     * @param defaultIcon The default [AppIcon] to restore.
     * @param postpone If `true`, defers the switch until the user leaves the app. Defaults to `false`.
     */
    @JvmOverloads
    fun revertToDefault(
        context: Context,
        allIcons: List<AppIcon>,
        defaultIcon: AppIcon,
        postpone: Boolean = false
    ) {
        switchIcon(
            context = context,
            allIcons = allIcons,
            targetIcon = defaultIcon,
            postpone = postpone
        )
    }

    /**
     * Returns `true` if the default app icon is currently active (or queued as a postponed switch).
     *
     * ### Example:
     * ```kotlin
     * val isUsingDefault = AppIconManager.isDefaultActive(context)
     * if (!isUsingDefault) {
     *     Badge { Text("Custom Icon Active") }
     * }
     * ```
     *
     * @param context An Android [Context].
     * @return `true` if the default icon is the sole active launcher entry point, `false` otherwise.
     * @see revertToDefault
     */
    fun isDefaultActive(context: Context): Boolean {
        val pm = context.packageManager
        val pkg = context.packageName
        val defaultComponent = resolveDefaultComponentName(pm, pkg) ?: return false

        val pending = getPendingTargetComponent(context)
        if (pending != null) {
            return pending == defaultComponent
        }

        val activeNames = getActiveLauncherComponentNames(pm, pkg)
        return activeNames.size == 1 && activeNames.single() == defaultComponent
    }

    /**
     * Returns the currently active [AppIcon] from [allIcons], or `null` if none matches.
     *
     * If an icon change was postponed while the app is in the foreground, this method immediately
     * returns the **queued** icon so UI controls (such as radio buttons, checkmarks, or toggle buttons)
     * update instantaneously without waiting for the user to leave the app.
     *
     * ### Example:
     * ```kotlin
     * val icons = GeneratedAppIcons.all
     * val active = AppIconManager.getActiveIcon(context, icons) ?: GeneratedAppIcons.default
     * Text("Current theme: ${active.displayName}")
     * ```
     *
     * @param context An Android [Context].
     * @param allIcons List of available [AppIcon] definitions.
     * @return The currently active (or pending) [AppIcon], or `null` if none matches.
     * @see switchIcon
     */
    fun getActiveIcon(context: Context, allIcons: List<AppIcon>): AppIcon? {
        val pending = getPendingTargetComponent(context)
        if (pending != null) {
            allIcons.firstOrNull { it.componentClassName == pending }?.let { return it }
        }

        val activeNames = getActiveLauncherComponentNames(context.packageManager, context.packageName).toSet()
        return allIcons.firstOrNull { it.componentClassName in activeNames }
    }

    internal fun isAppInForeground(): Boolean = startedActivityCount.get() > 0

    internal fun ensureLifecycleRegistered(context: Context) {
        val app = context.applicationContext as? Application ?: return
        appContext = app
        if (!lifecycleRegistered.compareAndSet(false, true)) return

        // Hydrate any persisted pending switch from a previous process death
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
                // 3. No critical UI flow has locked icon switching via AppIconManager.lockSwitching(true)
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

        clearPendingSwitch(context)
        applyComponentSwitch(
            pm = context.packageManager,
            pkg = context.packageName,
            targetComponent = target,
            allComponents = allComponents
        )
        return true
    }

    private fun applyComponentSwitch(
        pm: PackageManager,
        pkg: String,
        targetComponent: String,
        allComponents: Set<String>?
    ) {
        val activeNames = getActiveLauncherComponentNames(pm, pkg)
        if (activeNames.size == 1 && activeNames.single() == targetComponent) {
            return
        }

        // Enable target alias first so the app never has zero enabled launcher aliases
        pm.setComponentEnabledSetting(
            ComponentName(pkg, targetComponent),
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
            PackageManager.DONT_KILL_APP
        )

        // Disable all other known or currently active aliases
        val componentsToDisable = (allComponents.orEmpty() + activeNames).filter { it != targetComponent }
        componentsToDisable.forEach { componentName ->
            pm.setComponentEnabledSetting(
                ComponentName(pkg, componentName),
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                PackageManager.DONT_KILL_APP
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

    private fun savePendingSwitch(
        context: Context,
        targetComponent: String,
        allComponents: Set<String>?
    ) {
        pendingTargetComponent = targetComponent
        pendingAllComponents = allComponents
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_PENDING_TARGET, targetComponent)
            .apply {
                if (allComponents != null) {
                    putStringSet(KEY_PENDING_ALL_COMPONENTS, allComponents)
                } else {
                    remove(KEY_PENDING_ALL_COMPONENTS)
                }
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

        if (configuredDefault != null) {
            return configuredDefault
        }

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