import * as os from 'os';
import * as fs from 'fs';
import dayjs from 'dayjs';
import * as vscode from 'vscode';
import SSHConfig from 'ssh-config';

import {
  defaultSSHConfigPath,
  defaultDevboxSSHConfigPath,
  defaultSSHKeyPath,
} from '../constant/file';
import { Logger } from '../common/logger';
import { Disposable } from '../common/dispose';
import { convertSSHConfigToVersion2 } from '../utils/sshConfig';
import { ensureFileAccessPermission, ensureFileExists } from '../utils/file';
import { modifiedRemoteSSHConfig } from '../utils/remoteSSHConfig';

/**
 * 国际化消息对象，定义用户界面显示的各种提示信息
 */
const message = {
  FailedToWriteSSHConfig: vscode.l10n.t('Failed to write SSH configuration'),
  FailedToWriteSSHPrivateKey: vscode.l10n.t('Failed to write SSH private key'),
  PleaseInstallRemoteSSH: vscode.l10n.t(
    'Please install "Remote - SSH" extension to connect to a devbox workspace.'
  ),
  Install: vscode.l10n.t('Install'),
  Cancel: vscode.l10n.t('Cancel'),
};

/**
 * SSH连接参数接口
 */
interface SSHConnectionArgs {
  sshDomain: string;
  sshPort: string;
  base64PrivateKey: string;
  sshHostLabel: string;
  workingDir: string;
}

/**
 * SSH配置项接口
 */
interface SSHConfigItem {
  Host: string;
  HostName: string;
  User: string;
  Port: string;
  IdentityFile: string;
  IdentitiesOnly: string;
  StrictHostKeyChecking: string;
}

/**
 * RemoteSSH连接器类，用于管理与远程开发环境的SSH连接
 */
export class RemoteSSHConnector extends Disposable {
  /**
   * RemoteSSHConnector 构造函数
   * @param context 扩展上下文
   */
  constructor(context: vscode.ExtensionContext) {
    super();
    if (context.extension.extensionKind === vscode.ExtensionKind.UI) {
      this._register(
        vscode.commands.registerCommand('applicationmanager.connectRemoteSSH', (args) =>
          this.connectRemoteSSH(args)
      ));
    }
  }

  private replaceHomePathInConfig(content: string): string {
    const includePattern = new RegExp(
      `Include ${os.homedir()}/.ssh/aliyun/applicationmanager/devbox_config`,
      'g'
    )
    const includePattern2 = new RegExp(
      `Include "${os.homedir()}/.ssh/aliyun/applicationmanager/devbox_config"`,
      'g'
    )

    const includeLine = `Include ~/.ssh/aliyun/applicationmanager/devbox_config`

    if (includePattern.test(content)) {
      return content.replace(includePattern, '')
    }

    if (includePattern2.test(content)) {
      return content.replace(includePattern2, '')
    }

    if (content.includes(includeLine)) {
      return content
    }

    return `${includeLine}\n${content}`
  }

  private sshConfigPreProcess() {
    Logger.info('SSH config pre-processing')
    // 1. ensure .ssh/config exists
    ensureFileExists(defaultSSHConfigPath, '.ssh')
    // 2. ensure .ssh/aliyun/applicationmanager/devbox_config exists
    ensureFileExists(defaultDevboxSSHConfigPath, '.ssh/aliyun/applicationmanager')

    const customConfigFile = vscode.workspace
      .getConfiguration('remote.SSH')
      .get<string>('configFile', '')

    if (customConfigFile) {
      const resolvedPath = customConfigFile.replace(/^~/, os.homedir())
      try {
        const existingSSHConfig = fs.readFileSync(resolvedPath, 'utf8')
        const updatedConfig = this.replaceHomePathInConfig(existingSSHConfig)
        if (updatedConfig !== existingSSHConfig) {
          fs.writeFileSync(resolvedPath, updatedConfig)
        }
      } catch (error) {
        console.error(`Error reading/writing SSH config: ${error}`)
        this.handleDefaultSSHConfig()
      }
    } else {
      this.handleDefaultSSHConfig()
    }
    // 4. ensure sshConfig from version1 to version2
    convertSSHConfigToVersion2(defaultDevboxSSHConfigPath)

    Logger.info('SSH config pre-processing completed')
  }
  // 备份 devbox 的 SSH 配置
  private sshConfigPostProcess() {
    Logger.info('SSH config post-processing')

    try {
      const devboxSSHConfig = fs.readFileSync(
        defaultDevboxSSHConfigPath,
        'utf8'
      )
      const backupFolderPath = defaultSSHKeyPath + '/backup/devbox_config'
      if (!fs.existsSync(backupFolderPath)) {
        fs.mkdirSync(backupFolderPath, { recursive: true })
      }
      const backFileName = dayjs().format('YYYY-MM-DD_HH-mm-ss')
      const backupFilePath = `${backupFolderPath}/${backFileName}`

      fs.writeFileSync(backupFilePath, devboxSSHConfig)
      Logger.info(`SSH config backed up to ${backupFilePath}`)
    } catch (error) {
      Logger.error(`Failed to backup SSH config: ${error}`)
    }
  }

