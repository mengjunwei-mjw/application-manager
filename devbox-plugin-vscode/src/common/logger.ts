import * as vscode from 'vscode';

/**
 * 日志级别枚举
 */
export enum LogLevel {
  DEBUG = 'DEBUG',
  INFO = 'INFO',
  WARN = 'WARN',
  ERROR = 'ERROR'
}

/**
 * 日志服务类，提供统一的日志记录功能
 */
export class Logger {
  private static outputChannel: vscode.OutputChannel;
  private static logLevel: LogLevel = LogLevel.INFO; // 默认日志级别

  /**
   * 初始化日志服务
   * @param context 扩展上下文
   */
  public static init(context: vscode.ExtensionContext): void {
    if (!this.outputChannel) {
      this.outputChannel = vscode.window.createOutputChannel('Application Manager');
    }
  }

  /**
   * 设置日志级别
   * @param level 日志级别
   */
  public static setLogLevel(level: LogLevel): void {
    this.logLevel = level;
  }

  /**
   * 判断当前日志级别是否允许输出指定级别的日志
   * @param level 待检测的日志级别
   * @returns 是否允许输出
   */
  private static shouldLog(level: LogLevel): boolean {
    const levels = {
      [LogLevel.DEBUG]: 0,
      [LogLevel.INFO]: 1,
      [LogLevel.WARN]: 2,
      [LogLevel.ERROR]: 3
    };
    
    return levels[level] >= levels[this.logLevel];
  }

  /**
   * 记录信息级别日志
   * @param message 日志消息
   * @param params 可选参数
   */
  public static info(message: string, ...params: unknown[]): void {
    if (!this.shouldLog(LogLevel.INFO)) return;
    this.writeLog(LogLevel.INFO, message, ...params);
  }

  /**
   * 记录错误级别日志
   * @param message 日志消息
   * @param error 错误对象
   * @param params 可选参数
   */
  public static error(message: string, error?: unknown, ...params: unknown[]): void {
    if (!this.shouldLog(LogLevel.ERROR)) return;
    if (error) {
      const errorStr = this.formatError(error);
      this.writeLog(LogLevel.ERROR, `${message} - Error: ${errorStr}`, ...params);
    } else {
      this.writeLog(LogLevel.ERROR, message, ...params);
    }
  }

  /**
   * 记录警告级别日志
   * @param message 日志消息
   * @param params 可选参数
   */
  public static warn(message: string, ...params: unknown[]): void {
    if (!this.shouldLog(LogLevel.WARN)) return;
    this.writeLog(LogLevel.WARN, message, ...params);
  }

  /**
   * 记录调试级别日志
   * @param message 日志消息
   * @param params 可选参数
   */
  public static debug(message: string, ...params: unknown[]): void {
    if (!this.shouldLog(LogLevel.DEBUG)) return;
    if (process.env.NODE_ENV === 'development' || this.logLevel === LogLevel.DEBUG) {
      this.writeLog(LogLevel.DEBUG, message, ...params);
    }
  }

  /**
   * 格式化错误对象为字符串
   * @param error 错误对象
   * @returns 错误字符串
   */
  private static formatError(error: unknown): string {
    if (error instanceof Error) {
      return `${error.name}: ${error.message}\nStack: ${error.stack || 'No stack trace'}`;
    }
    if (typeof error === 'string') {
      return error;
    }
    try {
      return JSON.stringify(error);
    } catch (e) {
      return String(error);
    }
  }

  /**
   * 写入日志到输出通道
   * @param level 日志级别
   * @param message 日志消息
   * @param params 可选参数
   */
  private static writeLog(level: LogLevel, message: string, ...params: unknown[]): void {
    if (!this.outputChannel) {
      console.error('Logger not initialized');
      return;
    }
    
    const timestamp = new Date().toISOString();
    const paramStr = params.length > 0 ? ` - Params: ${JSON.stringify(params)}` : '';
    const logEntry = `[${level}] [${timestamp}] ${message}${paramStr}`;
    
    this.outputChannel.appendLine(logEntry);
  }

  /**
   * 显示日志输出面板
   */
  public static show(): void {
    if (this.outputChannel) {
      this.outputChannel.show();
    }
  }

  /**
   * 清空日志输出面板
   */
  public static clear(): void {
    if (this.outputChannel) {
      this.outputChannel.clear();
    }
  }
}
