package com.github.hamfer.bracketblock.settings

import com.github.hamfer.bracketblock.listeners.BraceListenerFactory
import com.intellij.openapi.ui.ComboBox
import com.intellij.ui.JBColor
import com.intellij.ui.TitledSeparator
import com.intellij.ui.components.JBCheckBox
import com.intellij.ui.components.JBLabel
import com.intellij.ui.components.JBScrollPane
import com.intellij.ui.treeStructure.Tree
import com.intellij.util.ui.JBUI
import org.jetbrains.annotations.NotNull
import java.awt.*
import java.awt.event.MouseAdapter
import java.awt.event.MouseEvent
import javax.swing.*
import javax.swing.text.DocumentFilter
import javax.swing.tree.DefaultMutableTreeNode
import javax.swing.tree.DefaultTreeModel
import kotlin.math.min


class PluginSettingsComponent {
    private var mainPanel: JPanel? = null
    private var rootPanel: JPanel? = null
    private var previewState: PluginSettingsState = PluginSettingsState()
    lateinit var preview: SettingsCodePreview
        private set

    companion object {
        private val SETTINGS_PANEL_WIDTH: Int = JBUI.scale(460)
    }
    private val borderColorSwatch = ColorSwatchPanel()
    private val backgroundStartColorSwatch = ColorSwatchPanel()
    private var currentBorderColor = Color.WHITE
    private var currentBackgroundStartColor = Color(255, 255, 255, 45)
    private var currentBackgroundEndColor = Color(255, 255, 255, 0)
    val excludeBracesFromHighlight = JBCheckBox("Exclude braces from highlight")
    val excludeIndentWhenBracesTrimmed = JBCheckBox("Exclude indent when braces are trimmed")
    val onlyMultilineHighlight = JBCheckBox("Only highlight multi-line blocks")
    val removeHighlightWhenEmpty = JBCheckBox("No highlight for empty blocks")

    // Descriptions shown under the checkboxes; they wrap to the available width.
    private val excludeBracesHint = hint(
        "Trim the braces out of the highlight: brace-only lines are skipped and brace characters are excluded on lines that contain code."
    )
    private val excludeIndentHint = hint(
        "Start each line's highlight at the first non-whitespace character instead of at the braces' indent. " +
            "Only applies while braces are excluded."
    )
    private val onlyMultilineHint = hint("Ignore blocks whose braces are on the same line, e.g. (a + b).")
    private val removeHighlightWhenEmptyHint = hint(
        "Ignore blocks with nothing at all between the braces, e.g. {}. " +
            "Whitespace between the braces still counts as content and is highlighted."
    )
    private val borderHint = hint("Draw an outline around the highlighted block.")
    private val backgroundHint = hint("Fill the highlighted block with a solid color or gradient.")
    private val animationHint = hint("Smoothly glide the highlight when the caret moves to another block.")
    private val symbolPairsHint = hint("Choose which bracket pairs are highlighted for each language.")

    private fun hint(text: String, indent: Int = 24): WrappingLabel = WrappingLabel(text).apply {
        border = JBUI.Borders.empty(0, indent, 2, 0)
    }
    val enableBackground = JBCheckBox("Enable background")
    val enableBorder = JBCheckBox("Enable border")
    val enableAnimation = JBCheckBox("Animate highlight when it moves")
    val animationSpeedSlider = JSlider(
        PluginSettingsState.MIN_ANIMATION_SPEED_STEPS,
        PluginSettingsState.MAX_ANIMATION_SPEED_STEPS,
        PluginSettingsState.animationSpeedSteps(1f)
    )
    val animationSpeedValueLabel = JBLabel()
    val animationCurveCombo = ComboBox<AnimationCurve>(AnimationCurve.entries.toTypedArray())
    val backgroundModeCombo = ComboBox<BackgroundMode>(arrayOf(BackgroundMode.GRADIENT, BackgroundMode.SOLID))
    val borderModeCombo = ComboBox<BorderMode>(arrayOf(BorderMode.GRADIENT, BorderMode.SOLID))
    val borderStyleCombo = ComboBox<BorderStyle>(BorderStyle.entries.toTypedArray())
    internal var borderWidthField: javax.swing.JTextField? = null
    internal var cornerArcField: javax.swing.JTextField? = null
    internal var borderDashGapField: javax.swing.JTextField? = null
    internal var borderDotGapField: javax.swing.JTextField? = null
    val gradientAngleLabel = JBLabel("°")
    val borderGradientAngleLabel = JBLabel("°")

    // JBTree for symbol settings with checkboxes (grouped by language)
    private var symbolTree: Tree? = null
    private var symbolTreeModel: DefaultTreeModel? = null

    // Store checkbox references for getting/setting state
    internal val categoryCheckBoxes = mutableMapOf<String, JBCheckBox>()

    // Panels that need to be shown/hidden based on settings
    private lateinit var backgroundSettingsPanel: JPanel
    private lateinit var gradientAnglePanel: JPanel
    private lateinit var gradientEditorPanel: JPanel
    private lateinit var backgroundStartColorPanel: JPanel
    private lateinit var borderSettingsPanel: JPanel
    private lateinit var borderGradientEditorPanel: JPanel
    private lateinit var borderSolidColorPanel: JPanel
    private lateinit var borderGradientAnglePanel: JPanel
    private var borderSettingsLabel: JBLabel? = null
    private lateinit var borderStylePanel: JPanel
    private lateinit var borderWidthPanel: JPanel
    private lateinit var cornerArcPanel: JPanel
    private lateinit var borderDashGapPanel: JPanel
    private lateinit var borderDotGapPanel: JPanel
    private lateinit var animationSpeedPanel: JPanel
    private lateinit var animationCurvePanel: JPanel
    private var backgroundSettingsLabel: JBLabel? = null
    private var backgroundStartColorLabel: JBLabel? = null
    private var gradientEditor: GradientEditor? = null
    private var borderGradientEditor: GradientEditor? = null
    private var borderSolidColorLabel: JBLabel? = null

    internal var angleTextField: javax.swing.JTextField? = null
    internal var borderAngleTextField: javax.swing.JTextField? = null
    internal var anglePicker: CircularAnglePicker? = null
    internal var borderAnglePicker: CircularAnglePicker? = null

    init {
        val instance = PluginSettings.getInstance()
        val state = instance.getState()
        currentBorderColor = Color(state.borderColor)
        currentBackgroundStartColor = instance.getBackgroundColor()
        currentBackgroundEndColor = instance.getBackgroundEndColor()
        enableBackground.isSelected = state.enableBackground
        enableBorder.isSelected = state.enableBorder
        enableAnimation.isSelected = state.enableAnimation
        setAnimationSpeedScale(state.animationSpeedScale)
        setAnimationCurve(state.animationCurve)
        backgroundModeCombo.setSelectedItem(state.backgroundMode)
        borderModeCombo.setSelectedItem(state.borderMode)
        borderStyleCombo.setSelectedItem(state.borderStyle)
        excludeBracesFromHighlight.isSelected = state.excludeBracesFromHighlight
        excludeIndentWhenBracesTrimmed.isSelected = state.excludeIndentWhenBracesTrimmed
        excludeIndentWhenBracesTrimmed.isEnabled = state.excludeBracesFromHighlight
        onlyMultilineHighlight.isSelected = state.onlyMultilineHighlight
        removeHighlightWhenEmpty.isSelected = state.removeHighlightWhenEmpty

        // Create one checkbox per language symbol category.
        // Which element-type pairs implement a category is the listener's own concern.
        // Languages whose plugin is not installed are left out; they use the default listener.
        val languages = BraceListenerFactory.availableSymbolSettings
        for (lang in languages) {
            for (category in lang.symbolCategories) {
                val categoryCheckbox = JBCheckBox(category.displayName)
                categoryCheckbox.isSelected = state.isCategoryEnabled(lang, category.id)
                categoryCheckBoxes["${lang.languageId}/${category.id}"] = categoryCheckbox
            }
        }

        // Setup color buttons
        setupColorButtons()

        // Setup background mode listener
        setupBackgroundModeListener()

        // Setup border mode listener
        setupBorderModeListener()

        // Setup enable background listener
        setupEnableBackgroundListener()

        // Setup enable border listener
        setupEnableBorderListener()

        // Setup animation listeners
        setupAnimationListener()

        // Add listeners
        setupSettingsListeners()

        // Build form
        buildForm()

        // Initial UI state update
        updateBackgroundSettingsVisibility()
        updateGradientAngleVisibility()
        updateBackgroundColorPickers()
        updateBorderColorPickers()
        updateBorderSettingsVisibility()
        updateAnimationSettingsVisibility()

        // Preview sits to the right of the settings; settings keep a fixed width.
        previewState = snapshotPreviewState()
        preview = SettingsCodePreview { previewState }
        rootPanel = createRootPanel(mainPanel!!).also { root ->
            root.add(preview.component, BorderLayout.CENTER)
        }
    }

