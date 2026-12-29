import { defineStore } from 'pinia'
import { api, token, setToken } from './api.js'

export const useStudy = defineStore('study', {
  state: () => ({
    user: null, notice: '', ready: false, documents: [], courses: [], loading: false, loadError: '',
    history: [], more: false, historyError: '', historyBusy: false, serial: 0, historySerial: 0,
    message: '', selectedId: null, mode: 'RAG', draft: '', result: null, running: false, askError: '',
  }),
  actions: {
    async restore() {
      if (this.ready) return
      this.ready = true
      if (!token()) return
      try { this.enter(await api('/auth/me', {timeout: 9000})) }
      catch (e) { if (!e.cancelled && e.status !== 401) this.clear(e.message) }
    },
    enter(user) {
      this.user = user
      this.notice = ''
      this.loadDocs()
      this.loadHistory()
    },
    clear(notice = '') {
      setToken(null)
      this.$reset()
      this.ready = true
      this.notice = notice
    },
    async signIn(username, password) {
      const data = await api('/auth/login', {method:'POST', body:{username, password}})
      setToken(data.token)
      this.enter(data.user)
    },
    async logout() {
      let notice = ''
      try { await api('/auth/logout', {method:'POST',timeout:7000}) }
      catch (e) { if (e.status !== 401) notice = '已退出本地账号，服务端暂未确认退出。' }
      this.clear(notice)
    },
    async loadDocs() {
      const tag = ++this.serial
      this.loading = true
      this.loadError = ''
      try {
        const [documents, courses] = await Promise.all([api('/documents'), api('/courses')])
        if (tag !== this.serial) return
        this.documents = documents
        this.courses = courses
        if (!documents.some(d => d.id === this.selectedId)) this.selectedId = documents[0]?.id ?? null
      } catch(e) {
        if (!e.cancelled && tag === this.serial) this.loadError = e.message
      } finally {
        if (tag === this.serial) this.loading = false
      }
    },
    async loadHistory(append = false) {
      if (append && (this.historyBusy || !this.more)) return
      const tag = ++this.historySerial
      this.historyError = ''
      this.historyBusy = true
      const beforeId = append ? this.history.at(-1)?.id : undefined
      const limit = append ? 20 : Math.min(100, Math.max(20, this.history.length))
      try {
        const rows = await api('/history', {params:{beforeId,limit}})
        if (tag !== this.historySerial) return
        this.history = append ? [...this.history,...rows] : rows
        this.more = rows.length === limit
      } catch(e) {
        if (!e.cancelled && tag === this.historySerial) this.historyError = e.message
      } finally {
        if (tag === this.historySerial) this.historyBusy = false
      }
    },
    resetQuestion(mode = this.mode, documentId = this.selectedId) {
      if (this.running) return
      this.draft = ''
      this.mode = mode
      this.selectedId = documentId
      this.result = null
      this.askError = ''
    },
    async send() {
      const question = this.draft.trim()
      const mode = this.mode
      const doc = this.documents.find(d => d.id === this.selectedId)
      if (this.running || !question || question.length > 2000 || (mode !== 'CHAT' && !doc)) return
      this.running = true
      this.askError = ''
      this.result = null
      try {
        const url = mode === 'CHAT' ? '/chat' : '/documents/' + doc.id + (mode === 'RAG' ? '/ask' : '/search')
        const data = await api(url, {method:'POST', body: {question}})
        this.result = {
          question, mode, documentName: mode === 'CHAT' ? null : doc.originalName,
          ...(mode === 'SEARCH' ? { hits: data } : data),
        }
        this.draft = ''
        if (mode !== 'SEARCH') this.loadHistory()
      } catch(e) {
        if (!e.cancelled && e.status !== 401) this.askError = e.message
      } finally { this.running = false }
    },
  },
})
