import * as vscode from 'vscode';

import { Logger, LogLevel } from './common/logger';
import { UriHandler } from './utils/handleUri';
import { ToolCommands } from './commands/tools';
import { RemoteSSHConnector } from './commands/remoteConnector';

/**
 * ApplicationManager扩展类，负责扩展的生命周期管理
 */
class ApplicationManagerExtension {
  private context: vscode.ExtensionContext;
  private tools: ToolCommands;
  private remoteConnector: RemoteSSHConnector;
  private uriHandler: UriHandler;

  constructor(context: vscode.ExtensionContext) {
    this.context = context;
    this.tools = new ToolCommands(context);
    this.remoteConnector = new RemoteSSHConnector(context);
    this.uriHandler = new UriHandler();
  }

  /**
   * 激活扩展
   */
  public async activate(): Promise<void> {
    try {
      // 初始化日志服务
      Logger.init(this.context);
      
      // 设置日志级别（生产环境可设置为INFO或WARN）
      if (process.env.NODE_ENV === 'development') {
        Logger.setLogLevel(LogLevel.DEBUG);
      }
      
      Logger.info('Starting ApplicationManager extension activation');
      
      // 注册组件到VSCode订阅管理
      this.registerComponents();
      
      Logger.info('ApplicationManager extension activated successfully');
      
      console.log('Your extension "applicationmanager" is now active!');
    } catch (error) {
      Logger.error('Failed to activate ApplicationManager extension', error);
      throw error;
    }
  }

  /**
   * 注册扩展组件
   */
  private registerComponents(): void {
    // 注册工具命令
    this.context.subscriptions.push(this.tools);
    
    // 注册远程连接器
    this.context.subscriptions.push(this.remoteConnector);
    
    // 注册URI处理器
    this.context.subscriptions.push(
      vscode.window.registerUriHandler({
        handleUri: (uri) => this.uriHandler.handle(uri),
      })
    );
  }
}

/**
 * 激活扩展
 * @param context 扩展上下文
 * @returns 激活成功的Promise
 */
export async function activate(context: vscode.ExtensionContext): Promise<void> {
  const appExtension = new ApplicationManagerExtension(context);
  return await appExtension.activate();
}

/**
 * 停用扩展
 */
export function deactivate(): void {
  Logger.info('ApplicationManager extension deactivated');
}