    private fun buildForm() {
        // Background settings panel (contains mode, angle, colors)
        backgroundSettingsPanel = column()
        backgroundSettingsPanel.border = JBUI.Borders.emptyLeft(JBUI.scale(12))
        backgroundSettingsPanel.add(createBackgroundModePanel())
        backgroundStartColorPanel = createBackgroundStartColorPanel()
        backgroundSettingsPanel.add(backgroundStartColorPanel)
        gradientEditorPanel = createGradientEditorPanel()
        backgroundSettingsPanel.add(gradientEditorPanel)
        gradientAnglePanel = createGradientAnglePanel()
        backgroundSettingsPanel.add(gradientAnglePanel)

        // Border settings panel
        borderSettingsPanel = column()
        borderSettingsPanel.border = JBUI.Borders.emptyLeft(JBUI.scale(12))
        borderSettingsPanel.add(createBorderModePanel())
        borderSolidColorPanel = createBorderSolidColorPanel()
        borderSettingsPanel.add(borderSolidColorPanel)
        borderGradientEditorPanel = createBorderGradientEditorPanel()
        borderSettingsPanel.add(borderGradientEditorPanel)
        borderGradientAnglePanel = createBorderGradientAnglePanel()
        borderSettingsPanel.add(borderGradientAnglePanel)
        borderWidthPanel = createBorderWidthPanel()
        borderSettingsPanel.add(borderWidthPanel)
        cornerArcPanel = createCornerArcPanel()
        borderSettingsPanel.add(cornerArcPanel)
        borderStylePanel = createBorderStylePanel()
        borderSettingsPanel.add(borderStylePanel)
        borderDashGapPanel = createBorderGapPanel(
            label = "Dash gap:",
            initial = PluginSettings.getInstance().state.borderDashGap,
            fieldSetter = { borderDashGapField = it }
        )
        borderSettingsPanel.add(borderDashGapPanel)
        borderDotGapPanel = createBorderGapPanel(
            label = "Dot gap:",
            initial = PluginSettings.getInstance().state.borderDotGap,
            fieldSetter = { borderDotGapField = it }
        )
        borderSettingsPanel.add(borderDotGapPanel)

        animationSpeedPanel = createAnimationSpeedPanel()
        animationSpeedPanel.border = JBUI.Borders.emptyLeft(JBUI.scale(12))
        animationCurvePanel = createAnimationCurvePanel()
        animationCurvePanel.border = JBUI.Borders.emptyLeft(JBUI.scale(12))

        // Symbol pairs tree (scrollable, no horizontal scrolling)
        val symbolTreeScroll = createSymbolTree()
        symbolTreeScroll.alignmentX = Component.LEFT_ALIGNMENT
        symbolTreeScroll.preferredSize = Dimension(JBUI.scale(300), JBUI.scale(200))
        symbolTreeScroll.maximumSize = Dimension(Int.MAX_VALUE, JBUI.scale(220))
        symbolTreeScroll.minimumSize = Dimension(0, JBUI.scale(80))
        symbolTreeScroll.horizontalScrollBarPolicy = JBScrollPane.HORIZONTAL_SCROLLBAR_NEVER

        val panel = ScrollableColumnPanel()
        panel.border = JBUI.Borders.empty(8, 12, 12, 12)

        panel.add(section("Border"))
        panel.add(fullWidth(enableBorder))
        panel.add(borderHint)
        panel.add(borderSettingsPanel)
        panel.add(section("Background"))
        panel.add(fullWidth(enableBackground))
        panel.add(backgroundHint)
        panel.add(backgroundSettingsPanel)
        panel.add(section("Animation"))
        panel.add(fullWidth(enableAnimation))
        panel.add(animationHint)
        panel.add(animationSpeedPanel)
        panel.add(animationCurvePanel)
        panel.add(section("Highlight filters"))
        panel.add(fullWidth(excludeBracesFromHighlight))
        panel.add(excludeBracesHint)
        panel.add(fullWidth(excludeIndentWhenBracesTrimmed))
        panel.add(excludeIndentHint)
        panel.add(fullWidth(onlyMultilineHighlight))
        panel.add(onlyMultilineHint)
        panel.add(fullWidth(removeHighlightWhenEmpty))
        panel.add(removeHighlightWhenEmptyHint)
        panel.add(section("Symbol pairs"))
        panel.add(symbolPairsHint)
        panel.add(symbolTreeScroll)

        mainPanel = panel
    }

    private fun createRootPanel(settingsPanel: JComponent): JPanel {
        val settingsScroll = JBScrollPane(settingsPanel)
        settingsScroll.horizontalScrollBarPolicy = JBScrollPane.HORIZONTAL_SCROLLBAR_NEVER
        settingsScroll.verticalScrollBarPolicy = JBScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED
        settingsScroll.preferredSize = Dimension(SETTINGS_PANEL_WIDTH, JBUI.scale(560))
        settingsScroll.minimumSize = Dimension(SETTINGS_PANEL_WIDTH, 0)

        // The configurable opts out of the platform's outer scroll pane (Configurable.NoScroll);
        // the settings column and the preview editor scroll independently inside.
        val root = JPanel(BorderLayout())
        root.preferredSize = Dimension(JBUI.scale(1040), JBUI.scale(620))
        root.add(settingsScroll, BorderLayout.WEST)
        return root
    }

    /** Draft state reflecting every control as currently shown in the UI. */
    internal fun snapshotPreviewState(): PluginSettingsState {
        val draft = PluginSettingsState(
            borderGradientStops = getBorderGradientStops().toMutableList(),
            borderMode = getBorderMode(),
            borderGradientAngle = getBorderGradientAngle(),
            enableBorder = isBorderEnabled(),
            borderWidth = getBorderWidth(),
            cornerArc = getCornerArc(),
            borderStyle = getBorderStyle(),
            borderDashGap = getBorderDashGap(),
            borderDotGap = getBorderDotGap(),
            solidBorderColor = toArgbInt(currentBorderColor),
            solidBackgroundColor = toArgbInt(currentBackgroundStartColor),
            gradientStops = getGradientStops().toMutableList(),
            backgroundMode = getBackgroundMode(),
            gradientAngle = getGradientAngle(),
            enableBackground = isBackgroundEnabled(),
            enableAnimation = isAnimationEnabled(),
            animationSpeedScale = getAnimationSpeedScale(),
            animationCurve = getAnimationCurve(),
            excludeBracesFromHighlight = excludeBracesFromHighlight.isSelected,
            excludeIndentWhenBracesTrimmed = excludeIndentWhenBracesTrimmed.isSelected,
            onlyMultilineHighlight = onlyMultilineHighlight.isSelected,
            removeHighlightWhenEmpty = removeHighlightWhenEmpty.isSelected,
            languageSymbolsEnabled = PluginSettings.getInstance().state
                .languageSymbolsEnabled.mapValues { it.value.toMutableMap() }.toMutableMap()
        )
        for (lang in BraceListenerFactory.availableSymbolSettings) {
            for (category in lang.symbolCategories) {
                val checkbox = categoryCheckBoxes["${lang.languageId}/${category.id}"] ?: continue
                draft.setCategoryEnabled(lang.languageId, category.id, checkbox.isSelected)
            }
        }
        return draft
    }

    /** Updates the preview with the current control values (before Apply). */
    internal fun refreshPreview() {
        if (!::preview.isInitialized) return
        previewState = snapshotPreviewState()
        preview.refresh()
    }

    /** Resets the preview editor text back to the selected sample. */
    internal fun resetPreviewText() {
        if (::preview.isInitialized) preview.resetToSample()
    }

    private fun section(title: String): JComponent =
        fullWidth(TitledSeparator(title))

    /** Left-aligns [component] and lets it take the full row width without growing taller. */
    private fun fullWidth(component: JComponent): JComponent {
        component.alignmentX = Component.LEFT_ALIGNMENT
        component.maximumSize = Dimension(Int.MAX_VALUE, component.preferredSize.height)
        return component
    }

    private fun column(): JPanel = AdaptivePanel().apply {
        layout = BoxLayout(this, BoxLayout.Y_AXIS)
    }

    private fun row(): JPanel = AdaptivePanel().apply {
        layout = BoxLayout(this, BoxLayout.X_AXIS)
    }

    /** A vertical BoxLayout panel whose maximum height always matches its current content. */
    private class AdaptivePanel : JPanel() {
        init {
            alignmentX = Component.LEFT_ALIGNMENT
        }

        override fun getMaximumSize(): Dimension =
            Dimension(Int.MAX_VALUE, preferredSize.height)
    }

    /**
     * Top-level settings column. Tracks the viewport width so long text wraps instead of
     * forcing a horizontal scroll bar; only vertical scrolling is ever needed.
     */
    private class ScrollableColumnPanel : JPanel(), Scrollable {
        init {
            layout = BoxLayout(this, BoxLayout.Y_AXIS)
            alignmentX = Component.LEFT_ALIGNMENT
            minimumSize = Dimension(0, 0)
        }

        override fun getMaximumSize(): Dimension =
            Dimension(Int.MAX_VALUE, preferredSize.height)

        override fun getPreferredScrollableViewportSize(): Dimension = preferredSize

        override fun getScrollableUnitIncrement(visibleRect: Rectangle, orientation: Int, direction: Int): Int =
            JBUI.scale(16)

