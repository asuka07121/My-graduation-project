import { defineStore } from 'pinia'
import { api, token, setToken } from './api.js'

// 旧接口没有片段统计，不能仅凭 UPLOADED 判断旧资料不可用。
export function canQuery(doc) {
  return !!doc && (doc.status === 'READY' || doc.chunkCount == null)
}

const workspace = () => ({ draft:'', turns:[], selectedId:null, result:null, running:false, askError:'', folded:false })

export const useStudy = defineStore('study', {
  state: () => ({
    user: null, notice: '', ready: false, documents: [], courses: [], loading: false, loadError: '',
    documentBusy: {},
    history: [], more: false, historyError: '', historyBusy: false, serial: 0, historySerial: 0,
    message: '', mode: 'RAG', lastAsk: 'RAG',
    spaces: {RAG: workspace(), CHAT: workspace(), SEARCH: workspace()},
  }),
  getters: {
    active: state => state.spaces[state.mode],
    busyIds: state => [state.spaces.SEARCH, state.spaces.RAG].filter(s=>s.running).map(s=>s.selectedId),
  },
  actions: {
    switchMode(mode) {
      if(mode !== 'SEARCH') this.lastAsk = mode
      this.mode = mode
    },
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
      if (user.role === 'ADMIN') return
      this.loadHistory()
    },
    clear(notice = '') {
      setToken(null)
      this.$reset()
      this.ready = true
      this.notice = notice
    },
    async signIn(username, password,role) {
      const data = await api('/auth/login', {method:'POST', body:{username, password,role}})
      setToken(data.token)
      this.enter(data.user)
    },
    async logout() {
      let notice = ''
      try { await api('/auth/logout', {method:'POST',timeout:7000}) }
      catch (e) { if (e.status !== 401) notice = '已退出本地账号，服务端暂未确认退出。' }
      this.clear(notice)
    },
    setDocuments(documents) {
      // 上传、建库、删除的结果优先于更早发出的列表请求。
      this.serial++
      this.loading = false
      this.documents = documents
      for (const space of [this.spaces.RAG, this.spaces.SEARCH]) {
        if (!documents.some(d => d.id === space.selectedId)) {
          space.selectedId = (documents.find(canQuery) ?? documents[0])?.id ?? null
          space.askError = ''
        }
        if (space.result && !documents.some(d => d.id === space.result.documentId)) {
          space.result = null
          space.turns=[]
          space.folded = false
        }
      }
    },
    async loadDocs() {
      const tag = ++this.serial
      const session = token()
      this.loading = true
      this.loadError = ''
      try {
        const admin=this.user?.role==='ADMIN'
        const [documents, courses] = await Promise.all([api(admin?'/admin/documents':'/documents'), api(admin?'/admin/courses':'/study/courses')])
        if (tag !== this.serial || session !== token()) return
        this.courses = courses
        this.setDocuments(documents)
      } catch(e) {
        if (!e.cancelled && tag === this.serial) this.loadError = e.message
      } finally {
        if (tag === this.serial) this.loading = false
      }
    },
    async loadHistory(append = false) {
      if (append && (this.historyBusy || !this.more)) return
      const tag = ++this.historySerial
      const session = token()
      this.historyError = ''
      this.historyBusy = true
      const beforeId = append ? this.history.at(-1)?.id : undefined
      const limit = append ? 20 : Math.min(100, Math.max(20, this.history.length))
      try {
        const rows = await api('/history', {params:{beforeId,limit,grouped:true}})
        if (tag !== this.historySerial || session !== token()) return
        this.history = append ? [...this.history,...rows] : rows
        this.more = rows.length === limit
      } catch(e) {
        if (!e.cancelled && session === token() && tag === this.historySerial) this.historyError = e.message
      } finally {
        if (session === token() && tag === this.historySerial) this.historyBusy = false
      }
    },
    resetQuestion(mode = this.lastAsk, documentId = this.spaces[mode].selectedId) {
      if (this.spaces[mode].running) return
      this.switchMode(mode)
      this.spaces[mode] = {...workspace(), selectedId:documentId}
    },
    resume(turns) {
      const last=turns.at(-1)
      this.resetQuestion(last.mode,last.documentId)
      Object.assign(this.active,{turns:[...turns],result:last})
    },
    forget(id) {
      for(const space of Object.values(this.spaces)){
        if(space.turns.some(r=>r.id===id)){
          space.turns=[]
          space.result=null
          space.folded=false
        }
      }
    },
    async send() {
      // 异步响应只更新发起请求的模式。
      const space = this.active
      const question = space.draft.trim()
      const mode = this.mode
      const doc = this.documents.find(d => d.id === space.selectedId)
      if (space.running || !question || question.length > 2000) return
      if (mode !== 'CHAT' && (!canQuery(doc) || this.documentBusy[doc.id])) return
      const session = token()
      space.running = true
      space.folded = false
      space.askError = ''
      const prior=space.result
      const previousId=mode==='SEARCH'?undefined:prior?.id
      space.result = null
      try {
        const url = mode === 'CHAT' ? '/chat' : '/documents/' + doc.id + (mode === 'RAG' ? '/ask' : '/search')
        const data = await api(url, {method:'POST', body: {question,previousId},timeout:245000})
        if (session !== token() || (mode !== 'CHAT' && !this.documents.some(d => d.id === doc.id))) return
        space.result = {
          question, mode, shared:!!doc?.shared, documentId: mode === 'CHAT' ? null : doc.id,
          documentName: mode === 'CHAT' ? null : doc.originalName,
          ...(mode === 'SEARCH' ? { hits: data } : data),
        }
        space.draft = ''
        if (mode !== 'SEARCH') { space.turns.push(space.result);this.loadHistory() }
      } catch(e) {
        if (!e.cancelled && e.status !== 401 && session === token()) {
          space.folded = false
          space.result=prior
          space.askError = e.message
          if (mode !== 'CHAT' && [404, 409].includes(e.status)) this.loadDocs()
        }
      } finally { if (session === token()) space.running = false }
    },
  },
})
