package com.aliyun.devbox.gateway.model

/**
 * SSH 连接参数数据类
 * 对应 VSCode 插件中的 SSHConnectionArgs
 */
data class ConnectionParams(
    val sshDomain: String,
    val sshPort: String,
    val base64PrivateKey: String,
    val sshHostLabel: String,
    val workingDir: String
) {
    companion object {
        /**
         * 从 URI 查询参数解析连接参数
         */
        fun fromQueryParams(params: Map<String, String>): ConnectionParams? {
            val sshDomain = params["sshDomain"] ?: return null
            val sshPort = params["sshPort"] ?: return null
            val base64PrivateKey = params["base64PrivateKey"] ?: return null
            val sshHostLabel = params["sshHostLabel"] ?: return null
            val workingDir = params["workingDir"] ?: return null

            return ConnectionParams(
                sshDomain = sshDomain,
                sshPort = sshPort,
                base64PrivateKey = base64PrivateKey,
                sshHostLabel = sshHostLabel,
                workingDir = workingDir
            )
        }
    }

    /**
     * 解析 SSH 域名为用户名和主机
     */
    fun parseSSHDomain(): Pair<String, String> {
        val parts = sshDomain.split("@")
        val sshUser = parts[0]
        val sshHost = parts.getOrElse(1) { "" }
        return Pair(sshUser, sshHost)
    }

    /**
     * 验证参数是否有效
     */
    fun isValid(): Boolean {
        if (sshPort == "0") return false
        return sshDomain.isNotBlank() &&
               sshDomain.contains("@") &&
               sshPort.isNotBlank() &&
               base64PrivateKey.isNotBlank() &&
               sshHostLabel.isNotBlank() &&
               workingDir.isNotBlank()
    }
}
