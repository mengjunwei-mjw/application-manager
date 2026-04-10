package com.aliyun.devbox.gateway.action

import com.aliyun.devbox.gateway.service.DevboxConnectionService
import com.intellij.openapi.actionSystem.AnAction
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.ui.Messages

/**
 * 手动连接远程 Devbox 动作
 * 用于测试和手动触发连接
 */
class ConnectRemoteAction : AnAction("Connect to Devbox", "Connect to Aliyun Devbox instance", null) {

    override fun actionPerformed(e: AnActionEvent) {
        // 显示输入对话框，让用户输入连接 URI
        val uriString = Messages.showInputDialog(
            e.project,
            "Enter Devbox connection URI:\n(idea://aliyun-oos.aliyun-devbox?sshDomain=...)\n(pycharm://aliyun-oos.aliyun-devbox?sshDomain=...)",
            "Connect to Devbox",
            Messages.getQuestionIcon()
        )

        if (!uriString.isNullOrBlank()) {
            try {
                val uri = java.net.URI(uriString)
                DevboxConnectionService.getInstance().handleUri(uri)
            } catch (ex: Exception) {
                Messages.showErrorDialog(
                    e.project,
                    "Invalid URI: ${ex.message}",
                    "Connection Error"
                )
            }
        }
    }

    override fun update(e: AnActionEvent) {
        // 始终启用此动作
        e.presentation.isEnabledAndVisible = true
    }
}
