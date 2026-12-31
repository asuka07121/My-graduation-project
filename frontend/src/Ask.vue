<script setup>
import {computed, nextTick, ref, watch} from 'vue'
import {ElSelect,ElOption} from 'element-plus/es/components/select/index.mjs'
import { Check, ShieldCheck, CornerDownLeft, ChevronDown, ChevronUp, BookOpenText, Search, MessageCircle, ArrowUp, CloudUpload, LoaderCircle, FileText } from 'lucide-vue-next'
import PdfMark from './PdfMark.vue'
import Academy from './Academy.vue'
import Thread from './Thread.vue'
import Reading from './Reading.vue'
import {canQuery, useStudy} from './store.js'

const study=useStudy()
const area=ref()
const foldButton=ref()
const space=computed(()=>study.active)
const searching=computed(()=>study.mode==='SEARCH')
async function toggleFold() {
  space.value.folded=!folded.value
  await nextTick()
  if(folded.value) foldButton.value?.focus()
  else { resize(); area.value?.focus() }
}
const options=[
  {mode:'RAG',label:'资料问答',icon:BookOpenText,prompt:'输入你的问题，我会标出原文出处…',hint:'问题和相关原文将发送给 DeepSeek，回答会标注引用。'},
  {mode:'SEARCH',label:'语义检索',icon:Search,prompt:'描述你想找的内容…',hint:'仅在本机检索所选资料，按相似度显示相关片段。'},
  {mode:'CHAT',label:'普通问答',icon:MessageCircle,prompt:'输入一个学习问题…',hint:'问题与本轮对话上下文将发送给 DeepSeek，不使用资料。'},
]
const option=computed(()=>options.find(o=>o.mode===study.mode))
const missing=computed(()=>study.mode!=='CHAT' && study.active.selectedId==null)
const selected=computed(()=>study.documents.find(doc=>doc.id===study.active.selectedId))
const unavailable=computed(()=>study.mode!=='CHAT' && selected.value &&
  (study.documentBusy[selected.value.id] || !canQuery(selected.value)))
const inProgress=computed(()=>!!(space.value.running || space.value.result))
const folded=computed(()=>inProgress.value && space.value.folded)
const canSend=computed(()=>!study.active.running && !missing.value && !unavailable.value && !!study.active.draft.trim() && study.active.draft.length <= 2000)
const submitText=computed(()=>study.mode==='SEARCH'?'检索原文':'发送问题')
function resize() {
  if(!area.value) return
  area.value.style.height='auto'
  area.value.style.height=Math.min(156,area.value.scrollHeight)+'px'
}
const sendHint = computed(()=> {
  if(study.active.running) return '请等待当前请求完成'
  if(missing.value) return study.loading ? '正在读取资料' : '请先上传或选择 PDF'
  if(unavailable.value) return '请等待资料建库完成'
  return study.active.draft.trim() ? submitText.value : '请先输入问题'
})
watch([()=>study.mode,()=>study.active.draft,folded], resize, {flush:'post'})
function submit() {
  if(canSend.value) study.send()
}
function enter(e) {
  if(e.isComposing || e.keyCode===229 || e.shiftKey) return
  e.preventDefault()
  submit()
}
const quickDocs = computed(() => study.documents
  .filter(doc => canQuery(doc) && !study.documentBusy[doc.id])
  .slice(0,3))
function chooseDocument(id) {
  Object.assign(space.value, { selectedId:id, turns:[], result:null, askError:'', folded:false })
  nextTick(() => area.value?.focus())
}
</script>

