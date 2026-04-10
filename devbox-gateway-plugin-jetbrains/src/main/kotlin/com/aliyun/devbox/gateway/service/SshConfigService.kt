package com.aliyun.devbox.gateway.service

import com.intellij.openapi.diagnostic.Logger
import java.io.File
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import java.nio.file.attribute.PosixFilePermission
import java.nio.file.attribute.PosixFilePermissions
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Base64
import java.util.UUID

/**
 * SSH 配置管理服务
 * 负责 SSH 配置文件的读写、私钥管理和备份
 */
class SshConfigService {
    private val logger = Logger.getInstance(SshConfigService::class.java)

    companion object {
        private const val SSH_CONFIG_DIR = ".ssh"
        private const val DEVBOX_CONFIG_DIR = ".ssh/aliyun/applicationmanager"
        private const val DEVBOX_CONFIG_FILE = "devbox_config"
        private const val BACKUP_DIR = ".ssh/aliyun/applicationmanager/backup/devbox_config"
        
        // JetBrains 配置目录
        private const val JETBRAINS_CONFIG_BASE = "Library/Application Support/JetBrains"
    }

    private val homeDir: String = System.getProperty("user.home")
    private val sshConfigPath: Path = Paths.get(homeDir, SSH_CONFIG_DIR, "config")
    private val devboxConfigDir: Path = Paths.get(homeDir, DEVBOX_CONFIG_DIR)
    private val devboxConfigPath: Path = Paths.get(homeDir, DEVBOX_CONFIG_DIR, DEVBOX_CONFIG_FILE)
    private val sshKeyPath: Path = Paths.get(homeDir, DEVBOX_CONFIG_DIR)
    private val backupPath: Path = Paths.get(homeDir, BACKUP_DIR)

    /**
     * 预处理 SSH 配置
     * 确保必要的目录和文件存在，并更新主 SSH 配置文件
     */
    fun preProcessSshConfig() {
        logger.info("SSH config pre-processing")

        // 1. 确保 .ssh 目录存在
        ensureDirectoryExists(Paths.get(homeDir, SSH_CONFIG_DIR))

        // 2. 确保 devbox 配置目录存在
        ensureDirectoryExists(devboxConfigDir)

        // 3. 确保 devbox_config 文件存在
        ensureFileExists(devboxConfigPath)

        // 4. 更新主 SSH 配置文件，添加 Include 指令
        updateMainSshConfig()

        logger.info("SSH config pre-processing completed")
    }

    /**
     * 写入 SSH 配置
     * @param sshHostLabel 主机标签
     * @param sshConfigString SSH 配置字符串
     */
    fun writeSshConfig(sshHostLabel: String, sshConfigString: String) {
        try {
            logger.info("Writing SSH config to $devboxConfigPath")

            // 读取现有配置
            val existingLines = if (Files.exists(devboxConfigPath)) {
                Files.readAllLines(devboxConfigPath)
            } else {
                mutableListOf()
            }

            // 移除现有配置项
            val newLines = removeExistingSshConfig(existingLines, sshHostLabel)

            // 写入新配置
            Files.write(devboxConfigPath, newLines)
            Files.write(devboxConfigPath, "\n$sshConfigString\n".toByteArray(), java.nio.file.StandardOpenOption.APPEND)

            logger.info("SSH config written successfully")
        } catch (e: Exception) {
            logger.error("Failed to write SSH configuration", e)
            throw RuntimeException("Failed to write SSH configuration: ${e.message}", e)
        }
    }

    /**
     * 创建私钥文件
     * @param sshHostLabel 主机标签
     * @param base64PrivateKey Base64 编码的私钥
     */
    fun createPrivateKeyFile(sshHostLabel: String, base64PrivateKey: String) {
        try {
            logger.info("Creating private key file for $sshHostLabel")

            val keyFilePath = sshKeyPath.resolve(sshHostLabel)

            // Base64 解码
            val privateKeyBytes = Base64.getDecoder().decode(base64PrivateKey)
            var privateKeyContent = String(privateKeyBytes, Charsets.UTF_8)

            // 确保私钥末尾有换行符
            if (!privateKeyContent.endsWith("\n")) {
                privateKeyContent += "\n"
            }

            // 写入私钥文件
            Files.write(keyFilePath, privateKeyContent.toByteArray())

            // 设置文件权限（仅限 Unix 系统）
            setPrivateKeyPermissions(keyFilePath)

            logger.info("Private key file created: $keyFilePath")
        } catch (e: Exception) {
            logger.error("Failed to create private key file", e)
            throw RuntimeException("Failed to create private key file: ${e.message}", e)
        }
    }

