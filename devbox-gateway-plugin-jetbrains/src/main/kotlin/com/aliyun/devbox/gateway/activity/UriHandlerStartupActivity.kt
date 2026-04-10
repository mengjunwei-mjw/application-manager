package com.aliyun.devbox.gateway.activity

import com.aliyun.devbox.gateway.service.DevboxConnectionService
import com.intellij.openapi.application.ApplicationActivationListener
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.diagnostic.Logger
import com.intellij.openapi.project.Project
import com.intellij.openapi.startup.ProjectActivity
import com.intellij.util.messages.MessageBusConnection
import java.net.URI

/**
 * URI 处理器启动活动
 * 在 IDE 启动时注册 URI 协议处理器
 */
class UriHandlerStartupActivity : ProjectActivity {
    private val logger = Logger.getInstance(UriHandlerStartupActivity::class.java)
    private var messageBusConnection: MessageBusConnection? = null

    override suspend fun execute(project: Project) {
        logger.info("Initializing URI handler for Devbox Gateway")

        // 注册应用激活监听器
        registerActivationListener()

        // 检查是否有待处理的 URI
        checkPendingUri()
    }

    /**
     * 注册应用激活监听器
     */
    private fun registerActivationListener() {
        messageBusConnection = ApplicationManager.getApplication().messageBus.connect()
        messageBusConnection?.subscribe(
            ApplicationActivationListener.TOPIC,
            object : ApplicationActivationListener {
                override fun applicationActivated(ideFrame: com.intellij.openapi.wm.IdeFrame) {
                    // 应用激活时检查是否有新的 URI
                    checkPendingUri()
                }
            }
        )
    }

    /**
     * 检查并处理待处理的 URI
     */
    private fun checkPendingUri() {
        // 从系统属性或环境变量中获取待处理的 URI
        val pendingUri = System.getProperty("devbox.pending.uri")
            ?: System.getenv("DEVBOX_PENDING_URI")

        if (!pendingUri.isNullOrBlank()) {
            logger.info("Processing pending URI: $pendingUri")
            try {
                val uri = URI(pendingUri)
                handleUri(uri)
                // 清除已处理的 URI
                System.clearProperty("devbox.pending.uri")
            } catch (e: Exception) {
                logger.error("Failed to process pending URI", e)
            }
        }
    }

    /**
     * 处理 URI
     */
    private fun handleUri(uri: URI) {
        ApplicationManager.getApplication().invokeLater {
            DevboxConnectionService.getInstance().handleUri(uri)
        }
    }
}
