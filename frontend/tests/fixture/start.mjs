import { spawnSync } from 'node:child_process'
import { existsSync, mkdirSync, readFileSync, readdirSync, writeFileSync, copyFileSync } from 'node:fs'
import { createServer } from 'node:net'
import { delimiter, join } from 'node:path'
import { fileURLToPath } from 'node:url'

const source = fileURLToPath(new URL('.', import.meta.url))
const root = fileURLToPath(new URL('../../../', import.meta.url))
const out = join(root, 'output', 'fixture-prepare')
const target = join(root, 'backend', 'target')
const reports = join(target, 'surefire-reports')

// 复用 Maven 构建的生产类与测试依赖。排除 test-classes 中的配置，避免影响夹具。
function classpath() {
  const files = existsSync(reports) ? readdirSync(reports).filter(name => /^TEST-.*\.xml$/.test(name)) : []
  const classes = join(target, 'classes')
  for (const file of files) {
    const xml = readFileSync(join(reports, file), 'utf8')
    const path = xml.match(/name="(?:surefire\.test|java)\.class\.path" value="([^"]+)"/)?.[1]
    if (!path) continue
    const jars = path.replaceAll('&amp;', '&').split(delimiter).filter(item => item.endsWith('.jar'))
    if (!jars.some(item => /[\\/]h2-[\d.]+\.jar$/.test(item)) || !jars.every(existsSync)) continue
    if (!existsSync(join(classes, 'com', 'learningqa', 'LearningQaApplication.class'))) break
    return ['.', classes, ...jars].join(delimiter).replaceAll('\\', '/')
  }
  throw new Error('缺少后端编译结果或本机依赖，请用 JDK 17 在 backend 运行 mvn test。')
}

function run(tool, args) {
  // 仅传递启动 JDK 所需的环境，排除数据库、模型密钥和 Spring 配置覆盖。
  const env = { TEMP: out, TMP: out }
  for (const key of ['PATH', 'SystemRoot', 'WINDIR', 'JAVA_HOME', 'LANG']) {
    if (process.env[key]) env[key] = process.env[key]
  }
  const result = spawnSync(tool, args, { cwd: out, env, stdio: 'inherit', windowsHide: true })
  if (result.error) throw result.error
  if (result.status !== 0) process.exit(result.status ?? 1)
}

const compileOnly = process.argv.includes('--compile-only')
if (!compileOnly) {
  // 如果端口已占用则立即停止，不触碰已有服务。
  await new Promise((resolve, reject) => {
    const probe = createServer()
    probe.once('error', () => reject(new Error('127.0.0.1:18081 不可用，未启动测试服务。')))
    probe.listen(18081, '127.0.0.1', () => probe.close(resolve))
  })
}
mkdirSync(out, { recursive: true })
writeFileSync(join(out, 'cp.args'), '-cp "' + classpath() + '"\n')
copyFileSync(join(source, 'check-schema.sql'), join(out, 'check-schema.sql'))
run('javac', ['-encoding', 'UTF-8', '@cp.args', '-d', '.', join(source, 'BrowserCheck.java')])
console.log('已编译测试服务。')
if (!compileOnly) {
  console.log('正在启动本地 H2 和模拟模型，看到 Started BrowserCheck 后另开终端运行测试。按 Ctrl+C 停止。')
  run('java', ['-Djava.io.tmpdir=' + out, '-Duser.home=' + out, '-Dfile.encoding=UTF-8', '@cp.args', 'BrowserCheck'])
}
