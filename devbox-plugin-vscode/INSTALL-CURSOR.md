# Install Aliyun Devbox Extension to Cursor

This guide explains how to install the Aliyun Devbox extension to Cursor IDE.

## Prerequisites

- Cursor IDE installed on your machine
- `aliyun-devbox-1.0.0.vsix` file downloaded

## Installation Methods

### Method 1: Install via Cursor UI (Recommended)

1. Open Cursor IDE
2. Press `Cmd+Shift+P` (macOS) or `Ctrl+Shift+P` (Windows/Linux) to open Command Palette
3. Type and select: `Extensions: Install from VSIX`
4. Navigate to and select the `aliyun-devbox-1.0.0.vsix` file
5. Wait for installation to complete
6. Restart Cursor if prompted

### Method 2: Command Line Installation

```bash
# Install using Cursor CLI
cursor --install-extension /path/to/aliyun-devbox-1.0.0.vsix

# Or if cursor command is not available, use the full path
/Applications/Cursor.app/Contents/MacOS/Cursor --install-extension /path/to/aliyun-devbox-1.0.0.vsix
```

### Method 3: Manual Installation

1. Locate Cursor extensions directory:
   - **macOS**: `~/.cursor/extensions/`
   - **Windows**: `%USERPROFILE%\.cursor\extensions\`
   - **Linux**: `~/.cursor/extensions/`

2. Create extension directory:
   ```bash
   mkdir -p ~/.cursor/extensions/aliyun-oos.aliyun-devbox-1.0.0
   ```

3. Extract VSIX contents:
   ```bash
   unzip aliyun-devbox-1.0.0.vsix -d ~/.cursor/extensions/aliyun-oos.aliyun-devbox-1.0.0/
   mv ~/.cursor/extensions/aliyun-oos.aliyun-devbox-1.0.0/extension/* ~/.cursor/extensions/aliyun-oos.aliyun-devbox-1.0.0/
   rm -rf ~/.cursor/extensions/aliyun-oos.aliyun-devbox-1.0.0/extension
   ```

4. Restart Cursor

## Verify Installation

1. Open Cursor
2. Go to Extensions view (`Cmd+Shift+X` or `Ctrl+Shift+X`)
3. Search for "Aliyun Application Manager"
4. The extension should appear in the INSTALLED section

## Usage

Once installed, you can connect to your devbox by:

1. Clicking a `cursor://aliyun-oos.aliyun-devbox?...` link from Aliyun console
2. Or using the Command Palette (`Cmd+Shift+P`) and typing:
   - `Application Manager: Connect to Remote SSH`

## Troubleshooting

### Extension not showing in search
- Ensure Cursor is using VS Code Marketplace or restart Cursor
- Check if extension appears in INSTALLED section instead

### URI handler not working
- Verify extension is activated (check Extensions panel)
- Try restarting Cursor
- Check Developer Tools console for errors (`Help > Toggle Developer Tools`)

### Installation fails
- Ensure you have write permissions to Cursor extensions directory
- Try running Cursor with administrator privileges during installation

## Uninstall

To remove the extension:

```bash
# Via CLI
cursor --uninstall-extension aliyun-oos.aliyun-devbox

# Or manually delete the extension directory
rm -rf ~/.cursor/extensions/aliyun-oos.aliyun-devbox-1.0.0
```

## Support

- Issues: https://github.com/aliyun/applicationmanager/issues
- Documentation: https://github.com/aliyun/applicationmanager/blob/main/README.md
