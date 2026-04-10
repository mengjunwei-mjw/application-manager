import * as vscode from 'vscode';

import { Disposable } from '../common/dispose';

/**
 * 工具命令类
 * 管理扩展中的各种工具命令
 */
export class ToolCommands extends Disposable {
  constructor(context: vscode.ExtensionContext) {
    super()
    if (context.extension.extensionKind === vscode.ExtensionKind.UI) {
            // 打开外部链接
      this._register(
        vscode.commands.registerCommand('applicationmanager.openExternalLink', (args) => {
          vscode.env.openExternal(vscode.Uri.parse(args))
        })
      )
    }
  }
}