  private handleDefaultSSHConfig() {
    const existingSSHConfig = fs.readFileSync(defaultSSHConfigPath, 'utf8')
    const updatedConfig = this.replaceHomePathInConfig(existingSSHConfig)
    if (updatedConfig !== existingSSHConfig) {
      fs.writeFileSync(defaultSSHConfigPath, updatedConfig)
    }
  }

  /**
   * 连接远程SSH服务
   * @param args 连接参数
   */
  private async connectRemoteSSH(args: SSHConnectionArgs): Promise<void> {
    Logger.info(`Connecting to remote SSH: ${args.sshHostLabel}`);

    await this.ensureRemoteSSHExtInstalled();

    // 解析SSH连接参数
    const { sshUser, sshHost } = this.parseSSHDomain(args.sshDomain);

    await modifiedRemoteSSHConfig(args.sshHostLabel);

    // 创建SSH配置
    const sshConfigString = this.generateSSHConfigString(args, sshUser, sshHost);

    this.sshConfigPreProcess();

    // 写入SSH配置
    await this.writeSSHConfig(args.sshHostLabel, sshConfigString);

    // 创建私钥文件
    await this.createPrivateKeyFile(args.sshHostLabel, args.base64PrivateKey);

    Logger.info('Opening Devbox in VSCode');

    // 打开远程开发环境
    await this.openRemoteWorkspace(args.sshHostLabel, args.workingDir);

    Logger.info('Devbox opened in VSCode');

    this.sshConfigPostProcess();
  }

  /**
   * 解析SSH域信息
   * @param sshDomain SSH域字符串
   * @returns 包含用户名和主机的解析结果
   */
  private parseSSHDomain(sshDomain: string): { sshUser: string; sshHost: string } {
    const sshUser = sshDomain.split('@')[0];
    const sshHost = sshDomain.split('@')[1];
    return { sshUser, sshHost };
  }

  /**
   * 生成SSH配置字符串
   * @param args 连接参数
   * @param sshUser SSH用户名
   * @param sshHost SSH主机地址
   * @returns SSH配置字符串
   */
  private generateSSHConfigString(args: SSHConnectionArgs, sshUser: string, sshHost: string): string {
    const sshConfig: Record<string, string | string[]> = {
      Host: args.sshHostLabel,
      HostName: sshHost,
      User: sshUser,
      Port: args.sshPort,
      IdentityFile: `~/.ssh/aliyun/applicationmanager/${args.sshHostLabel}`,
      IdentitiesOnly: 'yes',
      StrictHostKeyChecking: 'no',
    };
    
    return SSHConfig.stringify(new SSHConfig().append(sshConfig));
  }

  /**
   * 写入SSH配置到文件
   * @param sshHostLabel 主机标签
   * @param sshConfigString SSH配置字符串
   */
  private async writeSSHConfig(sshHostLabel: string, sshConfigString: string): Promise<void> {
    try {
      Logger.info('Writing SSH config to .ssh/aliyun/applicationmanager/devbox_config');

      const existingDevboxConfigLines = fs
        .readFileSync(defaultDevboxSSHConfigPath, 'utf8')
        .split('\n');

      // 替换现有的SSH配置项
      const newDevboxConfigLines = this.removeExistingSSHConfig(existingDevboxConfigLines, sshHostLabel);

      fs.writeFileSync(
        defaultDevboxSSHConfigPath,
        newDevboxConfigLines.join('\n')
      );

      // 写入新的SSH配置到 .ssh/aliyun/applicationmanager/devbox_config
      fs.appendFileSync(defaultDevboxSSHConfigPath, `\n${sshConfigString}\n`);
      
      Logger.info('SSH config written to .ssh/aliyun/applicationmanager/devbox_config');
    } catch (error) {
      Logger.error(`Failed to write SSH configuration`, error);
      vscode.window.showErrorMessage(
        `${message.FailedToWriteSSHConfig}: ${error}`
      );
    }
  }

  /**
   * 移除现有SSH配置项
   * @param lines 配置文件行数组
   * @param sshHostLabel 主机标签
   * @returns 移除指定配置后的行数组
   */
  private removeExistingSSHConfig(lines: string[], sshHostLabel: string): string[] {
    const newLines: string[] = [];
    let skipLines = false;

    for (let i = 0; i < lines.length; i++) {
      const line = lines[i].trim();

      if (
        line.startsWith('Host ') &&
        line.substring(5).trim().startsWith(sshHostLabel)
      ) {
        skipLines = true;
        continue;
      }

      if (skipLines) {
        if (
          line.startsWith('Host ') ||
          i === lines.length - 1
        ) {
          skipLines = false;
        }
      }

      if (!skipLines) {
        newLines.push(lines[i]);
      }
    }
    
    return newLines;
  }