        override fun getScrollableBlockIncrement(visibleRect: Rectangle, orientation: Int, direction: Int): Int =
            if (orientation == SwingConstants.VERTICAL) visibleRect.height.coerceAtLeast(JBUI.scale(16))
            else visibleRect.width.coerceAtLeast(JBUI.scale(16))

        override fun getScrollableTracksViewportWidth(): Boolean = true

        override fun getScrollableTracksViewportHeight(): Boolean = false
    }

    /**
     * Non-editable, transparent text area used for hint text. It wraps at word boundaries
     * and reports a height that follows the width it is actually given.
     */
    private class WrappingLabel(text: String) : JTextArea(text) {
        init {
            isEditable = false
            isFocusable = false
            isOpaque = false
            lineWrap = true
            wrapStyleWord = true
            highlighter = null
            font = UIManager.getFont("Label.font") ?: font
            foreground = JBColor.GRAY
            alignmentX = Component.LEFT_ALIGNMENT
            border = JBUI.Borders.empty(0, 24, 2, 0)
        }

        override fun setBounds(x: Int, y: Int, width: Int, height: Int) {
            val widthChanged = width != this.width
            super.setBounds(x, y, width, height)
            if (widthChanged) revalidate()
        }

        override fun getMaximumSize(): Dimension =
            Dimension(Int.MAX_VALUE, preferredSize.height)

        // Never report the current width as preferred width: the root panel's preferred
        // width would then track the viewport and force a horizontal scroll bar.
        // The height still follows the width we were actually given.
        override fun getPreferredSize(): Dimension {
            val base = super.getPreferredSize()
            return Dimension(0, base.height)
        }

        override fun getMinimumSize(): Dimension {
            val base = super.getMinimumSize()
            return Dimension(0, base.height)
        }
    }

    private fun createBackgroundModePanel(): JPanel {
        val panel = row()
        backgroundModeCombo.renderer = object : ListCellRenderer<BackgroundMode> {
            override fun getListCellRendererComponent(
                list: JList<out BackgroundMode>?,
                value: BackgroundMode?,
                index: Int,
                isSelected: Boolean,
                cellHasFocus: Boolean
            ): Component {
                val text = when (value) {
                    BackgroundMode.GRADIENT -> "Gradient"
                    BackgroundMode.SOLID -> "Solid color"
                    else -> ""
                }
                return JBLabel(text)
            }
        }
        backgroundModeCombo.setPreferredSize(Dimension(140, 24))
        backgroundModeCombo.setMaximumSize(Dimension(140, 24))
        val label = JBLabel("Mode:")
        label.alignmentX = Component.LEFT_ALIGNMENT
        panel.add(label)
        panel.add(Box.createHorizontalStrut(8))
        panel.add(backgroundModeCombo)
        return panel
    }

    private fun createBorderModePanel(): JPanel {
        val panel = row()
        borderModeCombo.renderer = object : ListCellRenderer<BorderMode> {
            override fun getListCellRendererComponent(
                list: JList<out BorderMode>?,
                value: BorderMode?,
                index: Int,
                isSelected: Boolean,
                cellHasFocus: Boolean
            ): Component {
                val text = when (value) {
                    BorderMode.GRADIENT -> "Gradient"
                    BorderMode.SOLID -> "Solid color"
                    else -> ""
                }
                return JBLabel(text)
            }
        }
        borderModeCombo.setPreferredSize(Dimension(140, 24))
        borderModeCombo.setMaximumSize(Dimension(140, 24))
        val label = JBLabel("Mode:")
        label.alignmentX = Component.LEFT_ALIGNMENT
        panel.add(label)
        panel.add(Box.createHorizontalStrut(8))
        panel.add(borderModeCombo)
        return panel
    }

    private fun createBorderSolidColorPanel(): JPanel {
        val panel = row()

        val label = JBLabel("Border color:")
        label.alignmentX = Component.LEFT_ALIGNMENT
        panel.add(label)
        panel.add(Box.createHorizontalStrut(8))

        borderColorSwatch.setPreferredSize(Dimension(32, 24))
        borderColorSwatch.setMaximumSize(Dimension(32, 24))
        borderColorSwatch.setMinimumSize(Dimension(32, 24))
        borderColorSwatch.onClick = { showBorderColorChooser() }

        borderSolidColorLabel = JBLabel(toHexRGBA(currentBorderColor))
        borderSolidColorLabel?.alignmentX = Component.LEFT_ALIGNMENT

        panel.add(borderColorSwatch)
        panel.add(Box.createHorizontalStrut(8))
        panel.add(borderSolidColorLabel!!)
        panel.add(Box.createHorizontalGlue())
        return panel
    }

    private fun createBorderGradientEditorPanel(): JPanel {
        val panel = row()

        val label = JBLabel("Gradient:")
        label.alignmentX = Component.LEFT_ALIGNMENT
        panel.add(label)
        panel.add(Box.createHorizontalStrut(8))

        val settings = PluginSettings.getInstance()
        val stops = settings.getBorderGradientStops().toMutableList()
        borderGradientEditor = GradientEditor(stops) { updatedStops ->
            settings.setBorderGradientStops(updatedStops)
            borderAnglePicker?.updateGradientStops(updatedStops)
            refreshPreview()
        }
        borderGradientEditor!!.preferredSize = Dimension(200, 32)
        borderGradientEditor!!.maximumSize = Dimension(400, 32)
        panel.add(borderGradientEditor!!)

        panel.add(Box.createHorizontalGlue())
        return panel
    }

    private fun createBorderGradientAnglePanel(): JPanel {
        val panel = row()
        val initialAngle = PluginSettings.getInstance().state.borderGradientAngle

        // Get current gradient stops from border gradient editor
        val stops = borderGradientEditor?.getStops() ?: emptyList()

        borderAnglePicker = CircularAnglePicker(
            initialAngle = initialAngle,
            onAngleChange = { angle ->
                borderAngleTextField?.text = angle.toString()
                refreshPreview()
            }
        )
        borderAnglePicker!!.updateGradientStops(stops)
        val label = JBLabel("Angle:")
        label.alignmentX = Component.LEFT_ALIGNMENT
        panel.add(label)
        panel.add(Box.createHorizontalStrut(8))
        panel.add(borderAnglePicker!!)
        panel.add(Box.createHorizontalStrut(8))

        // Angle text input field
        borderAngleTextField = javax.swing.JTextField(4)
        borderAngleTextField?.maximumSize = Dimension(50, 24)
        borderAngleTextField?.horizontalAlignment = SwingConstants.RIGHT
        borderAngleTextField?.text = "${initialAngle}"

        // DocumentFilter to restrict input to digits 0-359
        (borderAngleTextField?.document as? javax.swing.text.PlainDocument)?.setDocumentFilter(object : DocumentFilter() {
            override fun insertString(fb: FilterBypass, offset: Int, string: String?, attr: javax.swing.text.AttributeSet?) {
                string?.let { s ->
                    val currentText = fb.document.getText(0, fb.document.length)
                    val newText = currentText + s
                    if (s.all { it.isDigit() } && newText.toIntOrNull()?.let { it in 0..359 } == true) {
                        super.insertString(fb, offset, s, attr)
                    }
                }
            }

            override fun replace(fb: FilterBypass, offset: Int, length: Int, text: String?, attrs: javax.swing.text.AttributeSet?) {
                text?.let { t ->
                    val currentText = fb.document.getText(0, fb.document.length)
                    val newText = currentText.substring(0, offset) + t + currentText.substring(offset + length)
                    if (t.all { it.isDigit() } && newText.toIntOrNull()?.let { it in 0..359 } == true) {
                        super.replace(fb, offset, length, t, attrs)
                    }
                }
            }

            override fun remove(fb: FilterBypass, offset: Int, length: Int) {
                val currentText = fb.document.getText(0, fb.document.length)
                val newText = currentText.substring(0, offset) + currentText.substring(offset + length)
                if (newText.isEmpty() || newText.toIntOrNull()?.let { it in 0..359 } == true) {
                    super.remove(fb, offset, length)
                }
            }
        })

        // Update angle on text change (not just Enter)
        borderAngleTextField?.document?.addDocumentListener(object : javax.swing.event.DocumentListener {
            override fun insertUpdate(e: javax.swing.event.DocumentEvent) { updateBorderAngleFromTextField() }
            override fun removeUpdate(e: javax.swing.event.DocumentEvent) { updateBorderAngleFromTextField() }
            override fun changedUpdate(e: javax.swing.event.DocumentEvent) { updateBorderAngleFromTextField() }

            private fun updateBorderAngleFromTextField() {
                val text = borderAngleTextField?.text?.trim() ?: return
                val angle = text.toIntOrNull()?.coerceIn(0, 359)
                if (angle != null) {
                    borderAnglePicker?.setAngle(angle)
                    refreshPreview()
                }
            }
        })

        panel.add(borderAngleTextField!!)
        panel.add(Box.createHorizontalStrut(8))
        borderGradientAngleLabel.text = "°"
        panel.add(borderGradientAngleLabel)
        panel.add(Box.createHorizontalGlue()) // Push everything left
        return panel
    }

