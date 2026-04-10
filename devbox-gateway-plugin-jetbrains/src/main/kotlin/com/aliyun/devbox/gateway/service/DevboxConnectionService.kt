package com.aliyun.devbox.gateway.service

import com.aliyun.devbox.gateway.model.ConnectionParams
import com.aliyun.devbox.gateway.model.IdeType
import com.intellij.notification.NotificationGroupManager
import com.intellij.notification.NotificationType
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.components.Service
import com.intellij.openapi.components.service
import com.intellij.openapi.diagnostic.Logger
import com.intellij.openapi.progress.ProgressIndicator
import com.intellij.openapi.progress.ProgressManager
import com.intellij.openapi.progress.Task
import kotlinx.coroutines.*
import java.io.File
import java.net.URI
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/**
 * Devbox 连接服务
 * 负责处理 URI 协议、管理 SSH 配置和触发 Gateway 连接
 */
@Service(Service.Level.APP)
class DevboxConnectionService {
    private val logger = Logger.getInstance(DevboxConnectionService::class.java)
    private val sshConfigService = SshConfigService()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    companion object {
        fun getInstance(): DevboxConnectionService = service()
    }

    /**
     * 处理传入的 URI（兼容旧版本，默认使用 PyCharm）
     * 支持的 URI 格式: 
     * - idea://aliyun-oos.aliyun-devbox?sshDomain=xxx&sshPort=xxx&base64PrivateKey=xxx&workingDir=xxx&sshHostLabel=xxx
     * - pycharm://aliyun-oos.aliyun-devbox?sshDomain=xxx&sshPort=xxx&base64PrivateKey=xxx&workingDir=xxx&sshHostLabel=xxx
     */
    fun handleUri(uri: URI) {
        val scheme = uri.scheme?.lowercase() ?: "pycharm"
        val ideType = IdeType.fromScheme(scheme) ?: IdeType.PYCHARM
        handleUri(uri, ideType)
    }
    
    /**
     * 处理传入的 URI（支持指定 IDE 类型）
     */
    fun handleUri(uri: URI, ideType: IdeType) {
        logger.info("Handling URI: $uri, IDE type: ${ideType.displayName}")

        // 验证 host 是否为支持的值
        val host = uri.host?.lowercase()
        val supportedHosts = setOf("aliyun-oos.aliyun-devbox", "devbox", "connect")
        
        if (host !in supportedHosts) {
            logger.warn("Unsupported URI host: ${uri.host}")
            return
        }

        val queryParams = parseQueryString(uri.query)
        val params = ConnectionParams.fromQueryParams(queryParams)

        if (params == null || !params.isValid()) {
            showNotification("Invalid Connection Parameters", "Missing or invalid parameters in URI", NotificationType.ERROR)
            return
        }

        scope.launch {
            try {
                connectToRemote(params, ideType)
            } catch (e: Exception) {
                logger.error("Failed to connect to remote", e)
                showNotification("Connection Failed", e.message ?: "Unknown error", NotificationType.ERROR)
            }
        }
    }

    /**
     * 连接到远程 Devbox
     */
    private suspend fun connectToRemote(params: ConnectionParams, ideType: IdeType) {
        withContext(Dispatchers.IO) {
            logger.info("Connecting to remote SSH: ${params.sshHostLabel}, IDE: ${ideType.displayName}")

            // 1. 预处理 SSH 配置
            sshConfigService.preProcessSshConfig()

            // 2. 生成并写入 SSH 配置
            val (sshUser, sshHost) = params.parseSSHDomain()
            val sshConfigString = generateSshConfig(params, sshUser, sshHost)
            sshConfigService.writeSshConfig(params.sshHostLabel, sshConfigString)

            // 3. 创建私钥文件
            sshConfigService.createPrivateKeyFile(params.sshHostLabel, params.base64PrivateKey)
            
            // 4. 写入 JetBrains SSH 配置（关键：让 IDE 知道私钥路径）
            val identityFilePath = "~/.ssh/aliyun/applicationmanager/${params.sshHostLabel}"
            sshConfigService.writeJetBrainsSshConfig(
                sshHostLabel = params.sshHostLabel,
                sshHost = sshHost,
                sshUser = sshUser,
                sshPort = params.sshPort,
                identityFilePath = identityFilePath
            )

            // 5. 备份配置
            sshConfigService.backupSshConfig()

            logger.info("SSH config prepared")
            
            // 6. 检测并准备远程 IDE
            val idePath = prepareRemoteIde(params, sshHost, sshUser, ideType)
            
            if (idePath == null) {
                logger.error("Failed to prepare remote IDE")
                showNotification(
                    "IDE 准备失败",
                    "无法在远程服务器上准备 ${ideType.displayName} IDE",
                    NotificationType.ERROR
                )
                return@withContext
            }
            
            logger.info("Remote IDE ready at: $idePath")

            // 7. 通过 Gateway 打开远程工作区
            ApplicationManager.getApplication().invokeLater {
                openRemoteWorkspace(params, idePath, ideType)
            }
        }
    }

