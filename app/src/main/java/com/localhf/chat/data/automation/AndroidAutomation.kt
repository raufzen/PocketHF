package com.localhf.chat.data.automation

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Path
import android.graphics.Rect
import android.os.Bundle
import android.provider.Settings
import android.view.accessibility.AccessibilityNodeInfo
import com.localhf.chat.data.device.DeviceAccess
import com.localhf.chat.data.device.DeviceAccessMode
import kotlinx.coroutines.delay
import java.util.concurrent.ConcurrentHashMap

/**
 * Coordinates Android UI inspection and gestures through [AutomationAccessibilityService],
 * with optional Shizuku/Root shell helpers for enabling the service or inspecting packages.
 */
object AndroidAutomation {

    private val nodeMap = ConcurrentHashMap<String, AccessibilityNodeInfo>()

    private fun component(context: Context) =
        ComponentName(context, AutomationAccessibilityService::class.java)

    fun isServiceRunning(): Boolean = AutomationAccessibilityService.instance != null

    fun isServiceEnabledInSettings(context: Context): Boolean {
        val enabled = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ).orEmpty()
        val cmp = component(context)
        return enabled.split(':').any {
            it.equals(cmp.flattenToString(), ignoreCase = true) ||
                it.equals(cmp.flattenToShortString(), ignoreCase = true)
        }
    }

    fun openAccessibilitySettings(context: Context) {
        val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
    }

    suspend fun enableViaPrivilegedShell(context: Context, mode: DeviceAccessMode): Result<Unit> {
        if (mode == DeviceAccessMode.SANDBOX) {
            return Result.failure(IllegalStateException("Select Shizuku or Root mode in Settings → Device Access first."))
        }
        val name = component(context).flattenToString()
        val read = DeviceAccess.runDeviceShell(mode, "settings get secure enabled_accessibility_services")
        if (read.exitCode != 0) {
            return Result.failure(IllegalStateException(read.output.ifBlank { "Could not read accessibility settings." }))
        }
        val list = read.output.trim().split(':').filter { it.isNotBlank() && it != "null" }.toMutableList()
        if (list.none { it.equals(name, ignoreCase = true) }) list += name
        DeviceAccess.runDeviceShell(mode, "settings put secure enabled_accessibility_services ${list.joinToString(":")}")
        DeviceAccess.runDeviceShell(mode, "settings put secure accessibility_enabled 1")
        repeat(15) {
            if (isServiceRunning()) return Result.success(Unit)
            delay(200L)
        }
        return if (isServiceRunning()) Result.success(Unit)
        else Result.failure(IllegalStateException("Enabled in secure settings; toggle PocketHF Automation if not active yet."))
    }

    fun dumpUiTree(): String {
        val svc = AutomationAccessibilityService.instance
            ?: return "Accessibility service is not running. Enable PocketHF Android Automation in Settings."
        val root = svc.rootInActiveWindow ?: return "No active window root available."
        nodeMap.clear()
        val out = StringBuilder()
        svc.foregroundPackage?.let { out.appendLine("Foreground: $it (${svc.foregroundClass.orEmpty()})") }
        var counter = 0
        fun visit(node: AccessibilityNodeInfo?, depth: Int) {
            if (node == null || counter >= 120) return
            val label = node.text?.toString()?.trim()?.take(60)
                ?: node.contentDescription?.toString()?.trim()?.take(60)
                ?: ""
            val clickable = node.isClickable || node.isEditable || node.isScrollable
            if (label.isNotEmpty() || clickable) {
                counter++
                val id = "e$counter"
                nodeMap[id] = node
                val rect = Rect()
                node.getBoundsInScreen(rect)
                val cls = node.className?.toString()?.substringAfterLast('.') ?: "View"
                val flags = buildList {
                    if (node.isClickable) add("click")
                    if (node.isEditable) add("edit")
                    if (node.isScrollable) add("scroll")
                }.joinToString(",")
                out.appendLine("$id [$cls ${rect.centerX()},${rect.centerY()}] ${if (flags.isNotEmpty()) "($flags) " else ""}\"$label\"")
            }
            for (i in 0 until node.childCount) {
                visit(node.getChild(i), depth + 1)
            }
        }
        visit(root, 0)
        return out.toString().ifBlank { "(No interactive or labeled UI elements found)" }
    }

    suspend fun tapElementOrCoords(elementId: String?, x: Float?, y: Float?): String {
        val svc = AutomationAccessibilityService.instance
            ?: return "Accessibility service is not running."
        if (!elementId.isNullOrBlank()) {
            val node = nodeMap[elementId.trim()] ?: return "Element '$elementId' not found. Run android_ui_tree first."
            val rect = Rect()
            node.getBoundsInScreen(rect)
            if (node.isClickable && node.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                svc.awaitUiIdle()
                return "Clicked $elementId at (${rect.centerX()}, ${rect.centerY()})"
            }
            val path = Path().apply { moveTo(rect.centerX().toFloat(), rect.centerY().toFloat()) }
            val ok = svc.dispatchSingleGesture(path, 60L)
            svc.awaitUiIdle()
            return if (ok) "Tapped $elementId at (${rect.centerX()}, ${rect.centerY()})" else "Failed to tap $elementId"
        }
        if (x != null && y != null) {
            val path = Path().apply { moveTo(x, y) }
            val ok = svc.dispatchSingleGesture(path, 60L)
            svc.awaitUiIdle()
            return if (ok) "Tapped ($x, $y)" else "Failed gesture tap at ($x, $y)"
        }
        return "Provide either elementId or (x, y) coordinates."
    }

    suspend fun typeText(elementId: String?, text: String): String {
        val svc = AutomationAccessibilityService.instance
            ?: return "Accessibility service is not running."
        val target = if (!elementId.isNullOrBlank()) {
            nodeMap[elementId.trim()] ?: return "Element '$elementId' not found."
        } else {
            svc.rootInActiveWindow?.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
                ?: return "No focused input field found. Provide elementId."
        }
        target.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        val ok = target.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
        svc.awaitUiIdle()
        return if (ok) "Entered ${text.length} chars" else "Failed to set text on target element"
    }

    suspend fun swipe(startX: Float, startY: Float, endX: Float, endY: Float, durationMs: Long = 350L): String {
        val svc = AutomationAccessibilityService.instance
            ?: return "Accessibility service is not running."
        val path = Path().apply {
            moveTo(startX, startY)
            lineTo(endX, endY)
        }
        val ok = svc.dispatchSingleGesture(path, durationMs)
        svc.awaitUiIdle()
        return if (ok) "Swiped ($startX,$startY) -> ($endX,$endY)" else "Swipe gesture cancelled"
    }

    suspend fun performGlobal(action: String): String {
        val svc = AutomationAccessibilityService.instance
            ?: return "Accessibility service is not running."
        val code = when (action.trim().lowercase()) {
            "back" -> AccessibilityService.GLOBAL_ACTION_BACK
            "home" -> AccessibilityService.GLOBAL_ACTION_HOME
            "recents" -> AccessibilityService.GLOBAL_ACTION_RECENTS
            "notifications" -> AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS
            else -> return "Unknown global action '$action'. Use back, home, recents, or notifications."
        }
        val ok = svc.performGlobalAction(code)
        svc.awaitUiIdle()
        return if (ok) "Performed global action: $action" else "Global action failed"
    }

    fun launchApp(context: Context, packageName: String): String {
        val pkg = packageName.trim()
        val intent = context.packageManager.getLaunchIntentForPackage(pkg)
            ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            ?: return "No launchable activity found for package '$pkg'"
        return runCatching {
            context.startActivity(intent)
            "Launched $pkg"
        }.getOrElse { "Failed to launch $pkg: ${it.message}" }
    }
}