    /**
     * 写入 SSH 配置到 JetBrains IDE
     * 直接修改 JetBrains 的 sshConfigs.xml 文件
     */
    fun writeJetBrainsSshConfig(sshHostLabel: String, sshHost: String, sshUser: String, sshPort: String, identityFilePath: String) {
        try {
            logger.info("Writing JetBrains SSH config for $sshHostLabel")
            
            // 1. 找到 JetBrains 配置目录
            val jetbrainsConfigDir = findJetBrainsConfigDir()
            if (jetbrainsConfigDir == null) {
                logger.warn("Could not find JetBrains config directory")
                return
            }
            
            val sshConfigsFile = jetbrainsConfigDir.resolve("options/sshConfigs.xml")
            if (!Files.exists(sshConfigsFile)) {
                // 创建默认配置文件
                createDefaultSshConfigsFile(sshConfigsFile)
            }
            
            // 2. 读取现有配置
            var content = Files.readString(sshConfigsFile)
                        
            // 3. 生成新的 SSH 配置条目
            val configId = UUID.randomUUID().toString()
            // 将 ~/.ssh/... 转换为 $USER_HOME$/.ssh/...
            // JetBrains 使用 $USER_HOME$ 作为用户目录变量
            val dollar = '$'
            val keyPath = "${dollar}USER_HOME${dollar}" + identityFilePath.removePrefix("~")
            val newConfigEntry = """<sshConfig host="$sshHost" id="$configId" keyPath="$keyPath" port="$sshPort" nameFormat="DESCRIPTIVE" username="$sshUser" useOpenSSHConfig="true" />"""
            // 转义替换字符串中的特殊字符（如 $ 符号）
            val escapedNewConfigEntry = Regex.escapeReplacement(newConfigEntry)
                        
            // 4. 检查是否已存在相同 host 的配置，如果存在则更新
            val hostPattern = Regex("""<sshConfig\s+host="${Regex.escape(sshHost)}"[^/]*/>""")
            if (hostPattern.containsMatchIn(content)) {
                // 替换现有配置
                content = hostPattern.replace(content, escapedNewConfigEntry)
                logger.info("Updated existing JetBrains SSH config for $sshHost")
            } else {
                // 在 <configs> 标签后添加新配置
                val configsPattern = Regex("(<configs>)")
                if (configsPattern.containsMatchIn(content)) {
                    // $1 是正则捕获组引用，需要用变量方式构建
                    val replacement = "${dollar}1\n      " + escapedNewConfigEntry
                    content = configsPattern.replace(content, replacement)
                    logger.info("Added new JetBrains SSH config for $sshHost")
                }
            }
            
            // 5. 写回文件
            Files.writeString(sshConfigsFile, content)
            logger.info("JetBrains SSH config written to $sshConfigsFile")
            
            // 6. 同时写入最近连接记录
            writeRecentConnection(jetbrainsConfigDir, sshHost, sshUser, sshPort, configId)
            
        } catch (e: Exception) {
            logger.error("Failed to write JetBrains SSH config", e)
            // 不抛出异常，继续执行其他操作
        }
    }
    
