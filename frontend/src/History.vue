<script setup>
import {ref} from 'vue'
import {useRouter} from 'vue-router'
import {Trash2, History, ChevronRight} from 'lucide-vue-next'
import {api} from './api.js'
import {when} from './format.js'
import {useStudy} from './store.js'
const study=useStudy()
const router=useRouter()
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
  try{
    await api('/history/'+target.value.id,{method:'DELETE'})
    study.history=study.history.filter(row=>row.id!==target.value.id)
    modal.value.close()
    study.message='已删除这条问答记录'
    if(!study.history.length && study.more) study.loadHistory()
  }catch(e){
    if(e.status===404) { modal.value.close();study.message=e.message;study.loadHistory() }
    else error.value=e.message
  }finally{busy.value=false}
}
</script>
<template>
  <div class="scroll-page">
    <div class="content-width">
      <h1 class="page-title">历史问答</h1>
      <p v-if="study.historyError" role="alert" class="status-line">{{study.historyError}}<button class="text-link" @click="study.loadHistory()">重新加载</button></p>
      <section v-else-if="!study.history.length && !study.historyBusy" class="none">
        <History :size="38"/>
        <h2>还没有问答记录</h2>
        <p>提问后，回答和引用原文会一起保存在这里。</p>
        <button class="secondary" @click="router.push('/')">去提问</button>
      </section>
      <div v-for="item in study.history" :key="item.id" class="row">
        <RouterLink :to="'/history/'+item.id">
          <strong class="truncate">{{item.question}}</strong>
          <span><time>{{when(item.createdAt)}}</time><span class="truncate">{{item.mode==='CHAT'?'普通问答':item.documentName}}</span></span>
        </RouterLink>
        <button class="icon-btn" :aria-label="'删除记录 '+item.question" title="删除记录" @click="confirm(item)"><Trash2 :size="17"/></button>
        <ChevronRight :size="17" class="chevron"/>
      </div>
      <p v-if="study.historyBusy" class="status-line" role="status">加载中…</p>
      <button v-else-if="study.more" class="secondary more" @click="study.loadHistory(true)">加载更早的记录</button>
    </div>
    <dialog ref="modal" aria-labelledby="confirm-history" @cancel="busy && $event.preventDefault()">
      <h2 id="confirm-history">删除这条问答记录？</h2>
      <p class="truncate">{{target?.question}}</p>
      <p>回答和引用快照将一同删除，无法恢复。</p>
      <p v-if="error" class="error" role="alert">{{error}}</p>
      <footer><button class="secondary" autofocus :disabled="busy" @click="modal.close()">取消</button><button class="primary" :disabled="busy" @click="remove">确认删除</button></footer>
    </dialog>
  </div>
</template>
<style scoped>
.page-title {margin-bottom:26px}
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
