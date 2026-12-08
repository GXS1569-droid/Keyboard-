package com.macroflow.core.accessibility

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.accessibility.AccessibilityNodeInfo
import com.macroflow.core.model.InsertionResult
import com.macroflow.core.model.SubmissionResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.lang.ref.WeakReference

/**
 * In-memory runtime bridge between MacroFlowAccessibilityService and :core:automation/:app.
 * Holds only transient service state and never persists or logs screen content.
 */
object AccessibilityServiceRegistry : AccessibilityNodeAccessor {

    private val _isConnected = MutableStateFlow(false)
    val isConnectedFlow: StateFlow<Boolean> = _isConnected.asStateFlow()

    @Volatile
    private var serviceRef: WeakReference<MacroFlowAccessibilityService>? = null

    @Volatile
    private var lastObservedForegroundPackage: String? = null

    private val transientNodeCache = LinkedHashMap<String, AccessibilityNodeInfo>()

    fun onServiceConnected(service: MacroFlowAccessibilityService) {
        serviceRef = WeakReference(service)
        _isConnected.value = true
    }

    fun onServiceDisconnected() {
        clearTransientNodes()
        serviceRef = null
        lastObservedForegroundPackage = null
        _isConnected.value = false
    }

    fun updateForegroundPackage(packageName: String?) {
        if (!packageName.isNullOrBlank()) {
            lastObservedForegroundPackage = packageName
        }
    }

    override fun isServiceConnected(): Boolean =
        _isConnected.value && serviceRef?.get() != null

    override fun currentForegroundPackage(): String? {
        val service = serviceRef?.get() ?: return null
        val rootPackage = runCatching { service.rootInActiveWindow?.packageName?.toString() }.getOrNull()
        return rootPackage ?: lastObservedForegroundPackage
    }

    override fun launchTargetApplication(packageName: String): Boolean {
        val service = serviceRef?.get() ?: return false
        val launchIntent = service.packageManager.getLaunchIntentForPackage(packageName) ?: return false
        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        return runCatching {
            service.startActivity(launchIntent)
            true
        }.getOrDefault(false)
    }

    override fun inspectActiveWindowNodes(expectedPackage: String): List<AccessibleNodeSnapshot> {
        clearTransientNodes()
        val service = serviceRef?.get() ?: return emptyList()
        val root = runCatching { service.rootInActiveWindow }.getOrNull() ?: return emptyList()
        val rootPkg = root.packageName?.toString()

        // Privacy rule: do not inspect windows belonging to unrelated apps
        if (rootPkg != expectedPackage) {
            return emptyList()
        }

        val snapshots = mutableListOf<AccessibleNodeSnapshot>()
        traverseNode(root, expectedPackage, snapshots)
        return snapshots
    }

    override fun focusNode(expectedPackage: String, nodeId: String): FocusAttemptResult {
        val service = serviceRef?.get()
            ?: return FocusAttemptResult.Failed("Accessibility service is not connected.")

        val currentRootPkg = runCatching { service.rootInActiveWindow?.packageName?.toString() }.getOrNull()
        if (currentRootPkg != expectedPackage) {
            clearTransientNodes()
            return FocusAttemptResult.Failed(
                "Target application left the foreground before focus (active: ${currentRootPkg ?: "none"})."
            )
        }

        val node = transientNodeCache[nodeId]
            ?: return FocusAttemptResult.Failed("Target input field reference expired or became unavailable.")

        val refreshed = runCatching { node.refresh() }.getOrDefault(false)
        if (!refreshed) {
            clearTransientNodes()
            return FocusAttemptResult.Failed("Target input field is no longer available in the active window.")
        }

        if (node.packageName?.toString() != expectedPackage) {
            clearTransientNodes()
            return FocusAttemptResult.Failed("Target field package mismatch detected before focus.")
        }

        if (!node.isEnabled || !node.isEditable || !node.isVisibleToUser || node.isPassword) {
            clearTransientNodes()
            return FocusAttemptResult.Failed("Target input field is no longer enabled, editable, or safe to target.")
        }

        val a11yFocused = if (node.isAccessibilityFocused) {
            true
        } else {
            runCatching { node.performAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS) }
                .getOrDefault(false)
        }