    /**
     * 写入最近连接记录
     */
    private fun writeRecentConnection(jetbrainsConfigDir: Path, sshHost: String, sshUser: String, sshPort: String, configId: String) {
        try {
            val recentConnectionsFile = jetbrainsConfigDir.resolve("options/sshRecentConnections.v2.xml")
            if (!Files.exists(recentConnectionsFile)) {
                createDefaultRecentConnectionsFile(recentConnectionsFile)
            }
            
            var content = Files.readString(recentConnectionsFile)
            
            // 生成最近连接条目
            val timestamp = System.currentTimeMillis()
            val recentEntry = """<connection host="$sshHost" port="$sshPort" username="$sshUser" configId="$configId" lastUsed="$timestamp" />"""
            
            // 检查是否已存在相同 host 的连接
            val hostPattern = Regex("""<connection\s+host="${Regex.escape(sshHost)}"[^/]*/>""")
            if (hostPattern.containsMatchIn(content)) {
                content = hostPattern.replace(content, recentEntry)
            } else {
                // 在 <list> 标签后添加
                val listPattern = Regex("(<list>)")
                if (listPattern.containsMatchIn(content)) {
                    val dollar = '$'
                    val replacement = "${dollar}1\n        " + recentEntry
                    content = listPattern.replace(content, replacement)
                }
            }
            
            Files.writeString(recentConnectionsFile, content)
            logger.info("Recent connection written to $recentConnectionsFile")
            
        } catch (e: Exception) {
            logger.error("Failed to write recent connection", e)
        }
    }
    
    /**
     * 创建默认的 sshRecentConnections.v2.xml 文件
     */
    private fun createDefaultRecentConnectionsFile(path: Path) {
        val parent = path.parent
        if (!Files.exists(parent)) {
            Files.createDirectories(parent)
        }
        
        val defaultContent = """<application>
  <component name="SshLocalRecentConnectionsManager">
    <option name="connections">
      <list>
      </list>
    </option>
  </component>
</application>
"""
        Files.writeString(path, defaultContent)
        logger.info("Created default sshRecentConnections.v2.xml at $path")
    }
    
    /**
     * 找到 JetBrains 配置目录
     * 使用当前运行 IDE 的配置目录，而不是搜索
     */
    private fun findJetBrainsConfigDir(): Path? {
        return try {
            // 使用 PathManager 获取当前 IDE 的配置路径
            val configPath = com.intellij.openapi.application.PathManager.getConfigDir()
            logger.info("Found current IDE config dir: $configPath")
            configPath
        } catch (e: Exception) {
            logger.error("Failed to get current IDE config dir, falling back to search", e)
            // 回退到搜索方式
            findJetBrainsConfigDirBySearch()
        }
    }
    
    /**
     * 回退方法：通过搜索找到 JetBrains 配置目录
     * 按版本号排序选择最新版本
     */
    private fun findJetBrainsConfigDirBySearch(): Path? {
        val userHome = System.getProperty("user.home")
        val jetbrainsBase = Paths.get(userHome, JETBRAINS_CONFIG_BASE)
        
        if (!Files.exists(jetbrainsBase)) {
            return null
        }
        
        // 提取版本号的正则表达式
        val versionPattern = Regex("(\\d+)\\.(\\d+)")
        
        // 查找最新版本的 IDE 配置目录
        val configDirs = Files.list(jetbrainsBase)
            .filter { Files.isDirectory(it) }
            .filter { 
                val name = it.fileName.toString()
                name.startsWith("PyCharm") || name.startsWith("IntelliJIdea") || 
                name.startsWith("IdeaIC") || name.startsWith("WebStorm") ||
                name.startsWith("GoLand") || name.startsWith("CLion") ||
                name.startsWith("Rider") || name.startsWith("RubyMine") ||
                name.startsWith("PhpStorm")
            }
            .toList()
            
        // 按版本号排序（提取年份.版本号格式，如 2025.1）
        val sortedDirs = configDirs.sortedByDescending { dir ->
            val name = dir.fileName.toString()
            val match = versionPattern.find(name)
            if (match != null) {
                val major = match.groupValues[1].toIntOrNull() ?: 0
                val minor = match.groupValues[2].toIntOrNull() ?: 0
                major * 100 + minor
            } else {
                0
            }
        }
        
        return sortedDirs.firstOrNull()
    }
    
