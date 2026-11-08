package io.oliverapps.archos.appicon.plugin

import org.gradle.api.GradleException
import org.w3c.dom.Document
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import javax.xml.transform.OutputKeys
import javax.xml.transform.TransformerFactory
import javax.xml.transform.dom.DOMSource
import javax.xml.transform.stream.StreamResult

/**
 * Low-level DOM XML manifest transformer, decoupled from Gradle task execution for direct unit testability.
 *
 * Responsibilities:
 * 1. Parses the merged `AndroidManifest.xml` DOM.
 * 2. Scans for the `<activity>` element declaring `android.intent.action.MAIN` and `android.intent.category.LAUNCHER`.
 * 3. Strips the launcher category from the activity's intent filter, leaving other actions/categories (e.g. Leanback) intact.
 * 4. Resolves the target activity's fully qualified class name according to Android platform conventions.
 * 5. Injects `<meta-data android:name="io.oliverapps.archos.appicon.DEFAULT_COMPONENT" ... />` under `<application>`.
 * 6. Appends one `<activity-alias>` element per configured icon pointing to the launcher activity, with only the
 *    default icon enabled initially (`android:enabled="true"`).
 * 7. Pretty-prints the transformed DOM XML into the destination file.
 */
internal object ManifestIconTransformer {

    const val ANDROID_NS = "http://schemas.android.com/apk/res/android"
    const val META_DEFAULT_COMPONENT = "io.oliverapps.archos.appicon.DEFAULT_COMPONENT"
    private const val ACTION_MAIN = "android.intent.action.MAIN"
    private const val CATEGORY_LAUNCHER = "android.intent.category.LAUNCHER"
    private const val CATEGORY_DEFAULT = "android.intent.category.DEFAULT"

    /**
     * Transformation outcome containing the fully qualified class name of the discovered launcher activity.
     */
    class Result(val targetActivity: String)

    /**
     * Transforms the merged manifest [input] file and writes the modified XML to [output].
     *
     * @param input The merged `AndroidManifest.xml` input file.
     * @param output The output file where the updated manifest will be written.
     * @param namespace The variant's package namespace used to resolve relative activity names.
     * @param icons The list of configured app icon entries.
     * @return [Result] containing the resolved target launcher activity class name.
     */
    fun transform(
        input: File,
        output: File,
        namespace: String,
        icons: List<IconConfigInput>
    ): Result {
        val defaultIcon = icons.validateAndResolveDefault()

        val doc = DocumentBuilderFactory.newInstance()
            .apply { isNamespaceAware = true }
            .newDocumentBuilder()
            .parse(input)
        doc.documentElement.normalize()

        val result = transform(doc, namespace, icons, defaultIcon)

        output.parentFile.mkdirs()
        TransformerFactory.newInstance().newTransformer().apply {
            setOutputProperty(OutputKeys.INDENT, "yes")
            setOutputProperty("{http://xml.apache.org/xslt}indent-amount", "4")
        }.transform(DOMSource(doc), StreamResult(output))
        return result
    }

