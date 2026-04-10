package com.aliyun.devbox.gateway.listener

import com.aliyun.devbox.gateway.service.DevboxConnectionService
import com.intellij.openapi.application.ApplicationActivationListener
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.diagnostic.Logger
import com.intellij.openapi.wm.IdeFrame
import java.io.RandomAccessFile
import java.nio.channels.FileLock
import java.nio.file.Paths

/**
 * URI 激活监听器
 * 通过文件锁机制实现跨进程 URI 传递
 */
class UriActivationListener : ApplicationActivationListener {
    private val logger = Logger.getInstance(UriActivationListener::class.java)

    companion object {
        private const val LOCK_FILE_NAME = ".devbox_uri_lock"
        private const val URI_FILE_NAME = ".devbox_pending_uri"
    }

    private val lockFile = Paths.get(System.getProperty("user.home"), LOCK_FILE_NAME).toFile()
    private val uriFile = Paths.get(System.getProperty("user.home"), URI_FILE_NAME).toFile()

    override fun applicationActivated(ideFrame: IdeFrame) {
        checkForNewUri()
    }

    /**
     * 检查是否有新的 URI 需要处理
     */
    private fun checkForNewUri() {
        try {
            if (!uriFile.exists()) {
                return
            }

            // 使用文件锁确保并发安全
            RandomAccessFile(lockFile, "rw").use { raf ->
                val lock: FileLock? = raf.channel.tryLock()
                if (lock != null) {
                    try {
                        if (uriFile.exists() && uriFile.length() > 0) {
                            val uri = uriFile.readText().trim()
                            if (uri.isNotEmpty()) {
                                logger.info("Found pending URI: $uri")
                                processUri(uri)
                                // 清空 URI 文件
                                uriFile.writeText("")
                            }
                        }
                    } finally {
                        lock.release()
                    }
                }
            }
        } catch (e: Exception) {
            logger.error("Error checking for new URI", e)
        }
    }

    /**
     * 处理 URI
     */
    private fun processUri(uriString: String) {
        try {
            val uri = java.net.URI(uriString)
            ApplicationManager.getApplication().invokeLater {
                DevboxConnectionService.getInstance().handleUri(uri)
            }
        } catch (e: Exception) {
            logger.error("Invalid URI: $uriString", e)
        }
    }
}
