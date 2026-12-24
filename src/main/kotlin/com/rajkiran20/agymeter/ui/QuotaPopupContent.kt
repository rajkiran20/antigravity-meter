package com.rajkiran20.agymeter.ui

import com.rajkiran20.agymeter.model.IstTimeFormatter
import com.rajkiran20.agymeter.model.QuotaBucketId
import com.rajkiran20.agymeter.model.QuotaState
import com.rajkiran20.agymeter.service.QuotaPollingService
import com.intellij.icons.AllIcons
import com.intellij.openapi.options.ShowSettingsUtil
import com.intellij.openapi.project.Project
import com.intellij.ui.components.JBLabel
import com.intellij.util.ui.JBFont
import com.intellij.util.ui.JBUI
import java.awt.BorderLayout
import java.awt.Dimension
import java.awt.FlowLayout
import javax.swing.Box
import javax.swing.BoxLayout
import javax.swing.JButton
import javax.swing.JPanel
import javax.swing.JSeparator

class QuotaPopupContent(
    private val project: Project,
    private val onClosePopup: () -> Unit,
    private val onSizeChanged: () -> Unit
) : JPanel(BorderLayout()) {

    private val gemini5h = QuotaProgressBar("5-Hour Quota")
    private val geminiWeekly = QuotaProgressBar("Weekly Quota")
    private val claude5h = QuotaProgressBar("5-Hour Quota")
    private val claudeWeekly = QuotaProgressBar("Weekly Quota")

    private val refreshBtn = JButton(AllIcons.Actions.Refresh).apply {
        toolTipText = "Refresh Quota"
        isBorderPainted = false
        isContentAreaFilled = false
        preferredSize = Dimension(JBUI.scale(24), JBUI.scale(24))
        addActionListener { QuotaPollingService.getInstance().refreshNow(force = true) }
    }

    private val updatedLabel = JBLabel("Loading...").apply {
        font = JBFont.small()
        foreground = QuotaColorScheme.MUTED_TEXT
    }

    private val errorLabel = JBLabel().apply {
        font = JBFont.small()
        foreground = QuotaColorScheme.CRITICAL
        border = JBUI.Borders.emptyBottom(8)
        alignmentX = LEFT_ALIGNMENT
        isVisible = false
    }

    init {
        border = JBUI.Borders.empty(12, 14, 14, 14)

        val titleLabel = JBLabel("Antigravity Meter").apply {
            font = JBFont.h4().asBold()
        }
        val settingsBtn = JButton(AllIcons.General.Settings).apply {
            toolTipText = "Antigravity Meter Settings"
            isBorderPainted = false
            isContentAreaFilled = false
            preferredSize = Dimension(JBUI.scale(24), JBUI.scale(24))
            addActionListener {
                onClosePopup()
                ShowSettingsUtil.getInstance().showSettingsDialog(project, "Antigravity Meter")
            }
        }

        val headerActions = JPanel(FlowLayout(FlowLayout.RIGHT, 2, 0)).apply {
            isOpaque = false
            add(refreshBtn)
            add(settingsBtn)
        }
        val header = JPanel(BorderLayout()).apply {
            isOpaque = false
            border = JBUI.Borders.emptyBottom(8)
            add(titleLabel, BorderLayout.WEST)
            add(headerActions, BorderLayout.EAST)
        }

        val body = JPanel().apply {
            isOpaque = false
            layout = BoxLayout(this, BoxLayout.Y_AXIS)
            add(errorLabel)
            add(sectionTitle("Gemini"))
            add(gemini5h)
            add(geminiWeekly)
            add(Box.createVerticalStrut(6))
            add(JSeparator())
            add(Box.createVerticalStrut(8))
            add(sectionTitle("Claude / OpenAI"))
            add(claude5h)
            add(claudeWeekly)
            add(Box.createVerticalStrut(8))
        }

        val footer = JPanel(BorderLayout()).apply {
            isOpaque = false
            add(JSeparator(), BorderLayout.NORTH)
            val statusRow = JPanel(BorderLayout()).apply {
                isOpaque = false
                border = JBUI.Borders.emptyTop(8)
                add(updatedLabel, BorderLayout.WEST)
            }
            add(statusRow, BorderLayout.CENTER)
        }

        add(header, BorderLayout.NORTH)
        add(body, BorderLayout.CENTER)
        add(footer, BorderLayout.SOUTH)

        val polling = QuotaPollingService.getInstance()
        render(polling.state.value, polling.isRefreshing.value)
    }

    override fun getPreferredSize(): Dimension {
        val computed = super.getPreferredSize()
        return Dimension(maxOf(computed.width, JBUI.scale(340)), computed.height)
    }

    private fun sectionTitle(text: String): JBLabel = JBLabel(text).apply {
        font = JBFont.regular().asBold()
        alignmentX = LEFT_ALIGNMENT
        border = JBUI.Borders.emptyBottom(2)
    }

    fun render(state: QuotaState, isRefreshing: Boolean) {
        val wasErrorVisible = errorLabel.isVisible
        refreshBtn.isEnabled = !isRefreshing

        when (state) {
            is QuotaState.Loading -> {
                errorLabel.isVisible = false
                updatedLabel.text = "Refreshing..."
            }
            is QuotaState.Loaded -> {
                errorLabel.isVisible = false
                val snap = state.snapshot
                gemini5h.update(snap.bucket(QuotaBucketId.GEMINI_5H))
                geminiWeekly.update(snap.bucket(QuotaBucketId.GEMINI_WEEKLY))
                claude5h.update(snap.bucket(QuotaBucketId.CLAUDE_OPENAI_5H))
                claudeWeekly.update(snap.bucket(QuotaBucketId.CLAUDE_OPENAI_WEEKLY))
                updatedLabel.text = if (isRefreshing) {
                    "Refreshing..."
                } else {
                    "Updated ${IstTimeFormatter.formatLastUpdated(snap.fetchedAtEpochMs)}"
                }
            }
            is QuotaState.Error -> {
                errorLabel.text = "<html><body style='width:300px'>${state.message}</body></html>"
                errorLabel.isVisible = true
                val snap = state.lastSnapshot
                if (snap != null) {
                    gemini5h.update(snap.bucket(QuotaBucketId.GEMINI_5H))
                    geminiWeekly.update(snap.bucket(QuotaBucketId.GEMINI_WEEKLY))
                    claude5h.update(snap.bucket(QuotaBucketId.CLAUDE_OPENAI_5H))
                    claudeWeekly.update(snap.bucket(QuotaBucketId.CLAUDE_OPENAI_WEEKLY))
                    updatedLabel.text = if (isRefreshing) {
                        "Refreshing..."
                    } else {
                        "Stale (${IstTimeFormatter.formatLastUpdated(snap.fetchedAtEpochMs)})"
                    }
                } else {
                    updatedLabel.text = if (isRefreshing) "Refreshing..." else "Unavailable"
                }
            }
        }

        revalidate()
        repaint()
        if (wasErrorVisible != errorLabel.isVisible) {
            onSizeChanged()
        }
    }
}