    private fun transform(
        doc: Document,
        namespace: String,
        icons: List<IconConfigInput>,
        defaultIcon: IconConfigInput
    ): Result {
        val manifest = doc.documentElement
        val application = manifest.childElements("application").firstOrNull()
            ?: throw GradleException("AppIconPlugin: <application> tag not found in the merged manifest.")

        // The variant namespace is what Android uses to resolve relative class names. The
        // manifest `package` attribute is the applicationId in merged manifests and can differ
        // (applicationIdSuffix, flavors), so it is only a fallback.
        val basePackage = namespace.ifBlank { manifest.getAttribute("package") }

        var targetActivity: String? = null
        for (activity in application.childElements("activity")) {
            val launcherFilter = activity.childElements("intent-filter").firstOrNull { it.isMainLauncherFilter() }
                ?: continue
            targetActivity = resolveClassName(activity.androidAttr("name"), basePackage)
            removeLauncherEntryPoint(activity, launcherFilter)
            break
        }

        if (targetActivity == null) {
            throw GradleException(
                "AppIconPlugin: no <activity> with a MAIN/LAUNCHER intent-filter found in the merged manifest."
            )
        }

        val defaultAliasName = "$targetActivity${defaultIcon.key}"

        // Record the exact default alias class name in <application> metadata so runtime
        // auto-recovery always knows which component is the configured default icon.
        application.childElements("meta-data")
            .filter { it.androidAttr("name") == META_DEFAULT_COMPONENT }
            .forEach { application.removeChild(it) }
        val defaultMeta = doc.createElement("meta-data").apply {
            setAttributeNS(ANDROID_NS, "android:name", META_DEFAULT_COMPONENT)
            setAttributeNS(ANDROID_NS, "android:value", defaultAliasName)
        }
        application.appendChild(defaultMeta)

        icons.forEach { icon ->
            val alias = doc.createElement("activity-alias").apply {
                setAttributeNS(ANDROID_NS, "android:name", "$targetActivity${icon.key}")
                setAttributeNS(ANDROID_NS, "android:targetActivity", targetActivity)
                setAttributeNS(ANDROID_NS, "android:enabled", (icon == defaultIcon).toString())
                setAttributeNS(ANDROID_NS, "android:exported", "true")
                setAttributeNS(ANDROID_NS, "android:icon", icon.iconRes)
                if (icon.roundIconRes.isNotEmpty()) {
                    setAttributeNS(ANDROID_NS, "android:roundIcon", icon.roundIconRes)
                }
            }
            val filter = doc.createElement("intent-filter").apply {
                appendChild(doc.createElement("action").apply {
                    setAttributeNS(ANDROID_NS, "android:name", ACTION_MAIN)
                })
                appendChild(doc.createElement("category").apply {
                    setAttributeNS(ANDROID_NS, "android:name", CATEGORY_LAUNCHER)
                })
            }
            alias.appendChild(filter)
            application.appendChild(alias)
        }

        return Result(targetActivity)
    }

    /**
     * Resolves an `android:name` according to the Android platform specifications:
     * - `.MainActivity` / `.ui.MainActivity` → relative to the variant namespace.
     * - `MainActivity` (no dot present)     → relative to the variant namespace.
     * - `com.example.MainActivity`          → already fully qualified; returned as-is.
     *
     * @param rawName The raw `android:name` attribute value from the manifest.
     * @param basePackage The variant namespace or manifest package name.
     * @return The fully qualified activity class name.
     * @throws GradleException if [rawName] is empty or if a relative name cannot be resolved.
     */
    fun resolveClassName(rawName: String, basePackage: String): String {
        val name = rawName.trim()
        if (name.isEmpty()) {
            throw GradleException("AppIconPlugin: the launcher <activity> has no android:name.")
        }
        val isRelative = name.startsWith(".") || !name.contains('.')
        if (!isRelative) return name
        if (basePackage.isBlank()) {
            throw GradleException(
                "AppIconPlugin: cannot resolve relative activity name '$name' because the variant has no namespace."
            )
        }
        return if (name.startsWith(".")) "$basePackage$name" else "$basePackage.$name"
    }

    /**
     * Drops only the LAUNCHER category, so other entries sharing the filter (e.g.
     * LEANBACK_LAUNCHER) survive. The filter itself is removed if nothing meaningful is left.
     */
    private fun removeLauncherEntryPoint(activity: Element, filter: Element) {
        filter.childElements("category")
            .filter { it.androidAttr("name") == CATEGORY_LAUNCHER }
            .forEach { filter.removeChild(it) }

        val remaining = filter.childElements()
        val onlyMainLeft = remaining.all { child ->
            when (child.tagName) {
                "action" -> child.androidAttr("name") == ACTION_MAIN
                "category" -> child.androidAttr("name") == CATEGORY_DEFAULT
                else -> false
            }
        }
        if (onlyMainLeft) activity.removeChild(filter)
    }

    private fun Element.isMainLauncherFilter(): Boolean =
        childElements("action").any { it.androidAttr("name") == ACTION_MAIN } &&
            childElements("category").any { it.androidAttr("name") == CATEGORY_LAUNCHER }

    private fun Element.androidAttr(localName: String): String =
        getAttributeNS(ANDROID_NS, localName).ifEmpty { getAttribute("android:$localName") }

    /** Direct children only; getElementsByTagName would also match nested elements. */
    private fun Element.childElements(tagName: String? = null): List<Element> {
        val nodes = childNodes
        return (0 until nodes.length)
            .map { nodes.item(it) }
            .filterIsInstance<Element>()
            .filter { tagName == null || it.tagName == tagName }
    }
}