    /**
     * 生成 SSH 配置字符串
     */
    private fun generateSshConfig(params: ConnectionParams, sshUser: String, sshHost: String): String {
        return buildString {
            appendLine("Host ${params.sshHostLabel}")
            appendLine("    HostName $sshHost")
            appendLine("    User $sshUser")
            appendLine("    Port ${params.sshPort}")
            appendLine("    IdentityFile ~/.ssh/aliyun/applicationmanager/${params.sshHostLabel}")
            appendLine("    IdentitiesOnly yes")
            appendLine("    StrictHostKeyChecking no")
        }
    }

    /**
     * 打开远程工作区
     * 使用 Gateway UI 服务打开连接对话框，而不是直接调用 connect()
     */
    private fun openRemoteWorkspace(params: ConnectionParams, idePath: String, ideType: IdeType) {
        try {
            logger.info("Opening remote workspace for ${params.sshHostLabel} with idePath=$idePath")
            
            // 清理 Gateway 缓存，避免 FileAlreadyExistsException
            cleanupGatewayCache(ideType)
            
            // 使用 Gateway UIService 打开连接对话框
            // 这是正确的启动方式，会启动 Gateway 客户端进程
            val connected = openGatewayConnectionDialog(params, idePath)
            
            if (!connected) {
                logger.warn("Gateway connection dialog failed, showing manual guide")
                showManualConnectionGuide(params)
            }

        } catch (e: Exception) {
            logger.error("Error opening remote workspace", e)
            showManualConnectionGuide(params)
        }
    }
    
    /**
     * 使用 Gateway UIService 打开连接对话框
     * 这是正确的启动 Gateway 客户端的方式
     */
    private fun openGatewayConnectionDialog(params: ConnectionParams, idePath: String): Boolean {
        return try {
            logger.info("Opening Gateway connection dialog for ${params.sshHostLabel}")
            
            // 解析 SSH 域名
            val (sshUser, sshHost) = params.parseSSHDomain()
            
            // 使用 PluginManager 获取 Gateway 插件的类加载器
            val pluginManagerClass = Class.forName("com.intellij.ide.plugins.PluginManager")
            val getPluginMethod = pluginManagerClass.getMethod("getPlugin", Class.forName("com.intellij.openapi.extensions.PluginId"))
            
            // 获取 PluginId 类并创建实例
            val pluginIdClass = Class.forName("com.intellij.openapi.extensions.PluginId")
            val getIdMethod = pluginIdClass.getMethod("getId", String::class.java)
            val gatewayPluginId = getIdMethod.invoke(null, "com.jetbrains.gateway")
            
            // 获取 Gateway 插件
            val gatewayPlugin = getPluginMethod.invoke(null, gatewayPluginId)
            if (gatewayPlugin == null) {
                logger.warn("Gateway plugin not found")
                return false
            }
            
            // 获取插件的类加载器
            val pluginClassLoaderMethod = gatewayPlugin.javaClass.getMethod("getPluginClassLoader")
            val gatewayClassLoader = pluginClassLoaderMethod.invoke(gatewayPlugin) as ClassLoader
            
            // 使用 Gateway 插件的类加载器加载 GatewayUIService
            val gatewayUiServiceClass = Class.forName("com.jetbrains.gateway.api.GatewayUI", true, gatewayClassLoader)
            
            // 获取服务实例 - 使用接口类获取服务
            val getServiceMethod = ApplicationManager.getApplication().javaClass.getMethod("getService", Class::class.java)
            val gatewayUiService = getServiceMethod.invoke(ApplicationManager.getApplication(), gatewayUiServiceClass)
            
            if (gatewayUiService == null) {
                logger.warn("GatewayUIService not available")
                return false
            }
            
            logger.info("GatewayUIService obtained: $gatewayUiService")
            
            // 查找 connect 方法
            // connect 方法签名: connect(Map<String, String>, Function0<Unit>)
            val connectMethod = gatewayUiServiceClass.methods.find { m ->
                m.name == "connect" && m.parameterCount == 2
            }
            
            if (connectMethod == null) {
                logger.warn("connect method not found on GatewayUI")
                return false
            }
            
            logger.info("Found connect method: $connectMethod")
            connectMethod.isAccessible = true
            
            // 构建连接参数 Map
            val connectionParams = mapOf(
                "idePath" to idePath,
                "projectPath" to params.workingDir,
                "host" to sshHost,
                "port" to params.sshPort,
                "user" to sshUser,
                "type" to "ssh",
                "deploy" to "false",
                "newUi" to "true"
            )
            
            // 创建空的 lambda 函数 (Function0<Unit>)
            val emptyLambda: () -> Unit = { }
            
            // 调用 connect 方法 - 必须在 EDT 上执行
            ApplicationManager.getApplication().invokeLater {
                try {
                    connectMethod.invoke(gatewayUiService, connectionParams, emptyLambda)
                    logger.info("Gateway UI connect invoked successfully")
                } catch (e: Exception) {
                    logger.error("Gateway UI connect error", e)
                }
            }
            
            showNotification(
                "正在连接 Devbox",
                "正在打开 Gateway 连接对话框...",
                NotificationType.INFORMATION
            )
            
            true
        } catch (e: Exception) {
            logger.error("Error opening Gateway connection dialog", e)
            false
        }
    }
    
