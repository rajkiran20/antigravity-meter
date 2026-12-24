package com.rajkiran20.agymeter.ui

import com.rajkiran20.agymeter.model.IstTimeFormatter
import com.rajkiran20.agymeter.model.QuotaBucketId
import com.rajkiran20.agymeter.model.QuotaSnapshot
import com.rajkiran20.agymeter.model.QuotaState
import com.rajkiran20.agymeter.service.QuotaPollingService
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.application.ModalityState
import com.intellij.openapi.project.Project
import com.intellij.openapi.ui.popup.JBPopup
import com.intellij.openapi.ui.popup.JBPopupFactory
import com.intellij.openapi.util.Disposer
import com.intellij.openapi.util.IconLoader
import com.intellij.openapi.wm.CustomStatusBarWidget
import com.intellij.openapi.wm.StatusBar
import com.intellij.openapi.wm.StatusBarWidget
import com.intellij.openapi.wm.StatusBarWidgetFactory
import com.intellij.ui.awt.RelativePoint
import com.intellij.util.ui.JBUI
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import java.awt.BasicStroke
import java.awt.Color
import java.awt.Cursor
import java.awt.Dimension
import java.awt.Graphics
import java.awt.Graphics2D
import java.awt.Point
import java.awt.RenderingHints
import java.awt.event.MouseAdapter
import java.awt.event.MouseEvent
import javax.swing.Icon
import javax.swing.JComponent

class QuotaStatusBarWidgetFactory : StatusBarWidgetFactory {

    override fun getId(): String = WIDGET_ID

    override fun getDisplayName(): String = "Antigravity Meter"

    override fun isAvailable(project: Project): Boolean = true

    override fun createWidget(project: Project): StatusBarWidget = QuotaStatusBarWidget(project)

    override fun disposeWidget(widget: StatusBarWidget) {
        Disposer.dispose(widget)
    }

    override fun canBeEnabledOn(statusBar: StatusBar): Boolean = true

    companion object {
        const val WIDGET_ID = "AntigravityMeterStatusBar"
    }
}

