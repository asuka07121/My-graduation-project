// Run npm run build first, then opt in with UI_TEST_ISOLATED=1.
// Requires a disposable Spring Boot fixture on 18081 with H2 and local model stubs.
// The test registers a new user and uploads the project's sample PDF. No saved session.
import assert from 'node:assert/strict'
import {randomUUID} from 'node:crypto'
import {existsSync} from 'node:fs'
import {fileURLToPath} from 'node:url'
import {chromium} from 'playwright-core'

import {preview} from 'vite'
const {UI_TEST_ISOLATED, BROWSER_PATH} = process.env
assert(UI_TEST_ISOLATED === '1', '请确认 18081 为隔离测试后端，并设置 UI_TEST_ISOLATED=1。')
process.env.LEARNING_QA_BACKEND = 'http://127.0.0.1:18081'
const ui = new URL('http://127.0.0.1:4175')
const pdf = fileURLToPath(new URL('../../output/pdf/os-study-notes.pdf', import.meta.url))
assert(existsSync(pdf), '缺少示例 PDF，需先准备 output/pdf/os-study-notes.pdf。')
const executablePath = BROWSER_PATH || [
  'C:/Program Files (x86)/Microsoft/Edge/Application/msedge.exe',
  'C:/Program Files/Google/Chrome/Application/chrome.exe',
  'C:/Program Files/Microsoft/Edge/Application/msedge.exe',
  '/usr/bin/chromium', '/usr/bin/google-chrome',
].find(existsSync)
assert(executablePath, '请设置浏览器可执行文件路径 BROWSER_PATH。')

const server = await preview({preview:{port:4175,strictPort:true}})
let browser
try {
  browser = await chromium.launch({executablePath,headless:true})
  const context = await browser.newContext({viewport:{width:1366, height:820}, serviceWorkers:'block'})
  // Use the actual Vite reverse proxy so Chromium sends the complete multipart PDF.
  const page = await context.newPage()
  page.setDefaultTimeout(15000)
  const errors = []
  page.on('pageerror', e => errors.push(e.message))
  const button = name => page.getByRole('button',{name,exact:true})
  const nav = name => page.getByRole('navigation').getByRole('link',{name,exact:true})
  const question = '操作系统中死锁的四个必要条件是什么？'
  const user = 'ui_' + randomUUID().slice(0,8)
  const password = randomUUID()
  const heading = page.getByRole('heading',{name:question,exact:true,level:1})
  const reference = page.locator('.cite[data-number="2"]').first()
  const pane = page.locator('.source-pane')

  await page.goto(ui.origin)
  await page.getByRole('link',{name:'立即注册'}).click()
  await page.waitForURL('**/#/register')
  await page.locator('#username').fill(user)
  await page.locator('#password').fill(password)
  await button('注册').click()
  await page.waitForURL('**/#/login')
  await page.locator('#username').fill(user)
  await page.locator('#password').fill(password)
  await button('登录').click()
  await page.getByRole('button',{name:'普通问答',exact:true}).click()
  await page.locator('#question').fill('什么是死锁？')
  await page.locator('#question').press('Enter')
  await page.locator('.prose').filter({hasText:'联调示例'}).waitFor()
  assert.equal(await page.locator('.cite').count(),0)
  console.log('通过普通问答和无引用渲染')
  await nav('知识库').click()

  await button('上传资料').click()
  const upload = page.getByRole('dialog',{name:'上传资料'})
  await upload.locator('select').selectOption('OS')
  await upload.locator('input[type=file]').setInputFiles(pdf)
  await button('上传并建库').click()
  await page.getByText(/已为\s*3\s*个片段生成向量/).waitFor()
  await button('预览').click()
  await page.locator('.original').filter({hasText:'死锁'}).waitFor()
  await button('切分片段').click()
  await page.getByRole('heading',{name:'片段 3'}).waitFor()
  await button('关闭预览').click()
  console.log('通过注册登录、上传建库、原文和片段预览')

  await button('检索').click()
  await page.locator('#question').fill('多个进程相互等待资源')
  await button('检索原文').click()
  await page.locator('.hit').first().waitFor()
  assert.equal(await page.locator('.hit').count(),3)
  await button('资料问答').click()
  await page.locator('#question').fill('火星有几颗卫星？')
  await button('发送问题').click()
  await page.locator('.prose').filter({hasText:'当前资料不足以回答这个问题。'}).waitFor()
  assert.equal(await page.locator('.source-row').count(), 0)
  console.log('通过语义检索与证据不足的问答')
  await nav('知识库').click()
  await button('提问').click()
  await page.locator('#question').fill(question)
  await page.locator('#question').press('Enter')
  await heading.waitFor()
  await reference.waitFor()
  assert.equal(await reference.innerText(), '[2]')
  assert.equal(await page.locator('.source-row').count(), 1)
  await reference.click()
  await pane.getByText(/第 1 页.*片段 2/).waitFor()
  assert.match(await pane.locator('blockquote').innerText(), /循环等待/)
  assert(await pane.locator('mark').count()>0)
  await page.keyboard.press('Escape')
  await pane.waitFor({state:'hidden'})
  assert(await reference.evaluate(el => document.activeElement === el), '关闭引用后应恢复焦点')
  console.log('通过资料问答、引用 [2] 去重和键盘焦点恢复')

  await nav('历史记录').click()
  const record = page.locator('main').getByRole('link',{name:new RegExp(question)})
  await record.click()
  await page.waitForURL(/#\/history\/\d+$/)
  await page.reload()
  await heading.waitFor()
  await page.setViewportSize({width:390,height:844})
  await reference.click()
  await pane.getByText(/提问时保存的原文快照/).waitFor()
  assert(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth),
    '手机宽度不应横向溢出')
  await button('关闭引用').click()
  await button('打开导航').click()
  await nav('历史记录').click()
  await page.waitForURL('**/#/history')
  await record.waitFor()
  console.log('通过历史快照、刷新恢复、手机宽度和折叠导航')

  await page.setViewportSize({width:1366,height:820})
  await button('删除记录 ' + question).click()
  const deleted = page.waitForResponse(r => r.request().method() === 'DELETE'
    && /\/api\/history\/\d+$/.test(r.url()))
  await button('确认删除').click()
  assert.equal((await deleted).status(),204)
  await record.waitFor({state:'hidden'})
  await page.locator('.user-link').click()
  await button('退出登录').click()
  await page.waitForURL('**/#/login')
  // 同一浏览器换账号，不应读到上一位用户的文档或历史。
  await page.getByRole('link',{name:'立即注册'}).click()
  const other = 'second_'+randomUUID().slice(0,8)
  await page.locator('#username').fill(other)
  await page.locator('#password').fill(password)
  await button('注册').click()
  await page.waitForURL('**/#/login')
  await page.locator('#username').fill(other)
  await page.locator('#password').fill(password)
  await button('登录').click()
  await page.getByText('提问后可在这里回顾。').waitFor()
  await nav('知识库').click()
  await page.getByText('添加第一份学习资料').waitFor()
  await nav('历史记录').click()
  await page.getByText('还没有问答记录').waitFor()
  await page.locator('.user-link').click()
  await button('退出登录').click()
  await page.waitForURL('**/#/login')
  console.log('通过跨账号资料与历史列表隔离')
  await page.goto(ui.origin+'/#/history')
  await page.waitForURL('**/#/login')
  assert.deepEqual(errors,[])
  console.log('通过删除、退出登录和未登录跳转。模型由本地联调服务模拟。')
} finally {
  await browser?.close()
  await server.close()
}