        val inputFocused = if (node.isFocused) {
            true
        } else if (node.isFocusable) {
            runCatching { node.performAction(AccessibilityNodeInfo.ACTION_FOCUS) }
                .getOrDefault(false)
        } else {
            false
        }

        val stillAvailable = runCatching { node.refresh() }.getOrDefault(false)
        return if (stillAvailable && (a11yFocused || inputFocused)) {
            FocusAttemptResult.Focused
        } else {
            FocusAttemptResult.Failed("Unable to acquire accessibility or input focus on the target field.")
        }
    }

    override fun insertText(
        expectedPackage: String,
        nodeId: String,
        text: String,
        preserveExistingText: Boolean
    ): TextInsertionAttemptResult {
        val service = serviceRef?.get()
            ?: return TextInsertionAttemptResult.Failed("Accessibility service is not connected.")

        val activePkg = runCatching { service.rootInActiveWindow?.packageName?.toString() }.getOrNull()
        if (activePkg != expectedPackage) {
            return TextInsertionAttemptResult.Failed(
                "Target application left foreground before insertion (active: ${activePkg ?: "none"})."
            )
        }

        val node = transientNodeCache[nodeId]
            ?: return TextInsertionAttemptResult.Failed("Target input field reference expired before text insertion.")

        if (!runCatching { node.refresh() }.getOrDefault(false)) {
            return TextInsertionAttemptResult.Failed("Target input field could not be refreshed before insertion.")
        }

        if (node.packageName?.toString() != expectedPackage || !node.isEnabled || !node.isEditable || node.isPassword) {
            return TextInsertionAttemptResult.Failed("Target input field is no longer eligible for safe text insertion.")
        }

        val existingText = if (preserveExistingText && !node.isShowingHintText) {
            node.text?.toString().orEmpty()
        } else {
            ""
        }

        val desiredText = if (preserveExistingText && existingText.isNotEmpty()) {
            when {
                existingText == text || existingText.endsWith(text) -> existingText
                existingText.last().isWhitespace() -> existingText + text
                else -> "$existingText $text"
            }
        } else {
            text
        }

        val supportsSetText = node.actionList.any { it.id == AccessibilityNodeInfo.ACTION_SET_TEXT }
        if (supportsSetText) {
            val args = Bundle().apply {
                putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, desiredText)
            }
            val setResult = runCatching {
                node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
            }.getOrDefault(false)

            if (setResult && runCatching { node.refresh() }.getOrDefault(false)) {
                val actual = if (node.isShowingHintText) "" else node.text?.toString().orEmpty()
                if (actual == desiredText || actual.contains(text)) {
                    return TextInsertionAttemptResult.Inserted(InsertionResult.SET_TEXT_VERIFIED)
                }
            }
        }

        // Clipboard fallback only when ACTION_SET_TEXT is unsupported or did not apply
        val supportsPaste = node.actionList.any { it.id == AccessibilityNodeInfo.ACTION_PASTE }
        if (!supportsPaste) {
            return TextInsertionAttemptResult.Failed(
                "ACTION_SET_TEXT failed and target input field does not advertise ACTION_PASTE."
            )
        }

        val clipboard = service.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            ?: return TextInsertionAttemptResult.Failed("Android ClipboardManager unavailable for fallback paste.")

        val clipSaved = runCatching {
            clipboard.setPrimaryClip(ClipData.newPlainText("macroflow_text", text))
            true
        }.getOrDefault(false)

        if (!clipSaved) {
            return TextInsertionAttemptResult.Failed("Unable to write configured text to Android clipboard.")
        }

        val pasted = runCatching { node.performAction(AccessibilityNodeInfo.ACTION_PASTE) }
            .getOrDefault(false)

        // Immediately clear transient clipboard contents after paste attempt
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                clipboard.clearPrimaryClip()
            } else {
                clipboard.setPrimaryClip(ClipData.newPlainText("", ""))
            }
        }

        if (!pasted) {
            return TextInsertionAttemptResult.Failed("Clipboard fallback ACTION_PASTE returned false.")
        }

        val verified = runCatching { node.refresh() }.getOrDefault(false) &&
            !node.isShowingHintText &&
            node.text?.toString().orEmpty().contains(text)

        return if (verified) {
            TextInsertionAttemptResult.Inserted(InsertionResult.CLIPBOARD_PASTE_VERIFIED)
        } else {
            TextInsertionAttemptResult.Failed("Clipboard paste completed without verifiable inserted text in the field.")
        }
    }

    override fun submitWithEnter(expectedPackage: String, nodeId: String): SubmissionAttemptResult {
        val service = serviceRef?.get()
            ?: return SubmissionAttemptResult.Failed("Accessibility service disconnected before Enter submission.")

        val activePkg = runCatching { service.rootInActiveWindow?.packageName?.toString() }.getOrNull()
        if (activePkg != expectedPackage) {
            return SubmissionAttemptResult.Failed(
                "Target application left foreground before Enter submission (active: ${activePkg ?: "none"})."
            )
        }

        val node = transientNodeCache[nodeId]
            ?: return SubmissionAttemptResult.Failed("Target input field expired before Enter submission.")

        if (!runCatching { node.refresh() }.getOrDefault(false)) {
            return SubmissionAttemptResult.Failed("Target input field could not be refreshed before Enter submission.")
        }

        if (node.packageName?.toString() != expectedPackage || !node.isEnabled || !node.isEditable) {
            return SubmissionAttemptResult.Failed("Target input field is no longer valid for Enter submission.")
        }

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            return SubmissionAttemptResult.Failed(
                "Accessibility ACTION_IME_ENTER requires Android 11 (API 30) or higher."
            )
        }

        val supportsImeEnter = node.actionList.any {
            it.id == AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.id
        }
        if (!supportsImeEnter) {
            return SubmissionAttemptResult.Failed("Target input field does not support ACTION_IME_ENTER.")
        }

        val dispatched = runCatching {
            node.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.id)
        }.getOrElse { err ->
            return SubmissionAttemptResult.Uncertain(
                "Enter action threw during dispatch (${err.javaClass.simpleName}); halting to avoid duplicate submission."
            )
        }

        if (!dispatched) {
            return SubmissionAttemptResult.Failed("ACTION_IME_ENTER was rejected by the target input field.")
        }

        val refreshedAfter = runCatching { node.refresh() }.getOrDefault(false)
        if (!refreshedAfter) {
            // Window or composer node may have transitioned immediately after submit
            return SubmissionAttemptResult.Uncertain(
                "Enter action was dispatched, but the composer node could not be re-read to confirm delivery."
            )
        }

        return SubmissionAttemptResult.Submitted(SubmissionResult.ENTER_KEY_SUBMITTED)
    }

    override fun clickSendButton(expectedPackage: String, buttonNodeId: String): SubmissionAttemptResult {
        val service = serviceRef?.get()
            ?: return SubmissionAttemptResult.Failed("Accessibility service disconnected before Send click.")

        val activePkg = runCatching { service.rootInActiveWindow?.packageName?.toString() }.getOrNull()
        if (activePkg != expectedPackage) {
            return SubmissionAttemptResult.Failed(
                "Target application left foreground before Send click (active: ${activePkg ?: "none"})."
            )
        }

        val buttonNode = transientNodeCache[buttonNodeId]
            ?: return SubmissionAttemptResult.Failed("Send button reference expired before activation.")

        if (!runCatching { buttonNode.refresh() }.getOrDefault(false)) {
            return SubmissionAttemptResult.Failed("Send button is no longer present in the active window.")
        }

        if (buttonNode.packageName?.toString() != expectedPackage ||
            !buttonNode.isEnabled ||
            !buttonNode.isVisibleToUser ||
            !buttonNode.isClickable ||
            buttonNode.isEditable
        ) {
            return SubmissionAttemptResult.Failed("Send button is disabled, obscured, or no longer clickable.")
        }

        val clicked = runCatching {
            buttonNode.performAction(AccessibilityNodeInfo.ACTION_CLICK)
        }.getOrElse { err ->
            return SubmissionAttemptResult.Uncertain(
                "Send click threw during dispatch (${err.javaClass.simpleName}); halting to avoid duplicate submission."
            )
        }

        if (!clicked) {
            return SubmissionAttemptResult.Failed("Send button rejected ACTION_CLICK.")
        }

        // Refresh active root safely to confirm app remained valid after click
        val rootStillTarget = runCatching {
            service.rootInActiveWindow?.packageName?.toString() == expectedPackage
        }.getOrDefault(false)

        return if (rootStillTarget) {
            SubmissionAttemptResult.Submitted(SubmissionResult.SEND_BUTTON_ACTIVATED)
        } else {
            SubmissionAttemptResult.Uncertain(
                "Send click succeeded, but the target window changed before confirmation; halting to prevent duplicate sends."
            )
        }
    }

    private fun traverseNode(
        node: AccessibilityNodeInfo,
        expectedPackage: String,
        out: MutableList<AccessibleNodeSnapshot>
    ) {
        if (out.size >= MAX_TRAVERSED_NODES) return

        val nodePkg = node.packageName?.toString()
        if (nodePkg == expectedPackage) {
            val rect = android.graphics.Rect()
            node.getBoundsInScreen(rect)
            val id = "node-${out.size}"
            transientNodeCache[id] = node

            val actions = node.actionList
            val supportsFocus = actions.any { it.id == AccessibilityNodeInfo.ACTION_FOCUS }
            val supportsA11yFocus = actions.any { it.id == AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS }
            val supportsSetText = actions.any { it.id == AccessibilityNodeInfo.ACTION_SET_TEXT }
            val supportsPaste = actions.any { it.id == AccessibilityNodeInfo.ACTION_PASTE }
            val supportsImeEnter = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                actions.any { it.id == AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.id }
            } else {
                false
            }

            // Privacy guard: NEVER read node.text for editable fields or non-button containers.
            // Only capture short action labels on non-editable clickable controls (e.g., "Send").
            val safeButtonLabel = if (!node.isEditable && node.isClickable && !node.isPassword) {
                node.text?.toString()?.take(48)
            } else {
                null
            }

            out.add(
                AccessibleNodeSnapshot(
                    nodeId = id,
                    packageName = nodePkg,
                    className = node.className?.toString(),
                    hintText = node.hintText?.toString(),
                    contentDescription = node.contentDescription?.toString(),
                    buttonLabel = safeButtonLabel,
                    isEditable = node.isEditable,
                    isEnabled = node.isEnabled,
                    isVisibleToUser = node.isVisibleToUser,
                    isFocusable = node.isFocusable,
                    isFocused = node.isFocused,
                    isClickable = node.isClickable,
                    isPassword = node.isPassword,
                    boundsTop = rect.top,
                    boundsBottom = rect.bottom,
                    supportsFocusAction = supportsFocus,
                    supportsAccessibilityFocusAction = supportsA11yFocus,
                    supportsSetText = supportsSetText,
                    supportsPaste = supportsPaste,
                    supportsImeEnter = supportsImeEnter
                )
            )
        }

        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            traverseNode(child, expectedPackage, out)
        }
    }

    private fun clearTransientNodes() {
        transientNodeCache.clear()
    }

    private const val MAX_TRAVERSED_NODES = 250
}
