package com.rajkiran20.agymeter.ui

import com.rajkiran20.agymeter.service.QuotaPollingService
import com.intellij.openapi.actionSystem.AnAction
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.project.DumbAware

class RefreshQuotaAction : AnAction(), DumbAware {
    override fun actionPerformed(e: AnActionEvent) {
        QuotaPollingService.getInstance().refreshNow(force = true)
    }
}
