package com.aliyun.devbox.gateway.model

/**
 * 支持的 IDE 类型枚举
 */
enum class IdeType(
    val displayName: String,
    val scheme: String,
    val downloadUrl: String,
    val remoteDirName: String,
    val configDirPrefix: String
) {
    PYCHARM(
        displayName = "PyCharm",
        scheme = "pycharm",
        downloadUrl = "https://download.jetbrains.com/python/pycharm-professional-2025.1.tar.gz",
        remoteDirName = "pycharm",
        configDirPrefix = "PyCharm"
    ),
    
    INTELLIJ_IDEA(
        displayName = "IntelliJ IDEA",
        scheme = "idea",
        downloadUrl = "https://download.jetbrains.com/idea/ideaIU-2025.1.tar.gz",
        remoteDirName = "idea",
        configDirPrefix = "IntelliJIdea"
    ),
    
    WEBSTORM(
        displayName = "WebStorm",
        scheme = "webstorm",
        downloadUrl = "https://download.jetbrains.com/webstorm/WebStorm-2025.1.tar.gz",
        remoteDirName = "webstorm",
        configDirPrefix = "WebStorm"
    ),
    
    GOLAND(
        displayName = "GoLand",
        scheme = "goland",
        downloadUrl = "https://download.jetbrains.com/go/goland-2025.1.tar.gz",
        remoteDirName = "goland",
        configDirPrefix = "GoLand"
    ),
    
    CLION(
        displayName = "CLion",
        scheme = "clion",
        downloadUrl = "https://download.jetbrains.com/cpp/CLion-2025.1.tar.gz",
        remoteDirName = "clion",
        configDirPrefix = "CLion"
    ),
    
    RIDER(
        displayName = "Rider",
        scheme = "rider",
        downloadUrl = "https://download.jetbrains.com/rider/JetBrains.Rider-2025.1.tar.gz",
        remoteDirName = "rider",
        configDirPrefix = "Rider"
    ),
    
    RUBYMINE(
        displayName = "RubyMine",
        scheme = "rubymine",
        downloadUrl = "https://download.jetbrains.com/ruby/RubyMine-2025.1.tar.gz",
        remoteDirName = "rubymine",
        configDirPrefix = "RubyMine"
    ),
    
    PHPSTORM(
        displayName = "PhpStorm",
        scheme = "phpstorm",
        downloadUrl = "https://download.jetbrains.com/webide/PhpStorm-2025.1.tar.gz",
        remoteDirName = "phpstorm",
        configDirPrefix = "PhpStorm"
    );
    
    companion object {
        /**
         * 根据 scheme 获取 IDE 类型
         */
        fun fromScheme(scheme: String): IdeType? {
            return values().find { it.scheme.equals(scheme, ignoreCase = true) }
        }
        
        /**
         * 根据配置目录前缀获取 IDE 类型
         */
        fun fromConfigDirPrefix(prefix: String): IdeType? {
            return values().find { 
                prefix.startsWith(it.configDirPrefix, ignoreCase = true) 
            }
        }
    }
}
