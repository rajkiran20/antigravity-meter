package com.rajkiran20.agymeter.ui

import com.rajkiran20.agymeter.model.IstTimeFormatter
import com.rajkiran20.agymeter.model.QuotaBucket
import com.intellij.ui.components.JBLabel
import com.intellij.util.ui.JBFont
import com.intellij.util.ui.JBUI
import java.awt.BorderLayout
import java.awt.Color
import java.awt.Dimension
import java.awt.Graphics
import java.awt.Graphics2D
import java.awt.RenderingHints
import javax.swing.Box
import javax.swing.BoxLayout
import javax.swing.JComponent
import javax.swing.JPanel

class QuotaProgressBar(title: String) : JPanel() {

    private val titleLabel = JBLabel(title).apply {
        font = JBFont.regular()
    }
    private val percentLabel = JBLabel("--%").apply {
        font = JBFont.regular().asBold()
    }
    private val resetLabel = JBLabel("Loading...").apply {
        font = JBFont.small()
        foreground = QuotaColorScheme.MUTED_TEXT
    }
    private val barCanvas = RoundedBarCanvas()

    init {
        isOpaque = false
        layout = BoxLayout(this, BoxLayout.Y_AXIS)
        border = JBUI.Borders.empty(4, 0, 5, 0)

        val header = JPanel(BorderLayout()).apply {
            isOpaque = false
            add(titleLabel, BorderLayout.WEST)
            add(percentLabel, BorderLayout.EAST)
            alignmentX = LEFT_ALIGNMENT
        }

        barCanvas.alignmentX = LEFT_ALIGNMENT
        resetLabel.alignmentX = LEFT_ALIGNMENT

        add(header)
        add(Box.createVerticalStrut(4))
        add(barCanvas)
        add(Box.createVerticalStrut(4))
        add(resetLabel)
    }

    fun update(bucket: QuotaBucket) {
        val pct = bucket.remainingPercent
        val color = QuotaColorScheme.colorForPercent(pct)
        percentLabel.text = if (pct != null) "$pct%" else "N/A"
        percentLabel.foreground = color
        barCanvas.updateProgress(pct ?: 0, color)

        val resetText = if (bucket.resetAtEpochMs != null) {
            "Resets ${IstTimeFormatter.formatResetWithCountdown(bucket.resetAtEpochMs)}"
        } else if (!bucket.available) {
            "Not available on current plan"
        } else {
            "Reset time unavailable"
        }
        resetLabel.text = resetText
    }

    private class RoundedBarCanvas : JComponent() {
        private var percent: Int = 0
        private var fillColor: Color = QuotaColorScheme.UNKNOWN

        init {
            preferredSize = Dimension(JBUI.scale(300), JBUI.scale(8))
            minimumSize = Dimension(JBUI.scale(160), JBUI.scale(8))
            maximumSize = Dimension(Int.MAX_VALUE, JBUI.scale(8))
            isOpaque = false
        }

        fun updateProgress(percent: Int, fillColor: Color) {
            this.percent = percent.coerceIn(0, 100)
            this.fillColor = fillColor
            repaint()
        }

        override fun paintComponent(g: Graphics) {
            val g2 = g.create() as Graphics2D
            try {
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
                val w = width
                val h = height
                val arc = h

                g2.color = QuotaColorScheme.TRACK_BG
                g2.fillRoundRect(0, 0, w, h, arc, arc)

                if (percent > 0) {
                    val fillW = ((w * percent) / 100.0).toInt().coerceAtLeast(h.coerceAtMost(w))
                    g2.color = fillColor
                    g2.fillRoundRect(0, 0, fillW, h, arc, arc)
                }
            } finally {
                g2.dispose()
            }
        }
    }
}