    private fun createAnimationSpeedPanel(): JPanel {
        val panel = row()
        animationSpeedSlider.majorTickSpacing = PluginSettingsState.ANIMATION_SPEED_STEPS_PER_UNIT
        animationSpeedSlider.paintTicks = true
        animationSpeedSlider.paintLabels = false
        animationSpeedSlider.preferredSize = Dimension(240, 32)
        animationSpeedSlider.maximumSize = Dimension(240, 32)
        animationSpeedSlider.toolTipText = "Highlight move speed"
        animationSpeedSlider.addChangeListener {
            updateAnimationSpeedLabel()
            refreshPreview()
        }
        val label = JBLabel("Speed:")
        label.alignmentX = Component.LEFT_ALIGNMENT
        panel.add(label)
        panel.add(Box.createHorizontalStrut(8))
        panel.add(animationSpeedSlider)
        panel.add(Box.createHorizontalStrut(8))
        animationSpeedValueLabel.alignmentX = Component.LEFT_ALIGNMENT
        panel.add(animationSpeedValueLabel)
        panel.add(Box.createHorizontalGlue())
        updateAnimationSpeedLabel()
        return panel
    }

    private fun createAnimationCurvePanel(): JPanel {
        val panel = row()
        animationCurveCombo.renderer = object : ListCellRenderer<AnimationCurve> {
            override fun getListCellRendererComponent(
                list: JList<out AnimationCurve>?,
                value: AnimationCurve?,
                index: Int,
                isSelected: Boolean,
                cellHasFocus: Boolean
            ): Component = JBLabel(value?.displayName ?: "")
        }
        animationCurveCombo.preferredSize = Dimension(140, 24)
        animationCurveCombo.maximumSize = Dimension(140, 24)
        animationCurveCombo.toolTipText = "Easing curve for the highlight movement"
        val label = JBLabel("Curve:")
        label.alignmentX = Component.LEFT_ALIGNMENT
        panel.add(label)
        panel.add(Box.createHorizontalStrut(8))
        panel.add(animationCurveCombo)
        panel.add(Box.createHorizontalGlue())
        return panel
    }

    /** "0.1x" .. "3x"; whole scales drop the decimals. */
    internal fun animationSpeedLabel(scale: Float?): String {
        if (scale == null) return ""
        val text = if (scale == scale.toInt().toFloat()) scale.toInt().toString()
        else String.format(java.util.Locale.ROOT, "%.1f", scale)
        return "${text}x"
    }

    private fun updateAnimationSpeedLabel() {
        animationSpeedValueLabel.text = animationSpeedLabel(getAnimationSpeedScale())
    }

    private fun setupAnimationListener() {
        enableAnimation.addActionListener {
            SwingUtilities.invokeLater {
                updateAnimationSettingsVisibility()
                refreshPreview()
            }
        }
        enableAnimation.addChangeListener {
            SwingUtilities.invokeLater {
                updateAnimationSettingsVisibility()
                refreshPreview()
            }
        }
        animationCurveCombo.addActionListener { refreshPreview() }
    }

    /** Speed and curve only matter while animation is on. */
    private fun updateAnimationSettingsVisibility() {
        val enabled = enableAnimation.isSelected
        animationSpeedPanel.isVisible = enabled
        animationSpeedPanel.isEnabled = enabled
        animationSpeedPanel.components.forEach { it.isEnabled = enabled }
        animationCurvePanel.isVisible = enabled
        animationCurvePanel.isEnabled = enabled
        animationCurvePanel.components.forEach { it.isEnabled = enabled }
        mainPanel?.revalidate()
        mainPanel?.repaint()
    }

    private fun createBorderWidthPanel(): JPanel = createNumberPanel(
        label = "Border width:",
        initial = PluginSettings.getInstance().state.borderWidth,
        min = 0.1f,
        max = 20f,
        suffix = "px",
        fieldSetter = { borderWidthField = it }
    )

    private fun createCornerArcPanel(): JPanel = createNumberPanel(
        label = "Corner arc:",
        initial = PluginSettings.getInstance().state.cornerArc,
        min = 0f,
        max = 50f,
        suffix = "px",
        fieldSetter = { cornerArcField = it }
    )

    private fun createBorderStylePanel(): JPanel {
        val panel = row()
        borderStyleCombo.renderer = object : ListCellRenderer<BorderStyle> {
            override fun getListCellRendererComponent(
                list: JList<out BorderStyle>?,
                value: BorderStyle?,
                index: Int,
                isSelected: Boolean,
                cellHasFocus: Boolean
            ): Component = JBLabel(borderStyleLabel(value))
        }
        borderStyleCombo.setPreferredSize(Dimension(140, 24))
        borderStyleCombo.setMaximumSize(Dimension(140, 24))
        val label = JBLabel("Style:")
        label.alignmentX = Component.LEFT_ALIGNMENT
        panel.add(label)
        panel.add(Box.createHorizontalStrut(8))
        panel.add(borderStyleCombo)
        panel.add(Box.createHorizontalGlue())
        return panel
    }

    private fun borderStyleLabel(style: BorderStyle?): String = when (style) {
        BorderStyle.SOLID -> "Solid"
        BorderStyle.DASHED -> "Dashed"
        BorderStyle.DOTTED -> "Dotted"
        BorderStyle.DASH_DOT -> "Dash-dot"
        BorderStyle.LONG_DASH -> "Long dash"
        null -> ""
    }

    private fun createBorderGapPanel(
        label: String,
        initial: Float,
        fieldSetter: (javax.swing.JTextField) -> Unit
    ): JPanel = createNumberPanel(
        label = label,
        initial = initial,
        min = 0f,
        max = 50f,
        suffix = "px",
        fieldSetter = fieldSetter
    )

    /** A labelled decimal field that accepts values in [min]..[max]. */
    private fun createNumberPanel(
        label: String,
        initial: Float,
        min: Float,
        max: Float,
        suffix: String,
        fieldSetter: (javax.swing.JTextField) -> Unit
    ): JPanel {
        val panel = row()

        val labelComponent = JBLabel(label)
        labelComponent.alignmentX = Component.LEFT_ALIGNMENT
        panel.add(labelComponent)
        panel.add(Box.createHorizontalStrut(8))

        val field = javax.swing.JTextField(formatNumber(initial), 4)
        field.maximumSize = Dimension(50, 24)
        field.horizontalAlignment = SwingConstants.RIGHT
        fieldSetter(field)

        (field.document as? javax.swing.text.PlainDocument)?.setDocumentFilter(object : DocumentFilter() {
            private fun acceptable(text: String): Boolean =
                text.isEmpty() || text == "." || text.toFloatOrNull()?.let { it in min..max } == true

            override fun insertString(fb: FilterBypass, offset: Int, string: String?, attr: javax.swing.text.AttributeSet?) {
                string?.let { s ->
                    val current = fb.document.getText(0, fb.document.length)
                    if (s.isNotBlank() && s.all { it.isDigit() || it == '.' } &&
                        acceptable(current.substring(0, offset) + s + current.substring(offset))) {
                        super.insertString(fb, offset, s, attr)
                    }
                }
            }

            override fun replace(fb: FilterBypass, offset: Int, length: Int, text: String?, attrs: javax.swing.text.AttributeSet?) {
                text?.let { t ->
                    val current = fb.document.getText(0, fb.document.length)
                    val next = current.substring(0, offset) + t + current.substring(offset + length)
                    if (t.isNotBlank() && t.all { it.isDigit() || it == '.' } && acceptable(next)) {
                        super.replace(fb, offset, length, t, attrs)
                    }
                }
            }

            override fun remove(fb: FilterBypass, offset: Int, length: Int) {
                val current = fb.document.getText(0, fb.document.length)
                val next = current.substring(0, offset) + current.substring(offset + length)
                if (acceptable(next)) super.remove(fb, offset, length)
            }
        })

        field.document.addDocumentListener(object : javax.swing.event.DocumentListener {
            override fun insertUpdate(e: javax.swing.event.DocumentEvent) { refreshPreview() }
            override fun removeUpdate(e: javax.swing.event.DocumentEvent) { refreshPreview() }
            override fun changedUpdate(e: javax.swing.event.DocumentEvent) { refreshPreview() }
        })

        panel.add(field)
        panel.add(Box.createHorizontalStrut(4))
        panel.add(JBLabel(suffix))
        panel.add(Box.createHorizontalGlue())
        return panel
    }

    internal fun formatNumber(value: Float): String =
        if (value == value.toInt().toFloat()) value.toInt().toString() else value.toString()

    private fun createBackgroundStartColorPanel(): JPanel {
        val panel = row()

        val label = JBLabel("Background color:")
        label.alignmentX = Component.LEFT_ALIGNMENT
        panel.add(label)
        panel.add(Box.createHorizontalStrut(8))

        backgroundStartColorSwatch.setPreferredSize(Dimension(32, 24))
        backgroundStartColorSwatch.setMaximumSize(Dimension(32, 24))
        backgroundStartColorSwatch.setMinimumSize(Dimension(32, 24))
        backgroundStartColorSwatch.onClick = { showBackgroundStartColorChooser() }

        backgroundStartColorLabel = JBLabel(toHexRGBA(currentBackgroundStartColor))
        backgroundStartColorLabel?.alignmentX = Component.LEFT_ALIGNMENT

        panel.add(backgroundStartColorSwatch)
        panel.add(Box.createHorizontalStrut(8))
        panel.add(backgroundStartColorLabel!!)
        panel.add(Box.createHorizontalGlue())
        return panel
    }