private class QuotaStatusBarWidget(private val project: Project) : CustomStatusBarWidget {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val iconBadge = AntigravityIconBadge(
        IconLoader.getIcon("/icons/antigravityStatus.svg", QuotaStatusBarWidgetFactory::class.java)
    ).apply {
        cursor = Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)
        toolTipText = "Antigravity Meter — Click to view & refresh"
        addMouseListener(object : MouseAdapter() {
            override fun mouseClicked(e: MouseEvent) {
                togglePopup()
            }
        })
    }

    private var activePopup: JBPopup? = null
    private var activePopupContent: QuotaPopupContent? = null

    override fun ID(): String = QuotaStatusBarWidgetFactory.WIDGET_ID

    override fun getComponent(): JComponent = iconBadge

    override fun install(statusBar: StatusBar) {
        val polling = QuotaPollingService.getInstance()
        scope.launch {
            combine(polling.state, polling.isRefreshing) { state, refreshing -> state to refreshing }
                .collect { (state, refreshing) ->
                    ApplicationManager.getApplication().invokeLater({
                        updateIndicator(state)
                        activePopupContent?.render(state, refreshing)
                    }, ModalityState.any())
                }
        }
    }

    private fun updateIndicator(state: QuotaState) {
        when (state) {
            is QuotaState.Loading -> {
                iconBadge.badgeColor = null
                iconBadge.toolTipText = "Fetching Antigravity usage quotas..."
            }
            is QuotaState.Loaded -> {
                val lowestPct = state.snapshot.lowestKnownBucket()?.remainingPercent
                iconBadge.badgeColor = QuotaColorScheme.badgeColorForPercent(lowestPct)
                iconBadge.toolTipText = buildTooltipHtml(state.snapshot, isStale = false)
            }
            is QuotaState.Error -> {
                if (state.lastSnapshot != null) {
                    val lowestPct = state.lastSnapshot.lowestKnownBucket()?.remainingPercent
                    iconBadge.badgeColor = QuotaColorScheme.badgeColorForPercent(lowestPct) ?: QuotaColorScheme.LOW
                    iconBadge.toolTipText = buildTooltipHtml(state.lastSnapshot, isStale = true)
                } else {
                    iconBadge.badgeColor = QuotaColorScheme.CRITICAL
                    iconBadge.toolTipText = "<html><b>Antigravity Meter Error</b><br/>${state.message}<br/><i>Click to retry</i></html>"
                }
            }
        }
        iconBadge.repaint()
    }

    private fun buildTooltipHtml(snapshot: QuotaSnapshot, isStale: Boolean): String {
        val rows = QuotaBucketId.entries.joinToString("") { id ->
            val b = snapshot.bucket(id)
            val pctText = b.remainingPercent?.let { "$it%" } ?: "N/A"
            val resetText = IstTimeFormatter.formatResetTime(b.resetAtEpochMs)
            "<tr><td><b>${id.displayName}</b></td><td style='padding:0 8px'><b>$pctText</b></td><td>$resetText</td></tr>"
        }
        val staleNote = if (isStale) "<br/><i>Showing cached data (last fetch failed)</i>" else ""
        return "<html><b>Antigravity Meter (IST)</b><table>$rows</table>Click to view progress bars &amp; refresh$staleNote</html>"
    }

    private fun togglePopup() {
        val existing = activePopup
        if (existing != null && existing.isVisible) {
            existing.cancel()
            activePopup = null
            activePopupContent = null
            return
        }

        // Auto-refresh on click (debounced in QuotaPollingService)
        QuotaPollingService.getInstance().refreshNow(force = false)

        val content = QuotaPopupContent(
            project = project,
            onClosePopup = {
                activePopup?.cancel()
                activePopup = null
                activePopupContent = null
            },
            onSizeChanged = {
                activePopup?.pack(true, true)
            }
        )
        activePopupContent = content

        val popup = JBPopupFactory.getInstance()
            .createComponentPopupBuilder(content, null)
            .setRequestFocus(true)
            .setCancelOnClickOutside(true)
            .setCancelOnWindowDeactivation(true)
            .createPopup()

        activePopup = popup
        content.doLayout()
        val pref = content.preferredSize
        val x = (iconBadge.width - pref.width).coerceAtMost(0)
        val y = -pref.height - JBUI.scale(8)
        popup.show(RelativePoint(iconBadge, Point(x, y)))
    }

    override fun dispose() {
        activePopup?.cancel()
        activePopup = null
        activePopupContent = null
        scope.cancel()
    }

    private class AntigravityIconBadge(private val icon: Icon) : JComponent() {
        var badgeColor: Color? = null
            set(value) {
                field = value
                repaint()
            }

        init {
            val w = JBUI.scale(26)
            val h = JBUI.scale(20)
            preferredSize = Dimension(w, h)
            minimumSize = Dimension(w, h)
            isOpaque = false
        }

        override fun paintComponent(g: Graphics) {
            val g2 = g.create() as Graphics2D
            try {
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)

                val iconX = (width - icon.iconWidth) / 2
                val iconY = (height - icon.iconHeight) / 2
                icon.paintIcon(this, g2, iconX, iconY)

                val dotColor = badgeColor
                if (dotColor != null) {
                    val dotSize = JBUI.scale(6)
                    val dotX = iconX + icon.iconWidth - dotSize + JBUI.scale(2)
                    val dotY = iconY - JBUI.scale(1)

                    // Subtle contrast ring so the dot pops against both light and dark status bars
                    g2.color = QuotaColorScheme.BADGE_RING
                    g2.stroke = BasicStroke(JBUI.scale(1).toFloat())
                    g2.fillOval(dotX - 1, dotY - 1, dotSize + 2, dotSize + 2)

                    g2.color = dotColor
                    g2.fillOval(dotX, dotY, dotSize, dotSize)
                }
            } finally {
                g2.dispose()
            }
        }
    }
}
