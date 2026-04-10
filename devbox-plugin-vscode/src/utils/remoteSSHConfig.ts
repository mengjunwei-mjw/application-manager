import * as vscode from 'vscode';
import { Logger } from '../common/logger';

/**
 * 更新 Remote-SSH 配置
 * 此函数用于修改 VSCode 的 Remote-SSH 配置，添加或更新指定主机的平台配置
 * @param sshHostLabel SSH 主机标签
 */
export const modifiedRemoteSSHConfig = async (sshHostLabel: string) => {
  Logger.info(`Modifying Remote-SSH config for ${sshHostLabel}`)

  const existingSSHHostPlatforms = vscode.workspace
    .getConfiguration('remote.SSH')
    .get<{ [host: string]: string }>('remotePlatform', {})

    // 删除重复的 remotePlatform 配置项，通过 sshDomain_namespace_devboxName 识别
  const newSSHHostPlatforms = Object.keys(existingSSHHostPlatforms).reduce(
    (acc: { [host: string]: string }, host: string) => {
      if (host.startsWith(sshHostLabel)) {
        return acc
      }
      acc[host] = existingSSHHostPlatforms[host]
      return acc
    },
    {}
  );
  // 添加新的 SSH 主机标签
  newSSHHostPlatforms[sshHostLabel] = 'linux'

  const appName = vscode.env.appName
    // 注意：这些 IDE 使用自己的 remote-ssh 扩展，不需要此配置
  if (
    appName !== 'Windsurf' &&
    appName !== 'Trae' &&
    appName !== 'Trae-CN' &&
    appName !== 'CodeBuddy' &&
    appName !== 'CodeBuddy CN' &&
    appName !== 'Antigravity'
  ) {
    await vscode.workspace
      .getConfiguration('remote.SSH')
      .update(
        'remotePlatform',
        newSSHHostPlatforms,
        vscode.ConfigurationTarget.Global
      )
  }

  Logger.info(`Modified Remote-SSH config for ${sshHostLabel}`)
}