    private fun createGradientEditorPanel(): JPanel {
        val panel = row()

        val label = JBLabel("Gradient:")
        label.alignmentX = Component.LEFT_ALIGNMENT
        panel.add(label)
        panel.add(Box.createHorizontalStrut(8))

        val settings = PluginSettings.getInstance()
        // settings.getGradientStops() already returns List<GradientStop> with Int color (ARGB)
        val stops = settings.getGradientStops().toMutableList()
        gradientEditor = GradientEditor(stops) { updatedStops ->
            // updatedStops are GradientStop with Int color, just pass them directly
            settings.setGradientStops(updatedStops)
            anglePicker?.updateGradientStops(updatedStops)
            refreshPreview()
        }
        gradientEditor!!.preferredSize = Dimension(200, 32)
        gradientEditor!!.maximumSize = Dimension(400, 32)
        panel.add(gradientEditor!!)

        panel.add(Box.createHorizontalGlue())
        return panel
    }

    private fun toArgbInt(color: Color): Int {
        return (color.alpha shl 24) or (color.red shl 16) or (color.green shl 8) or color.blue
    }

    private fun intToColor(argb: Int): Color {
        return Color(
            (argb shr 16) and 0xFF,
            (argb shr 8) and 0xFF,
            argb and 0xFF,
            (argb shr 24) and 0xFF
        )
    }

    private fun createGradientAnglePanel(): JPanel {
        val panel = row()
        val initialAngle = PluginSettings.getInstance().state.gradientAngle

        // Get current gradient stops from gradient editor
        val stops = gradientEditor?.getStops() ?: emptyList()

        anglePicker = CircularAnglePicker(
            initialAngle = initialAngle,
            onAngleChange = { angle ->
                angleTextField?.text = angle.toString()
                refreshPreview()
            }
        )
        anglePicker!!.updateGradientStops(stops)
        val label = JBLabel("Angle:")
        label.alignmentX = Component.LEFT_ALIGNMENT
        panel.add(label)
        panel.add(Box.createHorizontalStrut(8))
        panel.add(anglePicker!!)
        panel.add(Box.createHorizontalStrut(8))

        // Angle text input field
        angleTextField = javax.swing.JTextField(4)
        angleTextField?.maximumSize = Dimension(50, 24)
        angleTextField?.horizontalAlignment = SwingConstants.RIGHT
        angleTextField?.text = "${initialAngle}"

        // DocumentFilter to restrict input to digits 0-359
        (angleTextField?.document as? javax.swing.text.PlainDocument)?.setDocumentFilter(object : DocumentFilter() {
            override fun insertString(fb: FilterBypass, offset: Int, string: String?, attr: javax.swing.text.AttributeSet?) {
                string?.let { s ->
                    val currentText = fb.document.getText(0, fb.document.length)
                    val newText = currentText + s
                    if (s.all { it.isDigit() } && newText.toIntOrNull()?.let { it in 0..359 } == true) {
                        super.insertString(fb, offset, s, attr)
                    }
                }
            }

            override fun replace(fb: FilterBypass, offset: Int, length: Int, text: String?, attrs: javax.swing.text.AttributeSet?) {
                text?.let { t ->
                    val currentText = fb.document.getText(0, fb.document.length)
                    val newText = currentText.substring(0, offset) + t + currentText.substring(offset + length)
                    if (t.all { it.isDigit() } && newText.toIntOrNull()?.let { it in 0..359 } == true) {
                        super.replace(fb, offset, length, t, attrs)
                    }
                }
            }

            override fun remove(fb: FilterBypass, offset: Int, length: Int) {
                val currentText = fb.document.getText(0, fb.document.length)
                val newText = currentText.substring(0, offset) + currentText.substring(offset + length)
                if (newText.isEmpty() || newText.toIntOrNull()?.let { it in 0..359 } == true) {
                    super.remove(fb, offset, length)
                }
            }
        })

        // Update angle on text change (not just Enter)
        angleTextField?.document?.addDocumentListener(object : javax.swing.event.DocumentListener {
            override fun insertUpdate(e: javax.swing.event.DocumentEvent) { updateAngleFromTextField() }
            override fun removeUpdate(e: javax.swing.event.DocumentEvent) { updateAngleFromTextField() }
            override fun changedUpdate(e: javax.swing.event.DocumentEvent) { updateAngleFromTextField() }

            private fun updateAngleFromTextField() {
                val text = angleTextField?.text?.trim() ?: return
                val angle = text.toIntOrNull()?.coerceIn(0, 359)
                if (angle != null) {
                    anglePicker?.setAngle(angle)
                    refreshPreview()
                }
            }
        })

        panel.add(angleTextField!!)
        panel.add(Box.createHorizontalStrut(8))
        gradientAngleLabel.text = "°"
        panel.add(gradientAngleLabel)
        panel.add(Box.createHorizontalGlue()) // Push everything left
        return panel
    }

