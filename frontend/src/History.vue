<script setup>
import {ref,computed,watch,onActivated,onBeforeUnmount} from 'vue'
import {useRouter} from 'vue-router'
import {Trash2, History, ChevronRight} from 'lucide-vue-next'
import {api} from './api.js'
import {when} from './format.js'
import {useStudy} from './store.js'
const study=useStudy()
const router=useRouter()
const filters = [{label:'全部',value:''},{label:'资料问答',value:'RAG'},{label:'普通问答',value:'CHAT'}]
const mode=ref('')
const page=ref()
const filtered=ref([])
const loading=ref(false)
const failure=ref('')
const hasMore=ref(false)
const rows=computed(()=>mode.value ? filtered.value : study.history)
const pending=computed(()=>mode.value ? loading.value : study.historyBusy)
const loadError=computed(()=>mode.value ? failure.value : study.historyError)
const more=computed(()=>mode.value ? hasMore.value : study.more)
let request
let position=0
onActivated(()=>{ if(page.value) page.value.scrollTop=position })
onBeforeUnmount(()=>request?.abort())
function select(value) {
  if(mode.value===value) return
  request?.abort()
  mode.value=value
  page.value.scrollTop=position=0
  filtered.value=[]
  hasMore.value=false
  if(value) load()
}
// 侧边栏始终展示所有模式的最近提问。分类列表按独立游标向后加载。
watch(()=>study.history,()=>{ if(mode.value) load() })
async function load(append=false) {
  if(!mode.value) return study.loadHistory(append)
  request?.abort()
  const controller=new AbortController()
  request=controller
  loading.value=true
  failure.value=''
  const limit=append?20:Math.min(100,Math.max(20,filtered.value.length))
  const beforeId=append?filtered.value.at(-1)?.id:undefined
  try {
    const list=await api('/history',{params:{mode:mode.value,limit,beforeId,grouped:true},signal:controller.signal})
    if(controller.signal.aborted) return
    filtered.value=append?[...filtered.value,...list]:list
    hasMore.value=list.length===limit
  } catch(e) {
    if(!e.cancelled) failure.value=e.message
  } finally {
    if(request===controller) loading.value=false
  }
}
const modal=ref()
const target=ref(null)
const busy=ref(false)
const error=ref('')
function confirm(item) {
  error.value=''
  target.value=item
  modal.value.showModal()
}
async function remove() {
  if(busy.value) return
  busy.value=true
  const id=target.value.id
  try{
    await api('/history/'+id,{method:'DELETE',params:target.value.turns>1?{all:true}:undefined})
    study.forget(id)
    if (!study.user || !modal.value) return
    study.historySerial++
    study.historyBusy=false
    filtered.value=filtered.value.filter(row=>row.id!==id)
    study.history=study.history.filter(row=>row.id!==id)
    modal.value.close()
    study.message='已删除这条问答记录'
    if(study.more && study.history.length<8) study.loadHistory()
  }catch(e){
    if(e.status===404) { modal.value.close();study.message=e.message;study.loadHistory() }
    else error.value=e.message
  }finally{busy.value=false}
}
</script>
<template>
  <div ref="page" class="scroll-page" @scroll="position=$event.target.scrollTop">
    <div class="content-width">
      <h1 class="page-title">历史问答</h1>
      <div class="filters" role="group" aria-label="筛选问答类型">
        <button v-for="item in filters" :key="item.value" :aria-pressed="mode===item.value" @click="select(item.value)">{{ item.label }}</button>
      </div>
      <p v-if="loadError" role="alert" class="status-line">{{loadError}}<button class="text-link" @click="load()">重新加载</button></p>
      <section v-else-if="!rows.length && !pending" class="none">
        <History :size="38"/>
        <h2>{{ mode ? (mode==='CHAT'?'还没有普通问答':'还没有资料问答') : '还没有问答记录' }}</h2>
        <p>{{ mode==='CHAT' ? '普通问答不需要上传资料。' : '提问后，回答和引用原文会一起保存在这里。' }}</p>
        <button class="secondary" @click="study.switchMode(mode || study.lastAsk);router.push('/')">去提问</button>
      </section>
      <div v-for="item in rows" :key="item.id" class="row">
        <RouterLink :to="'/history/'+item.id">
          <strong class="truncate">{{item.turns>1?item.turns+' 轮 · ':''}}{{item.question}}</strong>
          <span><span class="kind">{{item.mode==='CHAT'?'普通问答':'资料问答'}}</span><time>{{when(item.createdAt)}}</time>
            <span v-if="item.documentName" class="truncate filename" :title="item.documentName">{{item.documentName}}</span>
          </span>
        </RouterLink>
        <button class="icon-btn" :aria-label="'删除记录 '+item.question" title="删除记录" @click="confirm(item)"><Trash2 :size="17"/></button>
        <ChevronRight :size="17" class="chevron"/>
      </div>
      <p v-if="pending" class="status-line" role="status">加载中…</p>
      <button v-else-if="more && !loadError" class="secondary more" @click="load(true)">加载更早的记录</button>
    </div>
    <dialog ref="modal" aria-labelledby="confirm-history" @cancel="busy && $event.preventDefault()">
      <h2 id="confirm-history">{{target?.turns>1?'删除整段对话（共 '+target.turns+' 轮）？':'删除这条问答记录？'}}</h2>
      <p class="truncate">{{target?.question}}</p>
      <p>所选对话的回答和历史引用快照将被删除，无法恢复。已保存的收藏、笔记、练习和错题会保留，评价和累计统计不变。</p>
      <p v-if="error" class="error" role="alert">{{error}}</p>
      <footer><button class="secondary" autofocus :disabled="busy" @click="modal.close()">取消</button><button class="primary" :disabled="busy" @click="remove">确认删除</button></footer>
    </dialog>
  </div>