    /**
     * 通过反射调用 SshGatewayConnectionProvider.connect() 建立 SSH 远程开发连接
     * 
     * SshGatewayConnectionProvider 的 connect 方法接受 Map<String,String> 参数：
     * - "type" = "ssh" (CONNECTION_TYPE_SSH)
     * - "host" = SSH 主机地址
     * - "user" = SSH 用户名
     * - "port" = SSH 端口号
     * - "projectPath" = 远程项目路径
     * - "deploy" = "false" (不重新部署，使用已安装的 IDE)
     * - "idePath" = 远程 IDE 路径（deploy=false 时需要）
     */
    private fun invokeGatewayConnectionApi(params: ConnectionParams, idePath: String): Boolean {
        return try {
            val (sshUser, sshHost) = params.parseSSHDomain()
                
            logger.info("Attempting Gateway API connection to $sshHost")
                
            // 1. 获取 Gateway 插件的类加载器（JetBrains 插件使用隔离的类加载器）
            val gatewayPluginId = com.intellij.openapi.extensions.PluginId.getId("com.jetbrains.gateway")
            val gatewayPlugin = com.intellij.ide.plugins.PluginManagerCore.getPlugin(gatewayPluginId)
                
            if (gatewayPlugin == null) {
                logger.warn("Gateway plugin not found, is it installed?")
                return false
            }
                
            val gatewayClassLoader = gatewayPlugin.pluginClassLoader
            logger.info("Found Gateway plugin classLoader: $gatewayClassLoader")
                
            // 2. 使用 Gateway 类加载器加载 SshGatewayConnectionProvider 类
            val connectionProviderClass = try {
                Class.forName("com.jetbrains.gateway.ssh.connection.SshGatewayConnectionProvider", false, gatewayClassLoader)
            } catch (e: ClassNotFoundException) {
                logger.warn("SshGatewayConnectionProvider not found in Gateway plugin: ${e.message}")
                return false
            }
                
            logger.info("Loaded SshGatewayConnectionProvider class: $connectionProviderClass")
    
            // 3. 获取 Kotlin Companion 对象
            val companionField = try {
                connectionProviderClass.getDeclaredField("Companion")
            } catch (e: NoSuchFieldException) {
                logger.warn("Companion field not found: ${e.message}")
                return false
            }
    
            companionField.isAccessible = true
            val companion = companionField.get(null)
                
            if (companion == null) {
                logger.warn("Companion object is null")
                return false
            }
    
            logger.info("Got Companion object: $companion, class: ${companion.javaClass}")
    
            // 4. 创建 SshGatewayConnectionProvider 实例
            val provider = try {
                val constructor = connectionProviderClass.getDeclaredConstructor()
                constructor.newInstance()
            } catch (e: Exception) {
                logger.error("Failed to create SshGatewayConnectionProvider instance", e)
                return false
            }
    
            logger.info("Created SshGatewayConnectionProvider instance: $provider")
    
            // 5. 构建连接参数 Map
            // SshGatewayConnectionProvider 只支持 deploy=false
            // idePath 必须是远程服务器上已存在的 IDE 路径
                
            val buildNumber = com.intellij.openapi.application.ApplicationInfo.getInstance().build.asString()
            val productCode = com.intellij.openapi.application.ApplicationInfo.getInstance().build.productCode
                
            logger.info("Current IDE: productCode=$productCode, buildNumber=$buildNumber")
            logger.info("Using remote idePath: $idePath")
                
            val connectionParams = mutableMapOf(
                "type" to "ssh",
                "host" to sshHost,
                "user" to sshUser,
                "port" to params.sshPort,
                "projectPath" to params.workingDir,  // 使用传入的工作目录
                "deploy" to "false",  // SshGatewayConnectionProvider 只支持 false
                "idePath" to idePath,  // 远程服务器上的 IDE 路径
                "productCode" to productCode,
                "buildNumber" to buildNumber,
                "newUi" to "true"
            )
    
            logger.info("Gateway connection params: $connectionParams")
            
            // 5. 查找 connect 方法
            val connectMethod = try {
                val method = connectionProviderClass.declaredMethods.find { m ->
                    m.name == "connect" && m.parameterCount >= 2
                }
                if (method != null) {
                    logger.info("Found connect method on original class: static=${java.lang.reflect.Modifier.isStatic(method.modifiers)}")
                    method
                } else {
                    val companionClass = companion.javaClass
                    val companionMethod = companionClass.methods.find { m ->
                        m.name == "connect" && m.parameterCount >= 2
                    }
                    if (companionMethod != null) {
                        logger.info("Found connect method on Companion class via getMethods()")
                        companionMethod
                    } else {
                        logger.warn("connect method not found anywhere")
                        return false
                    }
                }
            } catch (e: Exception) {
                logger.error("Error finding connect method", e)
                return false
            }
            
            connectMethod.isAccessible = true
            logger.info("Found connect method: $connectMethod, params: ${connectMethod.parameterTypes.map { it.name }}")
            
            // 6. 通过协程方式调用 connect 方法
            scope.launch {
                try {
                    val continuationClass = Class.forName("kotlin.coroutines.Continuation")
                    
                    // 创建一个 Continuation 实现来处理结果
                    val continuation = java.lang.reflect.Proxy.newProxyInstance(
                        continuationClass.classLoader,
                        arrayOf(continuationClass)
                    ) { _, method, methodArgs ->
                        when (method.name) {
                            "getContext" -> kotlin.coroutines.EmptyCoroutineContext
                            "resumeWith" -> {
                                val result = methodArgs?.get(0)
                                logger.info("Gateway connect continuation resumed with result: $result")
                                
                                // 检查结果是否是 GatewayConnectionHandle
                                if (result != null && result.toString().contains("GatewayConnectionHandle")) {
                                    logger.info("Successfully obtained GatewayConnectionHandle")
                                    // Gateway 会自动处理客户端启动
                                }
                                null
                            }
                            else -> null
                        }
                    }
                    
                    logger.info("ConnectionRequestor is not an interface, passing null")
                    
                    val result = connectMethod.invoke(provider, connectionParams, null, continuation)
                    
                    logger.info("Gateway connect initial result: $result")
                } catch (e: Exception) {
                    logger.error("Gateway connect invocation error", e)
                }
            }
            
            showNotification(
                "正在连接 Devbox",
                "正在建立到 ${params.sshHostLabel} 的远程开发连接，请稍候...",
                NotificationType.INFORMATION
            )
            
            true
        } catch (e: Exception) {
            logger.error("invokeGatewayConnectionApi failed", e)
            false
        }
    }