    /**
     * 创建默认的 sshConfigs.xml 文件
     */
    private fun createDefaultSshConfigsFile(path: Path) {
        val parent = path.parent
        if (!Files.exists(parent)) {
            Files.createDirectories(parent)
        }
        
        val defaultContent = """<application>
  <component name="SshConfigs">
    <configs>
    </configs>
  </component>
</application>
"""
        Files.writeString(path, defaultContent)
        logger.info("Created default sshConfigs.xml at $path")
    }

    /**
     * 备份 SSH 配置
     */
    fun backupSshConfig() {
        try {
            logger.info("Backing up SSH config")

            if (!Files.exists(devboxConfigPath)) {
                logger.warn("No SSH config to backup")
                return
            }

            // 确保备份目录存在
            ensureDirectoryExists(backupPath)

            // 生成备份文件名
            val timestamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss"))
            val backupFilePath = backupPath.resolve(timestamp)

            // 复制配置文件到备份目录
            Files.copy(devboxConfigPath, backupFilePath)

            logger.info("SSH config backed up to $backupFilePath")
        } catch (e: Exception) {
            logger.error("Failed to backup SSH config", e)
            // 备份失败不应阻止主流程
        }
    }

    /**
     * 确保目录存在
     */
    private fun ensureDirectoryExists(path: Path) {
        if (!Files.exists(path)) {
            Files.createDirectories(path)
            logger.info("Created directory: $path")
        }
    }

    /**
     * 确保文件存在
     */
    private fun ensureFileExists(path: Path) {
        if (!Files.exists(path)) {
            Files.createFile(path)
            logger.info("Created file: $path")
        }
    }

    /**
     * 更新主 SSH 配置文件，添加 Include 指令
     */
    private fun updateMainSshConfig() {
        try {
            if (!Files.exists(sshConfigPath)) {
                Files.createFile(sshConfigPath)
            }

            val content = Files.readString(sshConfigPath)
            val includeLine = "Include $DEVBOX_CONFIG_DIR/$DEVBOX_CONFIG_FILE"

            // 检查是否已包含 Include 指令
            val includePattern = Regex("Include\\s+.*$DEVBOX_CONFIG_FILE")
            if (includePattern.containsMatchIn(content)) {
                logger.info("SSH config already includes devbox_config")
                return
            }

            // 添加 Include 指令到文件开头
            val updatedContent = "$includeLine\n$content"
            Files.writeString(sshConfigPath, updatedContent)

            logger.info("Updated main SSH config with Include directive")
        } catch (e: Exception) {
            logger.error("Failed to update main SSH config", e)
            throw RuntimeException("Failed to update main SSH config: ${e.message}", e)
        }
    }

    /**
     * 移除现有 SSH 配置项
     */
    private fun removeExistingSshConfig(lines: List<String>, sshHostLabel: String): List<String> {
        val newLines = mutableListOf<String>()
        var skipLines = false

        for (line in lines) {
            val trimmedLine = line.trim()

            // 检测到目标 Host 配置开始
            if (trimmedLine.startsWith("Host ") &&
                trimmedLine.substring(5).trim().startsWith(sshHostLabel)) {
                skipLines = true
                continue
            }

            // 跳过目标配置的所有行，直到下一个 Host 或文件结束
            if (skipLines) {
                if (trimmedLine.startsWith("Host ")) {
                    skipLines = false
                } else {
                    continue
                }
            }

            newLines.add(line)
        }

        return newLines
    }

    /**
     * 设置私钥文件权限（仅限 Unix 系统）
     */
    private fun setPrivateKeyPermissions(path: Path) {
        try {
            val osName = System.getProperty("os.name").lowercase()
            if (osName.contains("win")) {
                // Windows 系统使用 ACL
                val file = path.toFile()
                file.setReadable(true, true)
                file.setWritable(true, true)
                file.setExecutable(false, false)
            } else {
                // Unix 系统使用 Posix 权限
                val permissions = PosixFilePermissions.fromString("rw-------")
                Files.setPosixFilePermissions(path, permissions)
            }
        } catch (e: Exception) {
            logger.warn("Failed to set private key permissions: ${e.message}")
            // 权限设置失败不应阻止主流程
        }
    }
}
