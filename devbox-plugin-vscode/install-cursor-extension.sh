#!/bin/bash

# Cursor 插件自动安装脚本

EXTENSION_NAME="aliyun-oos.aliyun-devbox"
EXTENSION_VERSION="1.0.0"
EXTENSION_DIR="$HOME/.cursor/extensions/${EXTENSION_NAME}-${EXTENSION_VERSION}"
VSIX_URL="https://your-server.com/aliyun-devbox-1.0.0.vsix"  # 需要替换为实际下载地址

echo "Installing Aliyun Devbox extension for Cursor..."

# 创建扩展目录
mkdir -p "$EXTENSION_DIR"

# 下载并解压 VSIX
curl -L "$VSIX_URL" -o /tmp/aliyun-devbox.vsix
unzip -o /tmp/aliyun-devbox.vsix -d "$EXTENSION_DIR"

# 移动文件到正确位置
if [ -d "$EXTENSION_DIR/extension" ]; then
    mv "$EXTENSION_DIR/extension/"* "$EXTENSION_DIR/"
    rm -rf "$EXTENSION_DIR/extension"
fi

echo "Extension installed to: $EXTENSION_DIR"
echo "Please restart Cursor to activate the extension."