<template>
  <div class="qa" :class="{started:inProgress}">
    <Thread v-if="!searching && space.result" :turns="space.turns"/>
    <Reading v-else-if="study.active.result" :result="study.active.result"/>
    <div class="pending" role="status" v-else-if="study.active.running">
      <h1>{{study.active.draft}}</h1>
      <p><LoaderCircle :size="19" class="spin"/>{{ study.mode==='SEARCH' ? '正在检索资料…' : study.mode==='CHAT' ? '正在生成回答…' : '正在查找原文并生成回答…' }}</p>
    </div>
    <div v-else class="intro">
      <div class="intro-type">
        <h1>{{searching?'想查找哪段原文？':study.mode==='CHAT'?'今天想聊点什么？':'今天想学点什么？'}}</h1>
        <p>{{searching?'输入关键词或描述，定位相关段落。':study.mode==='CHAT'?'直接提问，无需选取资料。':'选一份资料，带着问题读。'}}</p>
      </div>
      <Academy/>
    </div>
    <div class="composer" :class="{folded}">
      <button v-if="folded" type="button" class="reopen" ref="foldButton" :aria-label="searching?'展开检索框':'展开提问框'" aria-expanded="false" aria-controls="ask-form" @click="toggleFold">
        <component :is="option.icon" :size="17"/>{{ option.label }}
        <span class="truncate">{{ space.draft || (searching ? '展开检索框' : '展开提问框') }}</span><ChevronUp :size="18"/>
      </button>
      <div v-if="study.active.askError" role="alert" class="error">{{study.active.askError}} <RouterLink v-if="study.mode!=='CHAT'" class="text-link" to="/library">查看资料</RouterLink></div>
      <form id="ask-form" v-show="!folded" @submit.prevent="submit">
        <div v-if="inProgress" class="modes">
          <button type="button" class="fold" aria-expanded="true" aria-controls="ask-form" :aria-label="searching?'收起检索框':'收起提问框'" @click="toggleFold">
            <ChevronDown :size="16"/>
          </button>
        </div>
        <textarea ref="area" id="question" v-model="study.active.draft" :placeholder="space.turns.length?'继续追问，结合前文回答…':option.prompt" :readonly="study.active.running" aria-label="问题" aria-describedby="send-hint" rows="1" maxlength="2000" @keydown.enter="enter" @vue:mounted="resize"/>
        <div class="foot">
          <template v-if="study.mode!=='CHAT'">
            <div class="choose" v-if="study.documents.length">
              <FileText :size="16"/>
              <ElSelect v-model="study.active.selectedId" filterable aria-label="选择资料" placeholder="选择资料" :disabled="study.active.running" no-match-text="没有匹配的资料" popper-class="picker" @change="chooseDocument">
                <ElOption v-for="doc in study.documents" :key="doc.id" :value="doc.id" :label="(doc.shared?'公共 · ':'')+doc.originalName">
                  <span :title="doc.originalName">{{doc.shared?'公共 · ':''}}{{doc.originalName}}{{study.documentBusy[doc.id] ? '（处理中）' : !canQuery(doc) ? '（待建库）' : ''}}</span>
                </ElOption>
              </ElSelect>
            </div>
            <span v-else-if="study.loading" role="status">正在读取资料…</span>
            <button v-else-if="study.loadError" type="button" class="text-link" @click="study.loadDocs()">重新加载资料</button>
            <RouterLink v-else class="upload" to="/library?upload=1"><CloudUpload :size="17"/>选择 PDF 上传</RouterLink>
          </template>
          <span v-else class="quiet">普通问答 · 连续对话</span>
          <small v-if="study.active.draft.length>1600">{{study.active.draft.length}} / 2000</small>
          <span class="action" :title="sendHint">
            <span aria-hidden="true" class="enter-key" v-if="study.active.draft.length<=1600">Enter <CornerDownLeft :size="13"/></span>
            <button class="go" type="submit" :disabled="!canSend" :aria-label="submitText" aria-describedby="send-hint"><ArrowUp :size="21" :stroke-width="2.3"/></button>
          </span>
        </div>
      </form>
      <div v-show="!folded" id="send-hint" class="hint">
        <span v-if="study.loadError && study.mode!=='CHAT'" role="alert" class="error">{{study.loadError}}</span>
        <span v-else-if="missing && !study.loading">请先上传可提取文字的 PDF，或切换到普通问答。</span>
        <span v-else-if="unavailable" role="status">
          {{study.documentBusy[study.active.selectedId] ? '这份资料正在处理，请稍候。' : '请先在知识库完成建库，或选择其他资料。'}}
          <RouterLink v-if="inProgress" class="text-link" to="/library">查看资料</RouterLink>
        </span>
        <span v-else-if="!searching && study.mode==='RAG'"><ShieldCheck :size="14" class="notice-icon"/>{{selected?.shared?'公共资料 · 脱敏主题用于热榜和补库，请勿输入个人信息。':''}}问题、上下文和原文片段将发送给 DeepSeek，可能产生费用。</span>
        <span v-else>{{option.hint}}</span>
      </div>
    </div>
    <section v-if="!inProgress && study.mode!=='CHAT' && (quickDocs.length || (!study.loading && !study.loadError))" class="quick-docs">
     <header><h2>选择学习资料</h2><RouterLink to="/library">个人知识库 <ArrowUp :size="14"/></RouterLink></header>
     <div v-if="quickDocs.length" class="file-grid">
       <button v-for="d in quickDocs" :key="d.id"
        :title="d.originalName" :aria-pressed="space.selectedId===d.id" @click="chooseDocument(d.id)">
         <PdfMark/><span class="file-info"><strong class="truncate">{{d.originalName}}</strong>
         <small>{{study.courses.find(c=>c.code===d.courseCode)?.name||d.courseCode}}{{d.shared?' · 公共资料':''}}</small></span>
         <span class="selector"><Check v-if="space.selectedId===d.id" :size="13" :stroke-width="3"/></span>
       </button>
     </div>
     <p v-else><RouterLink to="/public-library">浏览公共知识库，选取学习资料</RouterLink></p>
    </section>
  </div>