    /**
     * 显示手动连接指南
     */
    private fun showManualConnectionGuide(params: ConnectionParams) {
        val message = buildString {
            appendLine("SSH configuration for '${params.sshHostLabel}' has been prepared.")
            appendLine("")
            appendLine("To connect manually:")
            appendLine("1. Go to: File → Remote Development → SSH → New Connection")
            appendLine("2. Or use terminal: ssh ${params.sshHostLabel}")
            appendLine("3. Working directory: ${params.workingDir}")
        }
        
        showNotification("SSH Config Ready", message, NotificationType.INFORMATION)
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
                    parts[0] to java.net.URLDecoder.decode(parts[1], "UTF-8")
                } else null
            }
            .toMap()
    }

    /**
     * 准备远程 IDE
     * 1. 检查远程服务器上是否已安装 PyCharm
     * 2. 如果没有，则下载并解压到指定目录
     * @return IDE 路径，如果准备失败则返回 null
     */
    private fun prepareRemoteIde(params: ConnectionParams, host: String, user: String, ideType: IdeType): String? {
        val privateKeyPath = getPrivateKeyPath(params.sshHostLabel)
        val port = params.sshPort.toIntOrNull() ?: 22
        
        logger.info("Preparing remote ${ideType.displayName} on $host:$port as $user")
        
        // 1. 检查是否已存在 IDE
        val existingIdePath = checkExistingIde(params, host, user, port, privateKeyPath, ideType)
        if (existingIdePath != null) {
            logger.info("Found existing IDE at: $existingIdePath")
            return existingIdePath
        }
        
        logger.info("No existing IDE found, downloading...")
        
        // 2. 下载 IDE
        showNotification("正在准备 IDE", "正在下载 ${ideType.displayName} 到远程服务器...", NotificationType.INFORMATION)
        
        val downloadedIdePath = downloadIde(params, host, user, port, privateKeyPath, ideType)
        if (downloadedIdePath != null) {
            logger.info("IDE downloaded to: $downloadedIdePath")
            showNotification("IDE 准备完成", "${ideType.displayName} 已安装到: $downloadedIdePath", NotificationType.INFORMATION)
            return downloadedIdePath
        }
        
        return null
    }
    
    /**
     * 获取私钥文件路径
     */
    private fun getPrivateKeyPath(sshHostLabel: String): String {
        val homeDir = System.getProperty("user.home")
        return "$homeDir/.ssh/aliyun/applicationmanager/$sshHostLabel"
    }
    
    /**
     * 检查远程服务器上是否已存在 IDE
     * 查找 ~/.cache/JetBrains/RemoteDev/dist/ 目录下所有包含 pycharm 的目录
     */
    private fun checkExistingIde(params: ConnectionParams, host: String, user: String, port: Int, privateKeyPath: String, ideType: IdeType): String? {
        // 检查所有包含特定 IDE 名称的目录（包括带 hash 前缀的目录名）
        val checkCommand = "ls -d ~/.cache/JetBrains/RemoteDev/dist/*${ideType.remoteDirName}* 2>/dev/null | head -1"
        val result = executeRemoteCommand(params, host, user, port, privateKeyPath, checkCommand)
        
        if (result.isSuccess && result.output.isNotEmpty()) {
            val idePath = result.output.trim()
            logger.info("Found existing IDE at: $idePath")
            
            // 验证该目录是否包含 bin/remote-dev-server.sh
            val verifyCommand = "ls $idePath/bin/remote-dev-server.sh 2>/dev/null && echo 'VALID' || echo 'INVALID'"
            val verifyResult = executeRemoteCommand(params, host, user, port, privateKeyPath, verifyCommand)
            
            if (verifyResult.isSuccess && verifyResult.output.contains("VALID")) {
                logger.info("IDE validation passed: $idePath")
                return idePath
            } else {
                logger.warn("IDE validation failed for: $idePath")
            }
        }
        
        return null
    }
    
    /**
     * 下载 IDE 到远程服务器
     * 使用 JetBrains 官方 CDN（自动重定向到中国 CDN），实时显示进度
     */
    private fun downloadIde(params: ConnectionParams, host: String, user: String, port: Int, privateKeyPath: String, ideType: IdeType): String? {
        // 使用 JetBrains 官方下载源（自动重定向到中国 CDN: download-cdn.clf.jetbrains.com.cn）
        // 速度比第三方镜像更快更稳定
        val downloadUrl = ideType.downloadUrl
        
        val installDir = "\$HOME/.cache/JetBrains/RemoteDev/dist"
        val archiveName = "${ideType.remoteDirName}.tar.gz"
        
        logger.info("Download URL (JetBrains CDN): $downloadUrl")
        logger.info("Install directory: $installDir")
        
        // 使用实时进度显示的下载方式
        return downloadIdeWithProgress(params, host, user, port, privateKeyPath, downloadUrl, installDir, archiveName, ideType)
    }
    
    /**
     * 带进度条的 IDE 下载
     * 使用 JetBrains ProgressManager 显示进度条
     */
    private fun downloadIdeWithProgress(
        params: ConnectionParams,
        host: String,
        user: String,
        port: Int,
        privateKeyPath: String,
        downloadUrl: String,
        installDir: String,
        archiveName: String,
        ideType: IdeType
    ): String? {
        val resultRef = AtomicReference<String?>(null)
        val errorRef = AtomicReference<Throwable?>(null)
        val log = logger  // 捕获 logger 引用
        
        // 使用 ProgressManager 显示进度条
        val task = object : Task.Backgroundable(null, "下载 ${ideType.displayName}", true) {
            override fun run(indicator: ProgressIndicator) {
                indicator.isIndeterminate = false
                indicator.text = "正在连接远程服务器..."
                indicator.fraction = 0.0
                
                try {
                    val privateKeyFile = File(privateKeyPath)
                    if (!privateKeyFile.exists()) {
                        log.error("Private key file not found: $privateKeyPath")
                        errorRef.set(Exception("Private key file not found"))
                        return
                    }
                    
                    indicator.text = "正在往远程服务器下载 ${ideType.displayName}..."
                    indicator.fraction = 0.05
                    
                    // 构建下载命令 - 使用 wget 带进度输出（每行输出进度）
                    val commands = buildString {
                        appendLine("mkdir -p $installDir")
                        appendLine("cd $installDir")
                        // 使用 wget 下载，--progress=bar:force 强制每行输出进度
                        // wget 输出格式: "  45000K .......... .......... .......... .......... ..........  4%  25.3M  0:00:40"
                        appendLine("if command -v wget &> /dev/null; then")
                        appendLine("    wget --progress=bar:force -O $archiveName '$downloadUrl' 2>&1 && echo 'DOWNLOAD_OK' || echo 'DOWNLOAD_FAILED'")
                        appendLine("else")
                        appendLine("    # wget 不可用，使用 curl 但尝试解析进度")
                        appendLine("    curl -L -o $archiveName '$downloadUrl' 2>&1 && echo 'DOWNLOAD_OK' || echo 'DOWNLOAD_FAILED'")
                        appendLine("fi")
                    }
                    
                    val sshCommand = mutableListOf(
                        "ssh",
                        "-p", port.toString(),
                        "-i", privateKeyPath,
                        "-o", "StrictHostKeyChecking=no",
                        "-o", "UserKnownHostsFile=/dev/null",
                        "-o", "LogLevel=ERROR",
                        "-o", "ConnectTimeout=30",
                        "$user@$host",
                        "bash -c '$commands'"
                    )
                    
                    log.info("Starting download with progress bar...")
                    
                    val process = ProcessBuilder(sshCommand)
                        .redirectErrorStream(true)
                        .start()
                    
                    val outputBuilder = StringBuilder()
                    var lastPercent = 0.0
                    
                    // 实时读取输出并解析进度
                    // wget --progress=bar:force 输出格式：
                    //   45000K .......... .......... .......... .......... ..........  4%  25.3M  0:00:40
                    // 解析格式：数字K 或 数字M 后面跟着百分比
                    process.inputStream.bufferedReader().use { reader ->
                        var line: String?
                        while (reader.readLine().also { line = it } != null) {
                            val lineContent = line ?: continue
                            outputBuilder.appendLine(lineContent)
                            
                            // 解析 wget 进度输出的百分比
                            // 格式1: "  45000K .......... ..........  4%  25.3M  0:00:40"
                            // 格式2: "100%[====================================>] 1.12G"
                            val wgetMatch = Regex("(\\d+)%.*$").find(lineContent)
                            if (wgetMatch != null) {
                                val percent = wgetMatch.groupValues[1].toDoubleOrNull() ?: 0.0
                                if (percent > lastPercent) {
                                    lastPercent = percent
                                    // 进度从 5% 到 95%
                                    indicator.fraction = 0.05 + (percent / 100.0) * 0.90
                                    indicator.text = "正在往远程服务器下载 ${ideType.displayName}... ${percent.toInt()}%"
                                    log.info("Download progress: $percent%")
                                }
                            }
                            
                            // 检查下载结果
                            if (lineContent.contains("DOWNLOAD_OK")) {
                                indicator.text = "下载完成，正在解压..."
                                indicator.fraction = 0.95
                                log.info("Download completed successfully")
                            } else if (lineContent.contains("DOWNLOAD_FAILED")) {
                                errorRef.set(Exception("下载失败，请检查网络连接"))
                                return
                            }
                        }
                    }
                    
                    // 等待进程完成
                    val finished = process.waitFor(15, TimeUnit.MINUTES)
                    if (!finished) {
                        process.destroyForcibly()
                        errorRef.set(Exception("下载超时，请重试"))
                        return
                    }
                    
                    val exitCode = process.exitValue()
                    val fullOutput = outputBuilder.toString()
                    
                    if (exitCode != 0 || fullOutput.contains("DOWNLOAD_FAILED")) {
                        log.error("Download failed with exit code $exitCode")
                        errorRef.set(Exception("下载失败，退出码: $exitCode"))
                        return
                    }
                    
                    // 解压
                    indicator.text = "正在解压 ${ideType.displayName}..."
                    indicator.fraction = 0.96
                    
                    val extractCommands = buildString {
                        appendLine("cd $installDir")
                        appendLine("tar -xzf $archiveName")
                        appendLine("rm -f $archiveName")
                        // 返回绝对路径，使用 pwd 获取当前目录的绝对路径
                        appendLine("echo \$(pwd)/\$(ls -d ${ideType.remoteDirName}* 2>/dev/null | grep -v '.tar.gz' | head -1)")
                    }
                    
                    indicator.fraction = 0.98
                    val extractResult = executeRemoteCommand(params, host, user, port, privateKeyPath, extractCommands, timeoutMinutes = 5)
                    
                    if (extractResult.isSuccess && extractResult.output.isNotEmpty()) {
                        val idePath = extractResult.output.trim()
                        if (idePath.isNotEmpty()) {
                            log.info("IDE downloaded successfully: $idePath")
                            indicator.text = "${ideType.displayName} 准备完成"
                            indicator.fraction = 1.0
                            resultRef.set(idePath)
                            return
                        }
                    }
                    
                    log.error("Failed to extract IDE")
                    errorRef.set(Exception("解压失败，请检查远程服务器磁盘空间"))
                    
                } catch (e: Exception) {
                    log.error("Download IDE error", e)
                    errorRef.set(e)
                }
            }
            
            override fun onFinished() {
                val error = errorRef.get()
                val result = resultRef.get()
                
                if (error != null) {
                    showNotification(
                        "${ideType.displayName} 下载失败",
                        error.message ?: "Unknown error",
                        NotificationType.ERROR
                    )
                } else if (result != null) {
                    showNotification(
                        "${ideType.displayName} 准备完成",
                        "已安装到: $result",
                        NotificationType.INFORMATION
                    )
                }
            }
            
            override fun onSuccess() {
                log.info("Download task completed successfully")
            }
            
            override fun onThrowable(error: Throwable) {
                log.error("Download task failed", error)
                showNotification(
                    "${ideType.displayName} 下载失败",
                    error.message ?: "Unknown error",
                    NotificationType.ERROR
                )
            }
        }
        
        // 同步运行任务并等待结果
        ProgressManager.getInstance().run(task)
        
        // 等待任务完成（最多等待 20 分钟）
        val startTime = System.currentTimeMillis()
        val timeout = 20 * 60 * 1000L  // 20 分钟
        while (resultRef.get() == null && errorRef.get() == null) {
            if (System.currentTimeMillis() - startTime > timeout) {
                logger.error("Download task timeout")
                return null
            }
            Thread.sleep(500)
        }
        
        return resultRef.get()
    }
    
    /**
     * 检测远程服务器的架构 (x86_64 或 aarch64)
     */
    private fun detectRemoteArch(
        params: ConnectionParams,
        host: String,
        user: String,
        port: Int,
        privateKeyPath: String
    ): String {
        val archCommand = "uname -m"
        val result = executeRemoteCommand(params, host, user, port, privateKeyPath, archCommand)
        
        return if (result.isSuccess) {
            val arch = result.output.trim()
            when (arch) {
                "aarch64", "arm64" -> "aarch64"
                "x86_64", "amd64" -> "x64"
                else -> {
                    logger.warn("Unknown architecture: $arch, defaulting to x64")
                    "x64"
                }
            }
        } else {
            logger.warn("Failed to detect architecture, defaulting to x64")
            "x64"
        }
    }
    
    /**
     * 执行远程命令的结果
     */
    private data class RemoteCommandResult(
        val isSuccess: Boolean,
        val output: String,
        val error: String
    )
    
    /**
     * 使用系统 SSH 命令执行远程命令
     * 使用 ProcessBuilder 执行 ssh 命令，支持 OpenSSH 新格式私钥
     */
    private fun executeRemoteCommand(
        params: ConnectionParams,
        host: String,
        user: String,
        port: Int,
        privateKeyPath: String,
        command: String,
        timeoutMinutes: Long = 5
    ): RemoteCommandResult {
        return try {
            val privateKeyFile = File(privateKeyPath)
            if (!privateKeyFile.exists()) {
                logger.error("Private key file not found: $privateKeyPath")
                return RemoteCommandResult(false, "", "Private key file not found")
            }
            
            // 构建 SSH 命令
            val sshCommand = mutableListOf(
                "ssh",
                "-p", port.toString(),
                "-i", privateKeyPath,
                "-o", "StrictHostKeyChecking=no",
                "-o", "UserKnownHostsFile=/dev/null",
                "-o", "LogLevel=ERROR",
                "-o", "ConnectTimeout=30",
                "$user@$host",
                command
            )
            
            logger.info("Executing SSH command with timeout ${timeoutMinutes}min: ${sshCommand.take(10).joinToString(" ")}...")
            
            val process = ProcessBuilder(sshCommand)
                .redirectOutput(ProcessBuilder.Redirect.PIPE)
                .redirectError(ProcessBuilder.Redirect.PIPE)
                .start()
            
            // 设置超时
            val finished = process.waitFor(timeoutMinutes, TimeUnit.MINUTES)
            
            if (!finished) {
                process.destroyForcibly()
                logger.error("SSH command timed out after ${timeoutMinutes} minutes")
                return RemoteCommandResult(false, "", "Command timed out after ${timeoutMinutes} minutes")
            }
            
            val output = process.inputStream.bufferedReader().readText()
            val error = process.errorStream.bufferedReader().readText()
            val exitCode = process.exitValue()
            
            logger.info("SSH command exit code: $exitCode")
            logger.info("SSH command output length: ${output.length}")
            if (output.isNotEmpty()) {
                logger.info("SSH command output: ${output.take(500)}")
            }
            if (error.isNotEmpty()) {
                logger.warn("SSH command error: $error")
            }
            
            RemoteCommandResult(
                isSuccess = exitCode == 0,
                output = output,
                error = error
            )
        } catch (e: Exception) {
            logger.error("Failed to execute remote command", e)
            RemoteCommandResult(false, "", e.message ?: "Unknown error")
        }
    }

    /**
     * 显示通知
     */
    private fun showNotification(title: String, content: String, type: NotificationType) {
        ApplicationManager.getApplication().invokeLater {
            NotificationGroupManager.getInstance()
                .getNotificationGroup("Devbox Gateway Notifications")
                ?.createNotification(title, content, type)
                ?.notify(null)
        }
    }

    /**
     * 清理 Gateway 缓存
     * 避免 FileAlreadyExistsException: pycharm.key 错误
     * 支持所有 IDE 类型
     */
    private fun cleanupGatewayCache(ideType: IdeType) {
        try {
            val homeDir = System.getProperty("user.home")
            val cachesDir = File("$homeDir/Library/Caches/JetBrains")
            val appSupportDir = File("$homeDir/Library/Application Support/JetBrains")
            
            // 获取当前 IDE 的配置目录前缀
            val configPrefix = ideType.configDirPrefix
            
            // 清理各版本 IDE 的 Gateway 缓存
            cachesDir.listFiles()?.filter { 
                it.name.startsWith(configPrefix, ignoreCase = true) 
            }?.forEach { ideCache ->
                val gatewayTmpDir = File(ideCache, "tmp/JetBrainsGateway")
                if (gatewayTmpDir.exists()) {
                    logger.info("Cleaning Gateway cache: ${gatewayTmpDir.absolutePath}")
                    gatewayTmpDir.deleteRecursively()
                }
            }
            
            // 清理 IDE 的 key 文件（如 pycharm.key, idea.key 等）
            appSupportDir.listFiles()?.filter { 
                it.name.startsWith(configPrefix, ignoreCase = true) 
            }?.forEach { ideConfig ->
                // 清理 .key 文件
                ideConfig.listFiles()?.filter { it.extension == "key" }?.forEach { keyFile ->
                    logger.info("Removing key file: ${keyFile.absolutePath}")
                    keyFile.delete()
                }
            }
            
            logger.info("Gateway cache cleanup completed for ${ideType.displayName}")
        } catch (e: Exception) {
            logger.warn("Failed to cleanup Gateway cache: ${e.message}")
        }
    }

    fun dispose() {
        scope.cancel()
    }
}
