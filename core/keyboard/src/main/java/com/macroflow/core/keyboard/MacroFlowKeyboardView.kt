package com.macroflow.core.keyboard

import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.media.AudioManager
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.ViewGroup
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import com.macroflow.core.model.AutomationProfile
import com.macroflow.core.model.KeyboardCustomizationSettings
import com.macroflow.core.model.KeyboardMacroButton
import com.macroflow.core.model.KeyboardMacroCollection
import com.macroflow.core.model.KeyboardThemeMode

class MacroFlowKeyboardView(
    context: Context,
    private val onKeyAction: (KeyAction) -> Unit,
    private val onMacroTap: (KeyboardMacroButton) -> Unit,
    private val onProfileTap: (AutomationProfile) -> Unit,
    private val onCycleCollection: () -> Unit,
    private val onOpenDashboard: () -> Unit
) : LinearLayout(context) {

    private var settings: KeyboardCustomizationSettings = KeyboardCustomizationSettings()
    private var collections: List<KeyboardMacroCollection> = emptyList()
    private var activeCollectionId: String = ""
    private var savedProfiles: List<AutomationProfile> = emptyList()
    private var layer: KeyboardLayer = KeyboardLayer.ALPHA
    private var shiftState: ShiftState = ShiftState.OFF
    private var ctrlActive: Boolean = false
    private var altActive: Boolean = false
    private var isPasswordProtected: Boolean = false
    private var isEditableConnection: Boolean = true
    private var showProfilesStrip: Boolean = false

    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

    init {
        orientation = VERTICAL
        layoutParams = LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        )
        rebuildUi()
    }

    fun updateState(
        settings: KeyboardCustomizationSettings = this.settings,
        collections: List<KeyboardMacroCollection> = this.collections,
        activeCollectionId: String = this.activeCollectionId,
        savedProfiles: List<AutomationProfile> = this.savedProfiles,
        layer: KeyboardLayer = this.layer,
        shiftState: ShiftState = this.shiftState,
        ctrlActive: Boolean = this.ctrlActive,
        altActive: Boolean = this.altActive,
        isPasswordProtected: Boolean = this.isPasswordProtected,
        isEditableConnection: Boolean = this.isEditableConnection
    ) {
        this.settings = settings
        this.collections = collections
        this.activeCollectionId = activeCollectionId
        this.savedProfiles = savedProfiles
        this.layer = layer
        this.shiftState = shiftState
        this.ctrlActive = ctrlActive
        this.altActive = altActive
        this.isPasswordProtected = isPasswordProtected
        this.isEditableConnection = isEditableConnection
        rebuildUi()
    }

    override fun onConfigurationChanged(newConfig: Configuration?) {
        super.onConfigurationChanged(newConfig)
        rebuildUi()
    }

    private fun rebuildUi() {
        removeAllViews()
        val palette = paletteFor(settings.themeMode)
        setBackgroundColor(palette.background)

        val screenWidthDp = resources.configuration.screenWidthDp
        val compactScreen = screenWidthDp in 1..380
        val isLandscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        val spacingPx = dp(settings.keySpacingDp)
        val sidePad = dp(if (compactScreen) 4 else 6)
        setPadding(sidePad, dp(6), sidePad, dp(8))

        // Top Control & Macro Strip
        if (settings.showMacroToolbar) {
            addView(buildMacroBar(palette, spacingPx, compactScreen))
        } else {
            addView(buildMinimalHeader(palette, spacingPx))
        }

        // Main Keyboard Rows
        val baseRowHeightDp = when {
            isLandscape -> 38
            compactScreen -> 43
            else -> 47
        }
        val rowHeightPx = dp(((baseRowHeightDp * settings.heightPercent) / 100f).toInt().coerceIn(30, 72))
        val utilityHeightPx = dp(((34 * settings.heightPercent) / 100f).toInt().coerceIn(26, 52))

        val rows = KeyboardLayoutEngine.buildRows(
            layer = layer,
            shiftState = shiftState,
            ctrlActive = ctrlActive,
            altActive = altActive,
            compactScreen = compactScreen
        )

        rows.forEachIndexed { rowIndex, rowKeys ->
            val rowLayout = LinearLayout(context).apply {
                orientation = HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                layoutParams = LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    if (rowIndex == 0) utilityHeightPx else rowHeightPx
                ).apply {
                    topMargin = spacingPx
                }
            }

            // Slight horizontal indent on QWERTY middle row for ergonomic fit
            if (layer == KeyboardLayer.ALPHA && rowIndex == 2) {
                val indent = dp(if (compactScreen) 8 else 12)
                rowLayout.setPadding(indent, 0, indent, 0)
            }

            rowKeys.forEachIndexed { keyIdx, spec ->
                val keyView = createKeyButton(
                    spec = spec,
                    palette = palette,
                    isUtilityRow = rowIndex == 0,
                    compactScreen = compactScreen
                )
                val lp = LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, spec.weight).apply {
                    if (keyIdx > 0) marginStart = spacingPx
                }
                rowLayout.addView(keyView, lp)
            }

            addView(rowLayout)
        }
    }

    private fun buildMinimalHeader(palette: KeyboardPalette, spacingPx: Int): View {
        return LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(32))
            if (isPasswordProtected) {
                addView(buildStatusPill("Password Field · Private", palette.warningBg, palette.warningText))
            } else {
                addView(buildStatusPill("MacroFlow IME", palette.functionKeyBg, palette.textSecondary))
            }
            addView(
                View(context).apply {
                    layoutParams = LayoutParams(0, 1, 1f)
                }
            )
            addView(
                buildHeaderActionChip("Dashboard", "Open MacroFlow Dashboard", palette) {
                    performFeedback(it)
                    onOpenDashboard()
                }.apply {
                    val lp = LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(28)).apply {
                        marginStart = spacingPx
                    }
                    layoutParams = lp
                }
            )
        }
    }

    private fun buildMacroBar(
        palette: KeyboardPalette,
        spacingPx: Int,
        compactScreen: Boolean
    ): View {
        val barContainer = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(if (compactScreen) 38 else 42))
        }

        val activeCollection = collections.firstOrNull { it.id == activeCollectionId }
            ?: collections.firstOrNull()

        // Left action: Switch between Macro collection and Saved Automation Profiles
        val modeChipLabel = if (showProfilesStrip) "Profiles" else (activeCollection?.name ?: "Macros")
        val modeChip = buildHeaderActionChip(
            label = if (showProfilesStrip) "Macros" else "Profiles",
            contentDesc = "Toggle between keyboard macros and saved automation profiles",
            palette = palette
        ) {
            performFeedback(it)
            showProfilesStrip = !showProfilesStrip
            rebuildUi()
        }
        barContainer.addView(
            modeChip,
            LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(32)).apply {
                marginEnd = spacingPx
            }
        )

        // Scrollable macro / profile buttons
        val scroller = HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            layoutParams = LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f)
        }
        val strip = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }

        if (isPasswordProtected) {
            strip.addView(
                buildStatusPill("Password field · Private mode", palette.warningBg, palette.warningText),
                LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(30)).apply {
                    marginEnd = spacingPx
                }
            )
        } else if (!isEditableConnection) {
            strip.addView(
                buildStatusPill("Tap a text box to insert", palette.functionKeyBg, palette.textSecondary),
                LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(30)).apply {
                    marginEnd = spacingPx
                }
            )
        }

        if (showProfilesStrip) {
            savedProfiles.forEach { profile ->
                val chip = buildHeaderActionChip(
                    label = "⚡ ${profile.name}",
                    contentDesc = "Insert text from automation profile ${profile.name}",
                    palette = palette,
                    accent = true
                ) { view ->
                    performFeedback(view)
                    onProfileTap(profile)
                }
                strip.addView(
                    chip,
                    LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(32)).apply {
                        marginEnd = spacingPx
                    }
                )
            }
        } else {
            if (collections.size > 1) {
                val colChip = buildHeaderActionChip(
                    label = "▾ $modeChipLabel",
                    contentDesc = "Switch macro collection",
                    palette = palette
                ) { view ->
                    performFeedback(view)
                    onCycleCollection()
                }
                strip.addView(
                    colChip,
                    LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(32)).apply {
                        marginEnd = spacingPx
                    }
                )
            }

            activeCollection?.macros.orEmpty().forEach { macro ->
                val chip = buildHeaderActionChip(
                    label = "${macro.icon.glyph} ${macro.label}",
                    contentDesc = "Insert macro ${macro.label}",
                    palette = palette,
                    accent = true
                ) { view ->
                    performFeedback(view)
                    onMacroTap(macro)
                }
                strip.addView(
                    chip,
                    LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(32)).apply {
                        marginEnd = spacingPx
                    }
                )
            }
        }

        scroller.addView(strip)
        barContainer.addView(scroller)

        // Right action: Open MacroFlow App Dashboard
        val dashboardBtn = buildHeaderActionChip(
            label = if (compactScreen) "App" else "MacroFlow",
            contentDesc = "Open MacroFlow Automation Dashboard",
            palette = palette
        ) { view ->
            performFeedback(view)
            onOpenDashboard()
        }
        barContainer.addView(
            dashboardBtn,
            LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(32)).apply {
                marginStart = spacingPx
            }
        )

        return barContainer
    }

    private fun buildHeaderActionChip(
        label: String,
        contentDesc: String,
        palette: KeyboardPalette,
        accent: Boolean = false,
        onClick: (View) -> Unit
    ): TextView {
        val radiusPx = dp(settings.keyCornerRadiusDp.coerceAtMost(14)).toFloat()
        return TextView(context).apply {
            text = label
            contentDescription = contentDesc
            isFocusable = true
            isClickable = true
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f * settings.keySizeScale.coerceIn(0.9f, 1.15f))
            setTextColor(if (accent) palette.accentText else palette.textPrimary)
            setTypeface(Typeface.DEFAULT, if (accent) Typeface.BOLD else Typeface.NORMAL)
            setPadding(dp(10), dp(4), dp(10), dp(4))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = radiusPx
                setColor(if (accent) palette.accentBg else palette.functionKeyBg)
                setStroke(dp(1), if (accent) palette.accentStroke else palette.keyStroke)
            }
            setOnClickListener(onClick)
        }
    }

    private fun buildStatusPill(textValue: String, bgColor: Int, textColor: Int): TextView {
        return TextView(context).apply {
            text = textValue
            gravity = Gravity.CENTER
            maxLines = 1
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            setTextColor(textColor)
            setPadding(dp(8), dp(2), dp(8), dp(2))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(6).toFloat()
                setColor(bgColor)
            }
        }
    }

    private fun createKeyButton(
        spec: KeySpec,
        palette: KeyboardPalette,
        isUtilityRow: Boolean,
        compactScreen: Boolean
    ): TextView {
        val isActiveModifier = (spec.action == KeyAction.ToggleCtrl && ctrlActive) ||
            (spec.action == KeyAction.ToggleAlt && altActive) ||
            (spec.action == KeyAction.Shift && shiftState != ShiftState.OFF)
        val isEnter = spec.action == KeyAction.Enter

        val bgColor = when {
            isEnter -> palette.enterBg
            isActiveModifier -> palette.accentBg
            spec.isModifierOrFunction -> palette.functionKeyBg
            else -> palette.keyBg
        }
        val fgColor = when {
            isEnter -> palette.enterText
            isActiveModifier -> palette.accentText
            spec.isModifierOrFunction -> palette.textSecondary
            else -> palette.textPrimary
        }

        val baseSp = when {
            isUtilityRow -> if (compactScreen) 10.5f else 11.5f
            spec.label.length > 2 -> 12.5f
            else -> 17f
        }

        return TextView(context).apply {
            text = spec.label
            contentDescription = spec.accessibilityLabel
            isFocusable = true
            isClickable = true
            gravity = Gravity.CENTER
            maxLines = 1
            setTextSize(TypedValue.COMPLEX_UNIT_SP, baseSp * settings.keySizeScale)
            setTextColor(fgColor)
            setTypeface(
                Typeface.DEFAULT,
                if (isActiveModifier || isEnter) Typeface.BOLD else Typeface.NORMAL
            )
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(settings.keyCornerRadiusDp).toFloat()
                setColor(bgColor)
                setStroke(dp(1), if (isActiveModifier) palette.accentStroke else palette.keyStroke)
            }
            setOnClickListener { view ->
                performFeedback(view)
                onKeyAction(spec.action)
            }
        }
    }

    private fun performFeedback(view: View) {
        if (settings.hapticFeedbackEnabled) {
            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
        }
        if (settings.soundFeedbackEnabled) {
            audioManager?.playSoundEffect(AudioManager.FX_KEY_CLICK, -1f)
        }
    }

    private fun dp(value: Int): Int {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            resources.displayMetrics
        ).toInt()
    }

    private data class KeyboardPalette(
        val background: Int,
        val keyBg: Int,
        val functionKeyBg: Int,
        val keyStroke: Int,
        val accentBg: Int,
        val accentStroke: Int,
        val accentText: Int,
        val enterBg: Int,
        val enterText: Int,
        val textPrimary: Int,
        val textSecondary: Int,
        val warningBg: Int,
        val warningText: Int
    )

    private fun paletteFor(mode: KeyboardThemeMode): KeyboardPalette {
        return when (mode) {
            KeyboardThemeMode.DARK -> KeyboardPalette(
                background = Color.parseColor("#0B0F17"),
                keyBg = Color.parseColor("#192233"),
                functionKeyBg = Color.parseColor("#121824"),
                keyStroke = Color.parseColor("#283449"),
                accentBg = Color.parseColor("#172C4D"),
                accentStroke = Color.parseColor("#4F8CFF"),
                accentText = Color.parseColor("#D6E4FF"),
                enterBg = Color.parseColor("#4F8CFF"),
                enterText = Color.parseColor("#0B0F17"),
                textPrimary = Color.parseColor("#F1F5F9"),
                textSecondary = Color.parseColor("#94A3B8"),
                warningBg = Color.parseColor("#452708"),
                warningText = Color.parseColor("#FCD34D")
            )
            KeyboardThemeMode.LIGHT -> KeyboardPalette(
                background = Color.parseColor("#E2E8F0"),
                keyBg = Color.parseColor("#FFFFFF"),
                functionKeyBg = Color.parseColor("#CBD5E1"),
                keyStroke = Color.parseColor("#94A3B8"),
                accentBg = Color.parseColor("#DBEAFE"),
                accentStroke = Color.parseColor("#2563EB"),
                accentText = Color.parseColor("#1E3A8A"),
                enterBg = Color.parseColor("#2563EB"),
                enterText = Color.parseColor("#FFFFFF"),
                textPrimary = Color.parseColor("#0F172A"),
                textSecondary = Color.parseColor("#334155"),
                warningBg = Color.parseColor("#FEF3C7"),
                warningText = Color.parseColor("#92400E")
            )
        }
    }
}