</template>

<style scoped>
.qa {height:100%;display:flex;flex-direction:column;overflow:auto}
.qa.started {overflow:hidden}
.intro {text-align:center;padding:46px 0 28px;margin-top:auto}
.intro svg {width:96px;color:var(--accent);margin-bottom:8px}
.intro h1 {font-size:30px;letter-spacing:.02em}
.composer {width:min(780px,100%);padding:0 24px 60px;margin:0 auto auto}
.started .composer {flex-shrink:0;padding:10px 24px 16px;margin:0 auto}
form {background:white;border-radius:18px;border:1px solid #cbd3db;padding:14px 16px 13px}
form:focus-within {border-color:#6b88b1}
.modes,.modes button,.foot,.go,.upload,.choose,.pending p{display:flex;align-items:center}
.modes {gap:4px}
.modes button,.upload {gap:7px;color:var(--muted);font-size:14px;border-radius:8px;padding:7px 12px}
textarea {height:33px;min-height:65px;margin:15px 0 10px;resize:none;display:block;border:0;outline:none!important;padding:4px 8px;font-size:16px;line-height:1.65;width:100%;background:transparent;scroll-margin:32px}
.started textarea {margin:7px 0 4px;min-height:36px}
.foot {gap:10px;font-size:14px;color:var(--muted)}
.foot small {margin-left:auto}
.quiet {margin-left:9px}
.action {margin-left:auto}
.action:has(:disabled){cursor:not-allowed}
.go:disabled {pointer-events:none}
.go {color:white;border-radius:50%;background:var(--accent);width:38px;height:38px;flex-shrink:0;justify-content:center}
.go:disabled {background:#e1e6ec;color:#647389;opacity:1}
.go:enabled:hover {background:#1e3f71}
form:has(textarea:focus-visible) {outline:2px solid #6083b8;outline-offset:1px}
.foot small+.action {margin:0}
.modes button.fold {margin-left:auto;font-weight:500}
.modes button.fold:hover,.reopen:hover {background:var(--tint)}
.reopen {display:flex;align-items:center;color:var(--accent);font-size:14px;font-weight:600;gap:8px}
.reopen {width:100%;padding:11px 16px;background:white;border-radius:12px;border:1px solid #cbd3db;white-space:nowrap}
.reopen span {color:var(--muted);font-weight:400;flex:1;margin-left:6px}
.started .composer.folded {padding-top:4px}
@media(max-width:390px){.modes button.fold{padding-inline:4px;gap:1px}}
.choose {max-width:min(340px,calc(100% - 50px));min-width:0;gap:7px;border-radius:8px;background:#f4f6f8;color:#385783;padding:0 0 0 11px}
.choose :deep(.el-select) {width:270px;max-width:calc(100% - 24px)}
.choose :deep(.el-select__wrapper){background:transparent;box-shadow:none;padding:7px 10px 7px 0}
.choose:focus-within {outline:2px solid #6b88b1}
.choose :deep(.el-select__placeholder){color:inherit}
.choose :deep(.el-select__selection){min-width:0}
.upload {color:var(--accent);background:var(--soft)}
.hint{font-size:13px;line-height:1.65;text-align:center;color:var(--quiet);margin-top:12px}
.error {margin:0 0 12px}
.pending {padding:46px 38px;overflow:auto;width:min(824px,100%);margin:0 auto;flex:1}
.pending h1 {font-size:24px;overflow-wrap:anywhere}
.pending p {gap:8px;color:var(--accent);margin-top:25px}
.started :deep(.reading) {flex:1}
@media(min-width:1051px) {
  .qa:has(.expanded) {padding-right:clamp(336px,30%,440px)}
}
@media(max-width:740px) {
 .intro {padding-top:20px}
 .intro h1{font-size:24px}
 .composer,.started .composer{padding:8px 12px max(10px,env(safe-area-inset-bottom))}
 .composer{padding-bottom:34px}
 form{padding:8px 9px 10px;border-radius:14px}
 .go{width:44px;height:44px}
 .modes{gap:0;justify-content:space-between}
 .modes button{min-height:42px;padding:5px 8px;gap:5px;font-size:13px}
 .hint{font-size:12px;margin-top:6px}
 .pending{padding:24px 18px}
 .choose {max-width:calc(100% - 54px)}
 .foot small {display:none}
 .foot small+.action {margin-left:auto}
 textarea{max-height:22dvh;margin:8px 0}
}
@media(max-height:540px){.intro{display:none}.composer{margin:auto}.hint{margin-top:6px}.started .composer {max-height:62dvh;overflow:auto}}
</style>