</template>
<style scoped>
.page-title {margin-bottom:16px}
.filters {display:flex;border-bottom:1px solid var(--line);gap:clamp(16px,4vw,32px)}
.filters button {color:var(--muted);padding:10px 2px;border-bottom:2px solid transparent;margin-bottom:-1px;min-height:44px}
.filters button:hover,.filters button[aria-pressed=true],.kind {color:var(--accent)}
.filters button[aria-pressed=true] {border-color:var(--accent);font-weight:600}
.kind {flex-shrink:0}
.row a {grid-template-columns:minmax(0,1fr)}
@media(max-width:600px){.row a>span{flex-wrap:wrap;row-gap:2px!important}.filename{flex-basis:100%}.row .icon-btn{flex-shrink:0}}
.row {display:flex;align-items:center;border-bottom:1px solid var(--line);gap:12px}
.row a{flex:1;min-width:0;display:grid;gap:6px;padding:18px 0}
.row a>span{display:flex;align-items:center;font-size:13px;gap:14px;min-width:0;color:var(--muted)}
.row time{white-space:nowrap;font-variant-numeric:tabular-nums}
.row strong{font-size:16px;font-weight:500}
.row a:hover{color:var(--accent)}
.row button:hover{color:var(--warn);background:#faebe9}
.chevron{color:var(--muted)}
.none{text-align:center;padding:11vh 0;color:var(--muted)}
.none h2{font-size:19px;margin:14px 0 6px;color:var(--ink)}
.none button,.more{margin-top:24px}
dialog {width:min(calc(100% - 32px),420px);padding:26px;border:0;border-radius:16px;color:var(--ink)}
dialog::backdrop{background:#15253655}
dialog h2{font-size:19px}
dialog p{margin-top:10px;font-size:14px;color:var(--muted)}
dialog .primary{background:var(--warn)}
footer{display:flex;gap:12px;justify-content:flex-end;margin-top:24px}
@media(max-width:600px){.chevron{display:none}.row{gap:8px}}
</style>
