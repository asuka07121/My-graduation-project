import axios from 'axios'

const key = 'learning-qa.token'
const client = axios.create({ baseURL: '/api', timeout: 150000 })
const active = new Set()
export const token = () => sessionStorage.getItem(key)

export function setToken(value) {
  for (const controller of active) controller.abort()
  if (value) sessionStorage.setItem(key, value)
  else sessionStorage.removeItem(key)
}

function explain(status, url) {
  if (status === 400) return '请求内容有误，请检查填写的信息。'
  if (status === 401) return '登录已过期，请重新登录。'
  if (status === 403) return '当前账号无权访问。'
  if (status === 404) return url.startsWith('/history') ? '这条记录已不存在或无法访问。' : '资料不存在或无法访问。'
  if (status === 409) return '这份资料尚未完成索引，请前往知识库重新构建。'
  if (status === 413) return '文件过大，请选择 20 MB 以内的 PDF。'
  if (status === 422) return '暂时无法提取文字，请使用可复制文字的 PDF。'
  if (status === 429) return '请求过于频繁，请稍后重试。'
  if (status === 502 && /\/(embeddings|search|ask)$/.test(url)) return '向量服务暂时不可用，请检查 Ollama 后重试。'
  return '服务暂时不可用，请稍后重试。'
}

// 只向项目的同源 API 发送当前标签页的令牌。
export async function api(url, { method = 'GET', body, params, timeout, signal } = {}) {
  if (!/^\/[a-z]/.test(url)) throw new Error('接口地址无效')
  const auth = /^\/auth\/(register|login|reset-password)$/.test(url) ? null : token()
  const controller = new AbortController()
  active.add(controller)
  const abort = () => controller.abort()
  signal?.addEventListener('abort', abort, { once: true })
  try {
    const response = await client.request({
      url, method, data: body, params,
      timeout: timeout ?? (url.endsWith('/embeddings') ? 0 : 150000),
      signal: signal?.aborted ? signal : controller.signal,
      headers: auth ? { Authorization: 'Bearer ' + auth } : {},
    })
    if (response.status !== 204 && typeof response.data === 'string') throw new Error('invalid response')
    return response.data
  } catch (cause) {
    const status = cause.response?.status || 0
    const detail = cause.response?.data?.error
    const message = axios.isCancel(cause) ? '请求已取消。'
      : cause.code === 'ECONNABORTED' ? '请求超时，请稍后查看结果或重试。'
      : !status ? '无法连接学习服务，请检查网络和后端服务。'
      : typeof detail === 'string' && /[\u4e00-\u9fff]/.test(detail) ? detail : explain(status, url)
    if (status === 401 && auth && auth === token()) window.dispatchEvent(new Event('session-expired'))
    throw Object.assign(new Error(message), { status, cancelled: axios.isCancel(cause) })
  } finally {
    active.delete(controller)
    signal?.removeEventListener('abort', abort)
  }
}
