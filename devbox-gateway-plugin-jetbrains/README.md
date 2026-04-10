# Devbox Gateway Plugin

阿里云 Devbox Gateway 插件，用于通过 JetBrains Gateway 连接到阿里云 Devbox 远程开发环境。

## 功能特性

- **URI 协议支持**: 支持通过 `devbox://` URI 协议触发远程连接
- **自动 SSH 配置**: 自动管理 SSH 配置文件和私钥
- **Gateway 集成**: 与 JetBrains Gateway 深度集成，提供原生远程开发体验
- **多平台支持**: 支持 macOS、Linux 和 Windows 平台

## 构建

### 前置要求

- JDK 17 或更高版本
- Gradle 8.5 或更高版本

### 构建插件

```bash
./gradlew buildPlugin
```

构建完成后，插件包位于 `build/distributions/` 目录下。

### 运行开发环境

```bash
./gradlew runIde
```

这将启动一个带有插件的 Gateway 实例用于开发测试。

## 安装

### 从磁盘安装

1. 打开 JetBrains Gateway
2. 进入 Settings → Plugins
3. 点击齿轮图标，选择 "Install from Disk..."
4. 选择构建好的 `.zip` 插件包

### 通过 JetBrains Marketplace（发布后）

1. 打开 JetBrains Gateway
2. 进入 Settings → Plugins → Marketplace
3. 搜索 "Devbox Gateway"
4. 点击 Install

## 使用

### 通过 URI 连接

插件支持通过以下格式的 URI 触发连接：

```
jetbrain://aliyun-oos.aliyun-devbox?sshDomain=devbox@101.133.239.90&sshPort=22&base64PrivateKey=<base64_encoded_key>&sshHostLabel=launch-advisor-20260331&workingDir=/home/devbox
```

参数说明：
- `sshDomain`: SSH 连接地址，格式为 `user@host`
- `sshPort`: SSH 端口
- `base64PrivateKey`: Base64 编码的 SSH 私钥
- `workingDir`: 远程工作目录
- `sshHostLabel`: SSH 主机标签（用于配置文件标识）

### 手动连接

1. 打开 Gateway 欢迎界面
2. 点击 "Connect to Devbox"
3. 输入连接 URI
4. 点击确认开始连接

## 配置文件

插件会自动管理以下 SSH 配置文件：

- `~/.ssh/config` - 主 SSH 配置文件（添加 Include 指令）
- `~/.ssh/aliyun/applicationmanager/devbox_config` - Devbox 专用配置
- `~/.ssh/aliyun/applicationmanager/<host_label>` - SSH 私钥文件
- `~/.ssh/aliyun/applicationmanager/backup/devbox_config/` - 配置备份

## 开发

### 项目结构

```
devbox-gateway-plugin/
├── src/main/kotlin/com/aliyun/devbox/gateway/
│   ├── model/           # 数据模型
│   ├── service/         # 核心服务
│   ├── activity/        # 启动活动
│   ├── listener/        # 事件监听器
│   └── action/          # UI 动作
├── src/main/resources/
│   └── META-INF/
│       └── plugin.xml   # 插件配置
└── build.gradle.kts     # 构建配置
```

### 调试

使用 Gradle 任务进行调试：

```bash
./gradlew runIde --debug-jvm
```

然后在 IntelliJ IDEA 中配置远程调试，端口为 5005。

## 许可证

Apache License 2.0
