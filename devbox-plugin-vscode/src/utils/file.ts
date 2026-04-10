import * as os from 'os';
import path from 'path';
import * as fs from 'fs';
import { execa } from 'execa';
import { Logger } from '../common/logger';

/**
 * 确保文件访问权限
 * @param filePath 文件路径
 */
export const ensureFileAccessPermission = async (filePath: string): Promise<void> => {
  Logger.info(`Ensuring file access permission for ${filePath}`);
  
  try {
    if (os.platform() === 'win32') {
      const username = os.userInfo().username;
      if (!username) {
        throw new Error('Cannot get username');
      }
      // await execa('icacls', [filePath, '/grant:r', `${username}:F`])
      await execa('icacls', [filePath, '/inheritance:d']);
      await execa('icacls', [filePath, '/remove:g', 'everyone']);
    } else {
      await execa('chmod', ['600', filePath]);
    }
    
    Logger.info(`File access permission set for ${filePath}`);
  } catch (error) {
    Logger.error(`Failed to set file access permission for ${filePath}`, error);
  }
};

/**
 * 确保文件存在
 * @param filePath 文件路径
 * @param parentDir 父目录路径
 */
export function ensureFileExists(filePath: string, parentDir: string): void {
  // 防止空字节注入攻击
  if (filePath.indexOf('\0') !== -1 || parentDir.indexOf('\0') !== -1) {
    throw new Error('Invalid path');
  }
  
  // 规范化路径并防止目录遍历攻击
  const safeFilePath = path.normalize(filePath).replace(/^(\.\.(\/|\\|$))+/, '');
  const safeParentDir = path
    .normalize(parentDir)
    .replace(/^(\.\.(\/|\\|$))+/, '');

  if (!fs.existsSync(safeFilePath)) {
    // 创建父目录
    fs.mkdirSync(path.resolve(os.homedir(), safeParentDir), {
      recursive: true,
    });
    
    // 创建文件
    fs.writeFileSync(safeFilePath, '', 'utf8');
  }
  
  // 设置文件权限
  ensureFileAccessPermission(safeFilePath);
}

/**
 * 异步确保文件存在
 * @param filePath 文件路径
 * @param parentDir 父目录路径
 */
export async function ensureFileExistsAsync(filePath: string, parentDir: string): Promise<void> {
  // 防止空字节注入攻击
  if (filePath.indexOf('\0') !== -1 || parentDir.indexOf('\0') !== -1) {
    throw new Error('Invalid path');
  }
  
  // 规范化路径并防止目录遍历攻击
  const safeFilePath = path.normalize(filePath).replace(/^(\.\.(\/|\\|$))+/, '');
  const safeParentDir = path
    .normalize(parentDir)
    .replace(/^(\.\.(\/|\\|$))+/, '');

  if (!fs.existsSync(safeFilePath)) {
    // 使用异步方式创建目录
    await fs.promises.mkdir(path.resolve(os.homedir(), safeParentDir), {
      recursive: true,
    });
    
    // 创建文件
    await fs.promises.writeFile(safeFilePath, '', 'utf8');
  }
  
  // 设置文件权限
  await ensureFileAccessPermission(safeFilePath);
}

/**
 * 检查文件是否存在
 * @param filePath 文件路径
 * @returns 文件是否存在
 */
export function fileExists(filePath: string): boolean {
  return fs.existsSync(filePath);
}

/**
 * 安全读取文件内容
 * @param filePath 文件路径
 * @returns 文件内容
 */
export function safeReadFile(filePath: string): string | null {
  try {
    if (!fileExists(filePath)) {
      Logger.warn(`File does not exist: ${filePath}`);
      return null;
    }
    
    return fs.readFileSync(filePath, 'utf8');
  } catch (error) {
    Logger.error(`Failed to read file: ${filePath}`, error);
    return null;
  }
}