  /**
   * 创建私钥文件
   * @param sshHostLabel 主机标签
   * @param base64PrivateKey Base64编码的私钥
   */
  private async createPrivateKeyFile(sshHostLabel: string, base64PrivateKey: string): Promise<void> {
    try {
      Logger.info('Creating privateKey file in .ssh/aliyun/applicationmanager');
      const sshKeyPath = defaultSSHKeyPath + `/${sshHostLabel}`;
      
      // 确保私钥末尾有换行符，否则某些 SSH 客户端会报 invalid format 错误
      const privateKeyBuffer = Buffer.from(base64PrivateKey, 'base64');
      let privateKeyContent = privateKeyBuffer.toString('utf8');
      
      if (!privateKeyContent.endsWith('\n')) {
        privateKeyContent += '\n';
      }
      
      fs.writeFileSync(sshKeyPath, privateKeyContent, 'utf8');
      ensureFileAccessPermission(sshKeyPath);
      Logger.info('PrivateKey file created in .ssh/aliyun/applicationmanager');
    } catch (error) {
      Logger.error(`Failed to write SSH private key`, error);
      vscode.window.showErrorMessage(
        `${message.FailedToWriteSSHPrivateKey}: ${error}`
      );
    }
  }

  /**
   * 打开远程工作区
   * @param sshHostLabel 主机标签
   * @param workingDir 工作目录
   */
  private async openRemoteWorkspace(sshHostLabel: string, workingDir: string): Promise<void> {
    // NOTE: CodeBuddy uses other URI schema
    if (
      vscode.env.uriScheme === 'codebuddy' ||
      vscode.env.uriScheme === 'codebuddycn'
    ) {
      await vscode.commands.executeCommand(
        'vscode.openFolder',
        vscode.Uri.parse(
          `vscode-remote://codebuddy-remote-ssh+${sshHostLabel}${workingDir}`
        ),
        {
          forceNewWindow: true,
        }
      );
    } else {
      await vscode.commands.executeCommand(
        'vscode.openFolder',
        vscode.Uri.parse(
          `vscode-remote://ssh-remote+${sshHostLabel}${workingDir}`
        ),
        {
          forceNewWindow: true,
        }
      );
    }
  }

  private async ensureRemoteSSHExtInstalled(): Promise<boolean> {
      // 这些 IDE 内置了 remote-ssh 功能
    // qoder 和 lingma 都从 "Qoder" "Lingma" 切换到 "qoder" "lingma"，但我们应该兼容旧版本。
    const hasRemoteSSHInside =
      vscode.env.uriScheme === 'windsurf' ||
      vscode.env.uriScheme === 'trae' ||
      vscode.env.uriScheme === 'trae-cn' ||
      vscode.env.uriScheme === 'Qoder' ||
      vscode.env.uriScheme === 'qoder' ||
      vscode.env.uriScheme === 'Lingma' ||
      vscode.env.uriScheme === 'lingma' ||
      vscode.env.uriScheme === 'codebuddy' ||
      vscode.env.uriScheme === 'codebuddycn' ||
      vscode.env.uriScheme === 'antigravity'

    if (hasRemoteSSHInside) {
      return true
    }

    const msRemoteSSHId = 'ms-vscode-remote.remote-ssh'
    const openRemoteSSHId = 'jeanp413.open-remote-ssh' // kiro 使用这个
    // cursor 有自己的自定义扩展
    const cursorCustomRemoteSSHId = 'anysphere.remote-ssh'

    const msVscodeRemoteSSHExt = vscode.extensions.getExtension(msRemoteSSHId)
    const openRemoteSSHExt = vscode.extensions.getExtension(openRemoteSSHId)
    const cursorCustomRemoteSSHExt = vscode.extensions.getExtension(
      cursorCustomRemoteSSHId
    )

    // 如果 Remote-SSH 扩展已经安装（ms 或 anysphere），返回 true
    if (
      msVscodeRemoteSSHExt ||
      (vscode.env.uriScheme === 'cursor' && cursorCustomRemoteSSHExt) ||
      (vscode.env.uriScheme === 'kiro' && openRemoteSSHExt)
    ) {
      return true
    }

    const installRemoteSSHExtId =
      vscode.env.uriScheme === 'cursor'
        ? cursorCustomRemoteSSHId
        : vscode.env.uriScheme === 'kiro'
          ? openRemoteSSHId
          : msRemoteSSHId

    const install = message.Install

    const action = await vscode.window.showInformationMessage(
      message.PleaseInstallRemoteSSH,
      { modal: true },
      install
    )

    if (action !== install) {
      return false
    }

    await vscode.commands.executeCommand(
      'extension.open',
      installRemoteSSHExtId
    )
    await vscode.commands.executeCommand(
      'workbench.extensions.installExtension',
      installRemoteSSHExtId
    )

    Logger.info(`"${installRemoteSSHExtId}" extension is installed`)

    return true
  }
}