    // Circular angle picker (dial/knob) - fixed 64x64 size
    internal class CircularAnglePicker(
        initialAngle: Int,
        private val onAngleChange: (Int) -> Unit
    ) : JPanel() {
        private var angle: Int = initialAngle.coerceIn(0, 359)
        private var dragging = false
        private var gradientStops: List<GradientStop> = emptyList()

        // Fixed size for the dial
        companion object {
            const val SIZE = 64
        }

        init {
            setOpaque(false)
            setToolTipText("Click and drag to set gradient angle (0-360°)")
            // Fixed size
            preferredSize = Dimension(SIZE, SIZE)
            minimumSize = Dimension(SIZE, SIZE)
            maximumSize = Dimension(SIZE, SIZE)

            addMouseListener(object : MouseAdapter() {
                override fun mousePressed(e: MouseEvent) {
                    dragging = true
                    updateAngleFromMouse(e)
                }

                override fun mouseReleased(e: MouseEvent) {
                    dragging = false
                }
            })

            addMouseMotionListener(object : MouseAdapter() {
                override fun mouseDragged(e: MouseEvent) {
                    if (dragging) updateAngleFromMouse(e)
                }
            })
        }

        private fun updateAngleFromMouse(e: MouseEvent) {
            val centerX = width / 2.0
            val centerY = height / 2.0
            val dx = e.x - centerX
            val dy = e.y - centerY
            val newAngle = (Math.toDegrees(Math.atan2(dy.toDouble(), dx.toDouble())) + 90).toInt()
            angle = (newAngle % 360 + 360) % 360
            onAngleChange(angle)
            repaint()
        }

        fun getAngle(): Int = angle
        fun setAngle(newAngle: Int) {
            angle = newAngle.coerceIn(0, 359)
            repaint()
        }

        fun updateGradientStops(stops: List<GradientStop>) {
            this.gradientStops = stops
            repaint()
        }

        private fun intToColor(argb: Int): Color {
            return Color(
                (argb shr 16) and 0xFF,
                (argb shr 8) and 0xFF,
                argb and 0xFF,
                (argb shr 24) and 0xFF
            )
        }

        override fun paintComponent(g: Graphics) {
            super.paintComponent(g)
            val g2d = g as Graphics2D
            g2d.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)

            val size = min(width.toDouble(), height.toDouble())
            val centerX = width / 2.0
            val centerY = height / 2.0
            val radius = (size * 0.4)

            // Indicator line direction (from center to arrowhead)
            val angleRad = Math.toRadians((angle - 90).toDouble())
            val indicatorX1 = centerX - radius * 0.9 * Math.cos(angleRad)
            val indicatorY1 = centerY - radius * 0.9 * Math.sin(angleRad)
            val indicatorX2 = centerX + radius * 0.9 * Math.cos(angleRad)
            val indicatorY2 = centerY + radius * 0.9 * Math.sin(angleRad)

            // Background circle with multi-stop gradient following indicator line direction
            // Start color at negative end, end color at positive end (arrowhead)
            val gradX1 = (centerX - radius * Math.cos(angleRad)).toFloat()
            val gradY1 = (centerY - radius * Math.sin(angleRad)).toFloat()
            val gradX2 = (centerX + radius * Math.cos(angleRad)).toFloat()
            val gradY2 = (centerY + radius * Math.sin(angleRad)).toFloat()

            // Create multi-stop gradient
            val paint = if (gradientStops.size >= 2) {
                val fractions = FloatArray(gradientStops.size)
                val colors = arrayOfNulls<Color>(gradientStops.size)
                for (i in gradientStops.indices) {
                    fractions[i] = gradientStops[i].position
                    colors[i] = intToColor(gradientStops[i].color)
                }
                LinearGradientPaint(gradX1, gradY1, gradX2, gradY2, fractions, colors, MultipleGradientPaint.CycleMethod.NO_CYCLE)
            } else if (gradientStops.size == 1) {
                val color = intToColor(gradientStops[0].color)
                GradientPaint(gradX1, gradY1, color, gradX2, gradY2, color, true)
            } else {
                GradientPaint(gradX1, gradY1, Color.WHITE, gradX2, gradY2, Color.WHITE, true)
            }
            g2d.paint = paint
            g2d.fillOval((centerX - radius).toInt(), (centerY - radius).toInt(), (radius * 2).toInt(), (radius * 2).toInt())

            // Inner circle (knob background)
            val innerRadius = radius * 0.6
            g2d.color = JBColor(Color(245, 245, 245), Color(45, 45, 45))
            g2d.fillOval((centerX - innerRadius).toInt(), (centerY - innerRadius).toInt(), (innerRadius * 2).toInt(), (innerRadius * 2).toInt())

            // Indicator line with black outline (full diameter)
            g2d.stroke = BasicStroke(3f)
            g2d.color = Color.BLACK
            g2d.drawLine(indicatorX1.toInt(), indicatorY1.toInt(), indicatorX2.toInt(), indicatorY2.toInt())

            g2d.stroke = BasicStroke(1.5f)
            g2d.color = JBColor(Color(60, 60, 60), Color(200, 200, 200))
            g2d.drawLine(indicatorX1.toInt(), indicatorY1.toInt(), indicatorX2.toInt(), indicatorY2.toInt())

            // Draw single arrowhead at positive end (indicatorX2, indicatorY2)
            val arrowSize = 6.0
            val arrowAngle1 = angleRad + Math.toRadians(150.0)
            val arrowAngle2 = angleRad - Math.toRadians(150.0)

            val arrowX1 = indicatorX2 + arrowSize * Math.cos(arrowAngle1)
            val arrowY1 = indicatorY2 + arrowSize * Math.sin(arrowAngle1)
            val arrowX2 = indicatorX2 + arrowSize * Math.cos(arrowAngle2)
            val arrowY2 = indicatorY2 + arrowSize * Math.sin(arrowAngle2)

            // Arrow outline
            g2d.stroke = java.awt.BasicStroke(2f)
            g2d.color = Color.BLACK
            g2d.drawLine(indicatorX2.toInt(), indicatorY2.toInt(), arrowX1.toInt(), arrowY1.toInt())
            g2d.drawLine(indicatorX2.toInt(), indicatorY2.toInt(), arrowX2.toInt(), arrowY2.toInt())

            // Arrow fill
            g2d.stroke = java.awt.BasicStroke(1f)
            g2d.color = JBColor(Color(60, 60, 60), Color(200, 200, 200))
            g2d.drawLine(indicatorX2.toInt(), indicatorY2.toInt(), arrowX1.toInt(), arrowY1.toInt())
            g2d.drawLine(indicatorX2.toInt(), indicatorY2.toInt(), arrowX2.toInt(), arrowY2.toInt())

            // Center dot
            g2d.fillOval((centerX - 3).toInt(), (centerY - 3).toInt(), 6, 6)

            // Tick marks at 90° intervals
            g2d.color = JBColor(Color(150, 150, 150), Color(100, 100, 100))
            g2d.stroke = java.awt.BasicStroke(1f)
            for (tick in 0..3) {
                val tickAngle = (tick * 90 - 90).toDouble()
                val tickRad = Math.toRadians(tickAngle)
                val x1 = centerX + radius * 1.05 * Math.cos(tickRad)
                val y1 = centerY + radius * 1.05 * Math.sin(tickRad)
                val x2 = centerX + radius * 1.15 * Math.cos(tickRad)
                val y2 = centerY + radius * 1.15 * Math.sin(tickRad)
                g2d.drawLine(x1.toInt(), y1.toInt(), x2.toInt(), y2.toInt())
            }
        }
    }

    private fun createSymbolTree(): JBScrollPane {
        val root = DefaultMutableTreeNode("Root")
        val languages = BraceListenerFactory.availableSymbolSettings

        for (lang in languages) {
            val languageNode = DefaultMutableTreeNode(lang.displayName)
            root.add(languageNode)

            for (category in lang.symbolCategories) {
                val categoryKey = "${lang.languageId}/${category.id}"
                val categoryCheckbox = categoryCheckBoxes[categoryKey] ?: continue
                categoryCheckbox.isOpaque = false
                categoryCheckbox.isOpaque = false

                val categoryPanel = JPanel()
                categoryPanel.layout = BoxLayout(categoryPanel, BoxLayout.X_AXIS)
                categoryPanel.isOpaque = false
                categoryPanel.add(categoryCheckbox)

                val categoryNode = DefaultMutableTreeNode(categoryPanel)
                languageNode.add(categoryNode)
            }
        }

        symbolTreeModel = DefaultTreeModel(root)
        symbolTree = Tree(symbolTreeModel!!)
        symbolTree!!.isRootVisible = false
        symbolTree!!.showsRootHandles = true
        symbolTree!!.isOpaque = false
        symbolTree!!.setCellRenderer(object : javax.swing.tree.DefaultTreeCellRenderer() {
            override fun getTreeCellRendererComponent(
                tree: JTree,
                value: Any,
                selected: Boolean,
                expanded: Boolean,
                leaf: Boolean,
                row: Int,
                hasFocus: Boolean
            ): Component {
                val node = value as DefaultMutableTreeNode
                val userObject = node.userObject
                return if (userObject is JPanel) userObject
                else super.getTreeCellRendererComponent(tree, value, selected, expanded, leaf, row, hasFocus)
            }
        })

        // Expand the default language group and all its categories
        if (symbolTree!!.rowCount > 0) symbolTree!!.expandRow(0)

        setupSymbolTreeListeners()

        // Handle checkbox clicks inside tree cells
        symbolTree!!.addMouseListener(object : MouseAdapter() {
            override fun mousePressed(e: MouseEvent) {
                val row = symbolTree!!.getRowForLocation(e.x, e.y)
                if (row == -1) return
                val node = symbolTree!!.getPathForRow(row)?.lastPathComponent as? DefaultMutableTreeNode ?: return
                val panel = node.userObject as? JPanel ?: return
                val checkbox = findCheckBox(panel) ?: return
                val rowBounds = symbolTree!!.getRowBounds(row)
                val checkboxBounds = checkbox.getBounds()
                val clickX = e.x - rowBounds.x
                val clickY = e.y - rowBounds.y
                if (clickX in checkboxBounds.x..(checkboxBounds.x + checkboxBounds.width) &&
                    clickY in checkboxBounds.y..(checkboxBounds.y + checkboxBounds.height)
                ) {
                    checkbox.doClick()
                    symbolTree!!.repaint(rowBounds)
                }
            }
        })

        return JBScrollPane(symbolTree!!)
    }

    private fun findCheckBox(panel: JPanel): JBCheckBox? {
        for (comp in panel.components) {
            if (comp is JBCheckBox) return comp
            if (comp is JPanel) {
                val found = findCheckBox(comp)
                if (found != null) return found
            }
        }
        return null
    }

    private fun setupSymbolTreeListeners() {
        val languages = BraceListenerFactory.availableSymbolSettings

        // Category checkbox listeners - one persisted flag per category
        for (lang in languages) {
            for (category in lang.symbolCategories) {
                val categoryKey = "${lang.languageId}/${category.id}"
                val checkbox = categoryCheckBoxes[categoryKey] ?: continue
                checkbox.addActionListener {
                    PluginSettings.getInstance().getState()
                        .setCategoryEnabled(lang.languageId, category.id, checkbox.isSelected)
                    refreshPreview()
                }
                checkbox.addChangeListener { refreshPreview() }
            }
        }
    }

    private fun setupColorButtons() {
        updateBackgroundStartColorButton()
        updateBorderColorButton()
    }

    private fun updateBorderColorButton() {
        borderColorSwatch.color = currentBorderColor
        borderColorSwatch.repaint()
        borderSolidColorLabel?.text = toHexRGBA(currentBorderColor)
    }

    private fun showBorderColorChooser() {
        val newColor = JColorChooser.showDialog(
            borderColorSwatch,
            "Choose Border Color",
            currentBorderColor
        )
        if (newColor != null) {
            currentBorderColor = newColor
            updateBorderColorButton()
            refreshPreview()
        }
    }

    private fun toHexRGBA(color: Color): String {
        return String.format("#%02X%02X%02X%02X", color.red, color.green, color.blue, color.alpha)
    }

    private fun updateBackgroundStartColorButton() {
        backgroundStartColorSwatch.color = currentBackgroundStartColor
        backgroundStartColorSwatch.repaint()
        backgroundStartColorLabel?.text = toHexRGBA(currentBackgroundStartColor)
    }

    private fun showBackgroundStartColorChooser() {
        val newColor = JColorChooser.showDialog(
            backgroundStartColorSwatch,
            "Choose Background Start Color",
            currentBackgroundStartColor
        )
        if (newColor != null) {
            currentBackgroundStartColor = newColor
            updateBackgroundStartColorButton()
            refreshPreview()
        }
    }

    private fun setupBackgroundModeListener() {
        backgroundModeCombo.addActionListener {
            SwingUtilities.invokeLater {
                updateGradientAngleVisibility()
                updateBackgroundColorPickers()
                refreshPreview()
            }
        }
    }

    private fun setupBorderModeListener() {
        borderModeCombo.addActionListener {
            SwingUtilities.invokeLater {
                updateBorderColorPickers()
                refreshPreview()
            }
        }
        // Gap fields only matter for the styles that use them.
        borderStyleCombo.addActionListener {
            SwingUtilities.invokeLater {
                updateBorderStylePanels()
                refreshPreview()
            }
        }
    }

    private fun setupEnableBorderListener() {
        enableBorder.addActionListener {
            SwingUtilities.invokeLater {
                updateBorderSettingsVisibility()
                refreshPreview()
            }
        }
        enableBorder.addChangeListener {
            SwingUtilities.invokeLater {
                updateBorderSettingsVisibility()
                refreshPreview()
            }
        }
    }

    /** Border shape/colour controls are only meaningful while the border is drawn. */
    private fun updateBorderSettingsVisibility() {
        val enabled = enableBorder.isSelected
        borderSettingsPanel.isEnabled = enabled
        borderSettingsPanel.isVisible = enabled
        borderSettingsLabel?.isVisible = enabled
        if (enabled) updateBorderStylePanels()
        mainPanel?.revalidate()
        mainPanel?.repaint()
    }

    /** Dash/dot gap rows appear only for the stroke patterns that use them. */
    private fun updateBorderStylePanels() {
        val style = borderStyleCombo.selectedItem as? BorderStyle ?: BorderStyle.SOLID
        val usesDash = style == BorderStyle.DASHED || style == BorderStyle.DASH_DOT || style == BorderStyle.LONG_DASH
        val usesDot = style == BorderStyle.DOTTED || style == BorderStyle.DASH_DOT
        borderDashGapPanel.isVisible = usesDash
        borderDotGapPanel.isVisible = usesDot
        mainPanel?.revalidate()
        mainPanel?.repaint()
    }

    private fun setupEnableBackgroundListener() {
        enableBackground.addActionListener {
            SwingUtilities.invokeLater {
                updateBackgroundSettingsVisibility()
                refreshPreview()
            }
        }
        enableBackground.addChangeListener {
            SwingUtilities.invokeLater {
                updateBackgroundSettingsVisibility()
                refreshPreview()
            }
        }
    }

    private fun updateBackgroundSettingsVisibility() {
        val enabled = enableBackground.isSelected
        backgroundSettingsPanel.isEnabled = enabled
        backgroundSettingsPanel.isVisible = enabled
        backgroundSettingsLabel?.isVisible = enabled
        // Also update the color pickers to reflect the enabled state
        updateBackgroundColorPickers()
        mainPanel?.revalidate()
        mainPanel?.repaint()
    }

    private fun updateGradientAngleVisibility() {
        val isGradient = backgroundModeCombo.selectedItem == BackgroundMode.GRADIENT
        gradientAnglePanel.isVisible = isGradient
        gradientAnglePanel.isEnabled = isGradient && enableBackground.isSelected
        gradientAnglePanel.components.forEach { it.isEnabled = isGradient && enableBackground.isSelected }
        mainPanel?.revalidate()
        mainPanel?.repaint()
    }

    private fun updateBackgroundColorPickers() {
        val isGradient = backgroundModeCombo.selectedItem == BackgroundMode.GRADIENT
        val enabled = enableBackground.isSelected

        // Gradient editor only for gradient mode
        gradientEditorPanel.isVisible = isGradient
        gradientEditorPanel.isEnabled = isGradient && enabled
        gradientEditorPanel.components.forEach { it.isEnabled = isGradient && enabled }

        // Background color picker only for solid mode (entire panel)
        backgroundStartColorPanel.isVisible = !isGradient
        backgroundStartColorPanel.isEnabled = enabled && !isGradient
        backgroundStartColorPanel.components.forEach { it.isEnabled = enabled && !isGradient }

        mainPanel?.revalidate()
        mainPanel?.repaint()
    }

    private fun updateBorderColorPickers() {
        val isGradient = borderModeCombo.selectedItem == BorderMode.GRADIENT

        // Gradient editor only for gradient mode
        borderGradientEditorPanel.isVisible = isGradient
        borderGradientEditorPanel.isEnabled = isGradient
        borderGradientEditorPanel.components.forEach { it.isEnabled = isGradient }

        // Border gradient angle panel only for gradient mode
        borderGradientAnglePanel.isVisible = isGradient
        borderGradientAnglePanel.isEnabled = isGradient
        borderGradientAnglePanel.components.forEach { it.isEnabled = isGradient }

        // Border solid color picker only for solid mode (entire panel)
        borderSolidColorPanel.isVisible = !isGradient
        borderSolidColorPanel.isEnabled = !isGradient
        borderSolidColorPanel.components.forEach { it.isEnabled = !isGradient }

        mainPanel?.revalidate()
        mainPanel?.repaint()
    }

    private fun setupSettingsListeners() {
        fun updateIndentEnabled() {
            excludeIndentWhenBracesTrimmed.isEnabled = excludeBracesFromHighlight.isSelected
        }
        excludeBracesFromHighlight.addActionListener {
            SwingUtilities.invokeLater {
                updateIndentEnabled()
                refreshPreview()
            }
        }
        excludeBracesFromHighlight.addChangeListener {
            SwingUtilities.invokeLater {
                updateIndentEnabled()
                refreshPreview()
            }
        }
        for (checkbox in listOf(
            excludeIndentWhenBracesTrimmed,
            onlyMultilineHighlight,
            removeHighlightWhenEmpty
        )) {
            checkbox.addActionListener { refreshPreview() }
            checkbox.addChangeListener { refreshPreview() }
        }
    }

    fun getPanel(): JPanel? {
        return rootPanel ?: mainPanel
    }

    @NotNull
    fun getBorderColor(): Color {
        return currentBorderColor
    }

    /** Points the border swatch at [color] and repaints it (used by Reset). */
    fun setBorderColor(color: Color) {
        currentBorderColor = color
        updateBorderColorButton()
        refreshPreview()
    }

    /** Points the background swatch at [color] and repaints it (used by Reset). */
    fun setBackgroundStartColor(color: Color) {
        currentBackgroundStartColor = color
        updateBackgroundStartColorButton()
        refreshPreview()
    }

    @NotNull
    fun getBackgroundStartColor(): Color {
        return currentBackgroundStartColor
    }

    @NotNull
    fun getBackgroundEndColor(): Color {
        return currentBackgroundEndColor
    }

    fun isBackgroundEnabled(): Boolean {
        return enableBackground.isSelected
    }

    fun getBackgroundMode(): BackgroundMode {
        return backgroundModeCombo.selectedItem as BackgroundMode
    }

    fun getGradientAngle(): Int {
        return anglePicker?.getAngle() ?: 0
    }

    fun getBorderMode(): BorderMode {
        return borderModeCombo.selectedItem as BorderMode
    }

    fun isBorderEnabled(): Boolean {
        return enableBorder.isSelected
    }

    fun getBorderWidth(): Float {
        return borderWidthField?.text?.trim()?.toFloatOrNull() ?: 1.5f
    }

    fun getCornerArc(): Float {
        return cornerArcField?.text?.trim()?.toFloatOrNull() ?: 6f
    }

    fun getBorderStyle(): BorderStyle {
        return borderStyleCombo.selectedItem as? BorderStyle ?: BorderStyle.SOLID
    }

    fun getBorderDashGap(): Float {
        return borderDashGapField?.text?.trim()?.toFloatOrNull() ?: 4f
    }

    fun getBorderDotGap(): Float {
        return borderDotGapField?.text?.trim()?.toFloatOrNull() ?: 4f
    }

    fun getBorderGradientStops(): List<GradientStop> {
        return borderGradientEditor?.getStops() ?: emptyList()
    }

    fun getGradientStops(): List<GradientStop> {
        return gradientEditor?.getStops() ?: emptyList()
    }

    fun getBorderGradientAngle(): Int {
        return borderAnglePicker?.getAngle() ?: 0
    }

    fun isAnimationEnabled(): Boolean = enableAnimation.isSelected

    /** Selected speed scale, snapped to the 0.1x..3x steps. */
    fun getAnimationSpeedScale(): Float =
        PluginSettingsState.animationSpeedFromSteps(animationSpeedSlider.value)

    /** Points the speed slider at [scale] (used by Reset). */
    fun setAnimationSpeedScale(scale: Float) {
        animationSpeedSlider.value = PluginSettingsState.animationSpeedSteps(scale)
        updateAnimationSpeedLabel()
    }

    fun getAnimationCurve(): AnimationCurve =
        animationCurveCombo.selectedItem as? AnimationCurve ?: AnimationCurve.EASE_OUT

    /** Points the curve combo at [curve] (used by Reset). */
    fun setAnimationCurve(curve: AnimationCurve) {
        animationCurveCombo.selectedItem = curve
    }

    fun dispose() {
        if (::preview.isInitialized) preview.dispose()
    }
}

