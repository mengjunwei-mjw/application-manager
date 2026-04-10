import * as vscode from 'vscode';

/**
 * 释放所有可释放的对象
 * @param disposables 可释放对象数组
 */
export function disposeAll(disposables: vscode.Disposable[]): void {
  while (disposables.length) {
    const item = disposables.pop()
    if (item) {
      item.dispose()
    }
  }
}

/**
 * 可释放资源的基类
 * 实现了 VSCode 扩展中的资源管理机制
 */
export abstract class Disposable {
  private _isDisposed = false

  protected _disposables: vscode.Disposable[] = []

  /**
   * 释放资源
   * 释放该对象持有的所有资源
   */
  public dispose(): any {
    if (this._isDisposed) {
      return
    }
    this._isDisposed = true
    disposeAll(this._disposables)
  }

  /**
   * 注册一个可释放对象
   * 将该对象添加到内部的可释放对象列表中，当该Disposable被释放时，也会自动释放注册的对象
   * @param value 要注册的可释放对象
   * @returns 注册的可释放对象
   */
  protected _register<T extends vscode.Disposable>(value: T): T {
    if (this._isDisposed) {
      value.dispose()
    } else {
      this._disposables.push(value)
    }
    return value
  }

  /**
   * 检查对象是否已经被释放
   * @returns 如果对象已经被释放则返回 true，否则返回 false
   */
  protected get isDisposed(): boolean {
    return this._isDisposed
  }
}
