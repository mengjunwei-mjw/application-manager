package com.aliyun.devbox.gateway.protocol

import com.aliyun.devbox.gateway.model.IdeType
import com.aliyun.devbox.gateway.service.DevboxConnectionService
import com.intellij.ide.CliResult
import com.intellij.ide.ProtocolHandler
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.diagnostic.Logger
import java.net.URI
import java.net.URLDecoder

/**
 * Devbox 协议处理器
 * 支持多 IDE：pycharm://, idea://, webstorm://, goland://, clion://, rider://, rubymine://, phpstorm://
 *
 * 当浏览器访问相应 scheme 链接时，IDE 会被激活，
 * 本处理器会检查 host 是否为 devbox 相关，如果是则处理连接。
 */
open class DevboxProtocolHandler(private val ideScheme: String) : ProtocolHandler {
    
    constructor() : this("pycharm") // 默认构造函数，用于 PyCharm
    
    private val logger = Logger.getInstance(DevboxProtocolHandler::class.java)

    companion object {
        // 支持的 host 标识符
        private val SUPPORTED_HOSTS = setOf(
            "aliyun-oos.aliyun-devbox",
            "devbox",
            "connect"
        )
    }

    override val scheme: String = ideScheme

    override suspend fun process(query: String): CliResult {
        logger.info("DevboxProtocolHandler.process called with scheme=$ideScheme, query=$query")

        // 解析 URI
        // query 格式: //host?params 或 host?params
        val uriString = if (query.startsWith("//")) {
            "$ideScheme:$query"
        } else {
            "$ideScheme://$query"
        }

        logger.info("Full URI string: $uriString")

        return try {
            val uri = URI(uriString)
            val host = uri.host?.lowercase()

            logger.info("Parsed URI - host: $host, path: ${uri.path}, query: ${uri.query}")

            if (host in SUPPORTED_HOSTS) {
                // 这是 Devbox 连接请求
                processDevboxUri(uri)
            } else {
                // 不是 Devbox 请求，返回成功让其他处理器继续处理
                logger.info("Host '$host' is not a Devbox host, skipping")
                CliResult(0, null)
            }
        } catch (e: Exception) {
            logger.error("Failed to process URI: $uriString", e)
            CliResult(1, "Failed to process Devbox connection: ${e.message}")
        }
    }

    /**
     * 处理 Devbox 连接 URI
     */
    private suspend fun processDevboxUri(uri: URI): CliResult {
        logger.info("Processing Devbox URI: $uri, scheme=$ideScheme")

        // 解析查询参数
        val params = parseQueryString(uri.query)
        logger.info("Parsed params: $params")

        // 验证必需参数
        val sshDomain = params["sshDomain"]
        val sshPort = params["sshPort"]
        val base64PrivateKey = params["base64PrivateKey"]
        val workingDir = params["workingDir"]
        val sshHostLabel = params["sshHostLabel"]

        if (sshDomain.isNullOrBlank() || sshPort.isNullOrBlank() ||
            base64PrivateKey.isNullOrBlank() || workingDir.isNullOrBlank() ||
            sshHostLabel.isNullOrBlank()) {
            logger.warn("Missing required parameters for Devbox connection")
            return CliResult(1, "Missing required connection parameters")
        }

        // 获取 IDE 类型
        val ideType = IdeType.fromScheme(ideScheme) ?: IdeType.PYCHARM
        logger.info("Using IDE type: ${ideType.displayName}")

        // 在主线程中处理连接
        ApplicationManager.getApplication().invokeLater {
            DevboxConnectionService.getInstance().handleUri(uri, ideType)
        }

        return CliResult(0, null)
    }

    /**
     * 解析查询字符串为键值对
     */
    private fun parseQueryString(query: String?): Map<String, String> {
        if (query.isNullOrBlank()) return emptyMap()

        return query.split("&")
            .mapNotNull { param ->
                val parts = param.split("=", limit = 2)
                if (parts.size == 2) {
                    parts[0] to URLDecoder.decode(parts[1], "UTF-8")
                } else null
            }
            .toMap()
    }
    
    // 各 IDE 专用的 ProtocolHandler 子类
    class Idea : DevboxProtocolHandler("idea")
    class WebStorm : DevboxProtocolHandler("webstorm")
    class GoLand : DevboxProtocolHandler("goland")
    class CLion : DevboxProtocolHandler("clion")
    class Rider : DevboxProtocolHandler("rider")
    class RubyMine : DevboxProtocolHandler("rubymine")
    class PhpStorm : DevboxProtocolHandler("phpstorm")
}