// Gradient editor with multiple stops support
internal class GradientEditor(
    initialStops: List<GradientStop>,
    private val onStopsChange: (List<GradientStop>) -> Unit
) : JPanel() {
    private var stops = initialStops.toMutableList()
    private var selectedStopIndex: Int? = null
    private val handleRadius = 6
    private val trackHeight = 16

    init {
        setPreferredSize(Dimension(200, 32))
        setMaximumSize(Dimension(400, 32))
        setMinimumSize(Dimension(200, 32))
        setOpaque(false)

        addMouseListener(object : MouseAdapter() {
            override fun mousePressed(e: MouseEvent) {
                val index = findHandleAt(e.x)
                if (index != -1) {
                    selectedStopIndex = index
                } else if (e.clickCount == 2) {
                    // Double-click to add stop
                    val position = (e.x.toDouble() / width).coerceIn(0.0, 1.0).toFloat()
                    val color = getColorAtPosition(position)
                    addStop(position, color)
                }
            }

            override fun mouseReleased(e: MouseEvent) {
                selectedStopIndex = null
            }

            override fun mouseClicked(e: MouseEvent) {
                val index = findHandleAt(e.x)
                if (index != -1) {
                    if (e.button == MouseEvent.BUTTON3 && e.clickCount == 1) {
                        // Right-click to remove stop
                        if (stops.size > 2) {
                            removeStop(index)
                        }
                    } else if (e.button == MouseEvent.BUTTON1 && e.clickCount == 1) {
                        // Left-click on handle to change color
                        showColorChooserForStop(index)
                    }
                }
            }

            private fun showColorChooserForStop(index: Int) {
                val currentColor = intToColor(stops[index].color)
                val newColor = JColorChooser.showDialog(
                    this@GradientEditor,
                    "Choose Stop Color",
                    currentColor
                )
                if (newColor != null) {
                    val argb = (newColor.alpha shl 24) or (newColor.red shl 16) or (newColor.green shl 8) or newColor.blue
                    stops[index] = stops[index].copy(color = argb)
                    onStopsChange(stops.toList())
                    repaint()
                }
            }
        })

        addMouseMotionListener(object : MouseAdapter() {
            override fun mouseDragged(e: MouseEvent) {
                selectedStopIndex?.let { index ->
                    val position = (e.x.toDouble() / width).coerceIn(0.0, 1.0).toFloat()
                    moveStop(index, position)
                }
            }
        })
    }

    private fun findHandleAt(x: Int): Int {
        for (i in stops.indices) {
            val handleX = (stops[i].position * width).toInt()
            if (x in handleX - handleRadius..handleX + handleRadius) {
                return i
            }
        }
        return -1
    }

    private fun getColorAtPosition(position: Float): Color {
        if (stops.isEmpty()) return Color.WHITE
        if (stops.size == 1) return intToColor(stops[0].color)

        // Find surrounding stops
        for (i in 0 until stops.size - 1) {
            val start = stops[i]
            val end = stops[i + 1]
            if (position >= start.position && position <= end.position) {
                val t = if (end.position > start.position) {
                    (position - start.position) / (end.position - start.position)
                } else 0f
                return interpolateColor(intToColor(start.color), intToColor(end.color), t)
            }
        }
        return intToColor(stops.last().color)
    }

    private fun interpolateColor(c1: Color, c2: Color, t: Float): Color {
        val r = (c1.red + (c2.red - c1.red) * t).toInt()
        val g = (c1.green + (c2.green - c1.green) * t).toInt()
        val b = (c1.blue + (c2.blue - c1.blue) * t).toInt()
        val a = (c1.alpha + (c2.alpha - c1.alpha) * t).toInt()
        return Color(r, g, b, a)
    }

    private fun addStop(position: Float, color: Color) {
        val argb = (color.alpha shl 24) or (color.red shl 16) or (color.green shl 8) or color.blue
        val newStop = GradientStop(position, argb)
        // Insert in sorted order
        val insertIndex = stops.indexOfFirst { it.position > position }
        if (insertIndex == -1) stops.add(newStop) else stops.add(insertIndex, newStop)
        onStopsChange(stops.toList())
        repaint()
    }

    private fun removeStop(index: Int) {
        stops.removeAt(index)
        onStopsChange(stops.toList())
        repaint()
    }

    private fun moveStop(index: Int, newPosition: Float) {
        // Clamp position to not overlap adjacent stops
        val prevPos = if (index > 0) stops[index - 1].position else 0f
        val nextPos = if (index < stops.size - 1) stops[index + 1].position else 1f
        val clampedPos = newPosition.coerceIn(prevPos + 0.01f, nextPos - 0.01f)
        stops[index] = stops[index].copy(position = clampedPos)
        onStopsChange(stops.toList())
        repaint()
    }

    fun getStops(): List<GradientStop> = stops.toList()

    override fun paintComponent(g: Graphics) {
        super.paintComponent(g)
        val g2d = g as Graphics2D
        g2d.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)

        val trackY = (height - trackHeight) / 2
        val trackRect = java.awt.Rectangle(0, trackY, width, trackHeight)

        // Draw checkerboard background for transparency
        val tileSize = 4
        var y = trackY
        while (y < trackY + trackHeight) {
            var x = 0
            while (x < width) {
                val isEven = ((x / tileSize) + (y / tileSize)) % 2 == 0
                g2d.color = if (isEven) Color(200, 200, 200) else Color(230, 230, 230)
                g2d.fillRect(x, y, tileSize, tileSize)
                x += tileSize
            }
            y += tileSize
        }

        // Draw gradient track
        if (stops.size >= 2) {
            val fractions = FloatArray(stops.size)
            val colors = arrayOfNulls<Color>(stops.size)
            for (i in stops.indices) {
                fractions[i] = stops[i].position
                colors[i] = intToColor(stops[i].color)
            }
            val gradientPaint = LinearGradientPaint(
                0f, trackY.toFloat(), width.toFloat(), trackY.toFloat(),
                fractions, colors, MultipleGradientPaint.CycleMethod.NO_CYCLE
            )
            g2d.paint = gradientPaint
            g2d.fill(trackRect)
        } else if (stops.size == 1) {
            g2d.color = intToColor(stops[0].color)
            g2d.fill(trackRect)
        }

        // Draw border
        g2d.color = JBColor(Color(180, 180, 180), Color(100, 100, 100))
        g2d.draw(trackRect)

        // Draw handles
        for ((i, stop) in stops.withIndex()) {
            val handleX = (stop.position * width).toInt()
            val handleCenterY = height / 2
            val isSelected = selectedStopIndex == i

            // Handle background
            g2d.color = if (isSelected) JBColor(Color(0, 120, 215), Color(0, 120, 215)) else Color.WHITE
            g2d.fillOval(handleX - handleRadius, handleCenterY - handleRadius, handleRadius * 2, handleRadius * 2)

            // Handle border
            g2d.color = if (isSelected) Color.WHITE else JBColor(Color(180, 180, 180), Color(100, 100, 100))
            g2d.stroke = if (isSelected) java.awt.BasicStroke(2f) else java.awt.BasicStroke(1f)
            g2d.drawOval(handleX - handleRadius, handleCenterY - handleRadius, handleRadius * 2, handleRadius * 2)

            // Color indicator inside handle
            val innerRadius = handleRadius - 2
            g2d.color = intToColor(stop.color)
            g2d.fillOval(handleX - innerRadius, handleCenterY - innerRadius, innerRadius * 2, innerRadius * 2)
        }
    }

    private fun intToColor(argb: Int): Color {
        return Color(
            (argb shr 16) and 0xFF,
            (argb shr 8) and 0xFF,
            argb and 0xFF,
            (argb shr 24) and 0xFF
        )
    }
}

