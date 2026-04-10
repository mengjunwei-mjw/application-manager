import * as vscode from 'vscode';
import { Logger } from '../common/logger';

/**
 * 国际化消息对象，定义用户界面显示的各种提示信息
 */
const message = {
  sshPortNotCorrect: vscode.l10n.t(
    `SSH Port is not correct,maybe your devbox's nodeport is over the limit`
  ),
};

/**
 * URI处理器类
 * 用于处理传入的URI请求
 */
export class UriHandler {
  constructor() { }

  /**
   * 处理URI请求
   * @param uri URI对象
   */
  public handle(uri: vscode.Uri): void {
    Logger.info(`Handling URI: ${uri.toString()}`)

    const queryParams = new URLSearchParams(uri.query)
    const params = this.extractParams(queryParams)

    if (params.sshPort === '0') {
      vscode.window.showInformationMessage(message.sshPortNotCorrect)
      return
    }

    if (this.validateParams(params)) {
      vscode.commands.executeCommand('applicationmanager.connectRemoteSSH', params)
    }
  }

  /**
   * 提取查询参数
   * @param queryParams 查询参数对象
   * @returns 参数对象
   */
  private extractParams(queryParams: URLSearchParams) {
    return {
      sshDomain: queryParams.get('sshDomain'),
      sshPort: queryParams.get('sshPort'),
      base64PrivateKey: queryParams.get('base64PrivateKey'),
      workingDir: queryParams.get('workingDir'),
      sshHostLabel: queryParams.get('sshHostLabel'),
    }
  }

  /**
   * 验证参数是否完整
   * @param params 参数对象
   * @returns 是否验证通过
   */
  private validateParams(params: any): boolean {
    return !!(
      params.sshDomain &&
      params.sshPort &&
      params.base64PrivateKey &&
      params.sshHostLabel &&
      params.workingDir
    )
  }
}
