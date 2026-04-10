import * as fs from 'fs';
import { Logger } from '../common/logger';

/**
 * 将 SSH 配置从版本1转换为版本2
 * 此函数负责将旧格式的 SSH 配置文件转换为新格式，包括主机名标准化和工作目录提取
 * @param filePath SSH 配置文件路径
 */
export function convertSSHConfigToVersion2(filePath: string) {
  const output: Record<string, Record<string, string>> = {}
  let result = ''

  const data = fs.readFileSync(filePath, 'utf8')

  if (!data.includes('# WorkingDir:')) {
    Logger.info('SSH config is already in the latest version2.')
    return
  }

  Logger.info('Converting SSH config to the latest version2.')

  const lines = data.split('\n')
  let currentWorkDir: any = null
  let formattedHostName = ''

  lines.forEach((line) => {
    line = line.trim()

    if (line.startsWith('# WorkingDir:')) {
      currentWorkDir = line.split(': ')[1].trim()
      return
    }

    const hostMatch = line.match(/^Host (.+)/)
    if (hostMatch) {
      let hostName = hostMatch[1]
      if (hostName.includes('_ns-')) {
        formattedHostName = hostName
      } else {
        hostName = hostName.replace(/-([^-\s]+)$/, '')
        const namespace = hostName.match(/ns-([a-z0-9]+)(?=-)/)
        if (namespace) {
          formattedHostName = hostName.replace(
            /^(.+)-ns-([a-z0-9]+)-(.+)$/,
            '$1_ns-$2_$3'
          )
        } else {
          formattedHostName = hostName
        }
      }

      output[formattedHostName] = {
        workDir: currentWorkDir,
      }
      return
    }

    if (line && !line.startsWith('# WorkingDir:')) {
      const keyValueMatch = line.match(/(\S+)\s+(.+)/)
      if (keyValueMatch) {
        const [_, key, value] = keyValueMatch
        output[formattedHostName][key] = value
      }
    }
  })

  for (const [host, config] of Object.entries(output)) {
    result += `Host ${host}\n`
    for (const [key, value] of Object.entries(config)) {
      if (key !== 'workDir') {
        result += `  ${key} ${value}\n`
      }
    }
    result += '\n'
  }
  result = result.trim()
  fs.writeFileSync(filePath, result, { encoding: 'utf8', flag: 'w' })

  Logger.info('SSH config converted to the latest version2.')
}
