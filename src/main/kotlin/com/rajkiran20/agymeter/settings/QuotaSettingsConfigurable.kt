package com.rajkiran20.agymeter.settings

import com.rajkiran20.agymeter.model.QuotaState
import com.rajkiran20.agymeter.service.AgyBinaryResolver
import com.rajkiran20.agymeter.service.QuotaPollingService
import com.intellij.openapi.fileChooser.FileChooserDescriptorFactory
import com.intellij.openapi.ide.CopyPasteManager
import com.intellij.openapi.options.Configurable
import com.intellij.openapi.ui.ComboBox
import com.intellij.openapi.ui.TextFieldWithBrowseButton
import com.intellij.ui.components.JBCheckBox
import com.intellij.ui.components.JBLabel
import com.intellij.util.ui.FormBuilder
import com.intellij.util.ui.JBUI
import java.awt.BorderLayout
import java.awt.FlowLayout
import java.awt.datatransfer.StringSelection
import javax.swing.JButton
import javax.swing.JComponent
import javax.swing.JPanel

class QuotaSettingsConfigurable : Configurable {

    private val intervalOptions = arrayOf(5, 15, 30, 60)
    private lateinit var intervalCombo: ComboBox<Int>
    private lateinit var agyPathField: TextFieldWithBrowseButton
    private lateinit var notificationsCheckBox: JBCheckBox
    private lateinit var statusLabel: JBLabel
    private var rootPanel: JPanel? = null

    override fun getDisplayName(): String = "Antigravity Meter"

    override fun createComponent(): JComponent {
        intervalCombo = ComboBox(intervalOptions)
        agyPathField = TextFieldWithBrowseButton().apply {
            addBrowseFolderListener(
                "Select Antigravity CLI (agy)",
                "Choose the agy executable on macOS (leave blank for automatic detection)",
                null,
                FileChooserDescriptorFactory.createSingleFileNoJarsDescriptor()
            )
        }
        notificationsCheckBox = JBCheckBox("Show notifications when remaining quota drops to 20%, 10%, or 5%")
        statusLabel = JBLabel(" ").apply {
            border = JBUI.Borders.emptyTop(4)
        }

        val detectButton = JButton("Detect agy").apply {
            addActionListener {
                val detected = AgyBinaryResolver.resolve(agyPathField.text.trim())
                statusLabel.text = if (detected != null) {
                    "Detected: $detected"
                } else {
                    "Not found. Install Antigravity CLI or specify the path manually."
                }
            }
        }

        val copyRawButton = JButton("Copy Last Raw CLI JSON").apply {
            addActionListener {
                val snapshot = when (val st = QuotaPollingService.getInstance().state.value) {
                    is QuotaState.Loaded -> st.snapshot
                    is QuotaState.Error -> st.lastSnapshot
                    is QuotaState.Loading -> null
                }
                if (snapshot != null && snapshot.rawJson.isNotBlank()) {
                    CopyPasteManager.getInstance().setContents(StringSelection(snapshot.rawJson))
                    statusLabel.text = "Copied raw CLI output to clipboard."
                } else {
                    statusLabel.text = "No CLI output captured yet. Click the status bar icon first."
                }
            }
        }

        val actionsRow = JPanel(FlowLayout(FlowLayout.LEFT, 8, 0)).apply {
            add(detectButton)
            add(copyRawButton)
        }

        val form = FormBuilder.createFormBuilder()
            .addLabeledComponent(JBLabel("Background refresh interval (minutes):"), intervalCombo, 1, false)
            .addLabeledComponent(JBLabel("Custom agy CLI path (optional):"), agyPathField, 1, false)
            .addComponent(notificationsCheckBox, 8)
            .addComponent(actionsRow, 12)
            .addComponent(statusLabel, 4)
            .addComponentFillVertically(JPanel(), 0)
            .panel

        val container = JPanel(BorderLayout()).apply {
            border = JBUI.Borders.empty(8)
            add(form, BorderLayout.NORTH)
        }

        reset()
        rootPanel = container
        return container
    }

    override fun isModified(): Boolean {
        val state = QuotaSettingsState.getInstance().state
        return (intervalCombo.selectedItem as? Int) != state.pollIntervalMinutes ||
            agyPathField.text.trim() != state.customAgyPath ||
            notificationsCheckBox.isSelected != state.notificationsEnabled
    }

    override fun apply() {
        val state = QuotaSettingsState.getInstance().state
        state.pollIntervalMinutes = (intervalCombo.selectedItem as? Int) ?: 15
        state.customAgyPath = agyPathField.text.trim()
        state.notificationsEnabled = notificationsCheckBox.isSelected
        QuotaPollingService.getInstance().onSettingsChanged()
    }

    override fun reset() {
        val state = QuotaSettingsState.getInstance().state
        intervalCombo.selectedItem = if (state.pollIntervalMinutes in intervalOptions) state.pollIntervalMinutes else 15
        agyPathField.text = state.customAgyPath
        notificationsCheckBox.isSelected = state.notificationsEnabled
        statusLabel.text = " "
    }

    override fun disposeUIResources() {
        rootPanel = null
    }
}
