#!/bin/bash

# 安装 VSCode 扩展插件脚本 (macOS)
# 用法: ./install.sh

set -e

SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"

# 查找根目录下的 vsix 文件
VSIX_FILE=$(find "$SCRIPT_DIR" -maxdepth 1 -name "*.vsix" -type f | head -n 1)

if [ -z "$VSIX_FILE" ]; then
    echo "错误: 在 $SCRIPT_DIR 目录下未找到 .vsix 文件"
    echo "请先运行 'vsce package' 生成 vsix 文件"
    exit 1
fi

echo "找到插件文件: $VSIX_FILE"

# 检查 code 命令是否可用
CODE_CMD=""
VSCODE_MAC_PATH="/Applications/Visual Studio Code.app/Contents/Resources/app/bin/code"

if command -v code &> /dev/null; then
    CODE_CMD="code"
    echo "使用 PATH 中的 code 命令"
elif [ -x "$VSCODE_MAC_PATH" ]; then
    CODE_CMD="$VSCODE_MAC_PATH"
    echo "使用 macOS 完整路径: $VSCODE_MAC_PATH"
else
    echo "错误: 未找到 'code' 命令"
    echo ""
    echo "尝试了以下路径:"
    echo "  - PATH 中的 code 命令"
    echo "  - $VSCODE_MAC_PATH"
    echo ""
    echo "请确保已安装 VSCode，或手动将 'code' 命令添加到 PATH:"
    echo "在 VSCode 中按 Cmd+Shift+P，输入 'Shell Command: Install code command in PATH'"
    exit 1
fi

# 安装插件
echo "正在安装插件..."
"$CODE_CMD" --install-extension "$VSIX_FILE"

echo "安装完成！请重启 VSCode 以使插件生效。"