// Custom color swatch panel (not a JButton)
internal class ColorSwatchPanel : JPanel() {
    var color: Color = Color.WHITE
        set(value) {
            field = value
            repaint()
        }

    var onClick: (() -> Unit)? = null

    init {
        setPreferredSize(Dimension(32, 24))
        setMaximumSize(Dimension(32, 24))
        setMinimumSize(Dimension(32, 24))
        setOpaque(true)
        border = JBUI.Borders.customLine(JBColor(Color(180, 180, 180), Color(100, 100, 100)))

        addMouseListener(object : MouseAdapter() {
            override fun mouseClicked(e: MouseEvent) {
                if (isEnabled) onClick?.invoke()
            }

            override fun mouseEntered(e: MouseEvent) {
                if (isEnabled) cursor = Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)
            }

            override fun mouseExited(e: MouseEvent) {
                cursor = Cursor.getDefaultCursor()
            }
        })
    }

    override fun paintComponent(g: Graphics) {
        super.paintComponent(g)
        val g2d = g as Graphics2D
        g2d.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)

        // Draw checkerboard pattern for transparency visualization
        val tileSize = 4
        var y = 0
        while (y < height) {
            var x = 0
            while (x < width) {
                val isEven = ((x / tileSize) + (y / tileSize)) % 2 == 0
                g2d.color = if (isEven) Color(200, 200, 200) else Color(230, 230, 230)
                g2d.fillRect(x, y, tileSize, tileSize)
                x += tileSize
            }
            y += tileSize
        }

        // Draw the actual color on top
        g2d.color = color
        g2d.fillRect(0, 0, width, height)

        // Draw border
        g2d.color = JBColor(Color(180, 180, 180), Color(100, 100, 100))
        g2d.drawRect(0, 0, width - 1, height - 1)
    }
}