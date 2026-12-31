<script setup>
import {Bookmark, NotebookPen, Sparkles} from 'lucide-vue-next'
import Rating from './Rating.vue'
import { computed, ref, nextTick, onMounted, onBeforeUnmount, watch } from 'vue'
import { FileText, Copy, Check, X, BookOpenText, Quote, ChevronRight, Search, History } from 'lucide-vue-next'
import EntryDialog from './EntryDialog.vue'
import { api } from './api.js'
import { useStudy } from './store.js'
import { renderAnswer, sourceParts, sourceExcerpt, when } from './format.js'

const props = defineProps({
  result:{type:Object,required:true},
  historic:Boolean,
  example:Boolean,
})
const study = useStudy()
const editor=ref()
function save(kind,hit){
  const r=props.result
  const refs=hit?[hit]:r.citations||[]
  const snapshot=refs.map(c=>(c.number?'['+c.number+'] ':'')+r.documentName+' · 第 '+c.pageNumber+' 页 · 片段 '+c.chunkNumber+'\n'+c.content).join('\n\n')
  editor.value.open({kind,title:hit?r.documentName+' · 第 '+hit.pageNumber+' 页':r.question,body:hit?hit.content:r.answer,snapshot})
}
const wholePage=ref('')
const readingPage=ref(false)
const pageError=ref('')
const available = computed(()=> !props.example && study.documents.some(d=>d.id===props.result.documentId))
let request
function clearPage() {
  request?.abort()
  wholePage.value=''
  pageError.value=''
  readingPage.value=false
}
async function togglePage() {
  if(wholePage.value) { clearPage(); return }
  if(readingPage.value || !selected.value) return
  const citation=selected.value
  const controller=new AbortController()
  request=controller
  pageError.value=''
  readingPage.value=true
  try {
    const pages=await api('/documents/'+citation.documentId+'/pages',{signal:controller.signal})
    if(controller.signal.aborted) return
    wholePage.value=pages.find(p=>p.pageNumber===citation.pageNumber)?.text||''
    if(!wholePage.value) pageError.value='未找到这一页的文字，已保留引用片段。'
  } catch(e) {
    if(!e.cancelled) pageError.value='暂时无法读取整页，仍可查看引用片段。'
  } finally { if(request===controller) readingPage.value=false }
}
watch(available,show=>{ if(!show) clearPage() })
const citations = computed(() => props.result.citations ?? [])
const excerpts = computed(() => citations.value.map(item =>
  sourceExcerpt(item.content, props.result.answer || '')
))
const rendered = computed(() => renderAnswer(props.result.answer || '', citations.value))
const mobile = window.matchMedia('(max-width: 1050px)')
const narrow = ref(mobile.matches)
const selected = ref(null)
const closeButton = ref()
const contentPane = ref()
const parts = computed(() => selected.value ? sourceParts(wholePage.value || selected.value.content, props.result.answer) : [])
watch(wholePage, scrollToEvidence, {flush:'post'})
function scrollToEvidence() {
  const pane=contentPane.value
  const target=pane?.querySelector('mark')
  if(!pane) return
  pane.scrollTop=0
  if (!target) return
  const offset=target.getBoundingClientRect().top-pane.getBoundingClientRect().top
  if(offset+target.offsetHeight>pane.clientHeight-24) pane.scrollTop=offset-pane.clientHeight/3
}
function cycleFocus(e) {
  if (!narrow.value) return
  e.preventDefault()
  const targets=[closeButton.value,contentPane.value,...contentPane.value.querySelectorAll('button:not(:disabled)')]
  const index=targets.indexOf(document.activeElement)
  targets[(index+(e.shiftKey?-1:1)+targets.length)%targets.length].focus()
}
const article = ref()
const copied = ref('')
let lastTrigger
let timer
function resize() {
  narrow.value=mobile.matches
  if (narrow.value && selected.value) closeButton.value?.focus()
}
function show(number, trigger) {
  const item = citations.value.find(c=>c.number===number)
  if(!item) return
  clearPage()
  selected.value=item
  lastTrigger=trigger
  nextTick(() => {
    if (trigger) closeButton.value?.focus({preventScroll:true})
    scrollToEvidence()
  })
}
function close() {
  clearPage()
  selected.value=null
  nextTick(()=>lastTrigger?.isConnected && lastTrigger.focus({preventScroll:true}))
}
function toggleSource(number, trigger) {
  if (selected.value?.number !== number) return show(number, trigger)
  lastTrigger = trigger
  close()
}
function openInline(e) {
  const button = e.target.closest('button[data-number]')
  if(button) show(Number(button.dataset.number),button)
}
function escape(e) { if(e.key==='Escape' && selected.value) close() }
function reset() {
  clearPage()
  selected.value = props.example && !narrow.value ? citations.value[0] : null
  if(article.value) article.value.scrollTop=0
  copied.value=''
  lastTrigger=null
}
watch(()=>props.result, reset, {immediate:true})
onMounted(() => {
  mobile.addEventListener('change', resize)
  window.addEventListener('keydown', escape)
})
onBeforeUnmount(() => {
  request?.abort()
  mobile.removeEventListener('change', resize)
  window.removeEventListener('keydown', escape)
  clearTimeout(timer)
})
async function copyAnswer() {
  try {
    await navigator.clipboard.writeText(props.result.answer)
    copied.value='已复制'
  } catch { copied.value='请手动选择文字复制' }
  clearTimeout(timer)
  timer=setTimeout(()=>copied.value='',2400)
}
</script>

<template>
 <div class="reading" :class="{expanded:selected && !narrow}">
   <div ref="article" class="answer-page" :inert="(selected && narrow) || undefined">
     <article>
      <div class="context">
        <FileText v-if="result.documentName" :size="16"/>
        <span class="truncate" :title="result.documentName">{{ result.documentName || '普通问答' }}</span>
        <span v-if="historic" class="date">{{when(result.createdAt)}}</span>
      </div>
      <h1>{{result.question}}</h1>
      <p class="rewrite" v-if="result.resolvedQuestion && result.resolvedQuestion!==result.question">本轮检索 · {{result.resolvedQuestion}}</p>
      <template v-if="result.mode==='SEARCH'">
        <h2><Search :size="18"/>检索结果 · {{result.hits.length}} 个片段</h2>
        <p v-if="!result.hits.length">这份资料里没有可显示的片段。</p>
        <section v-for="item in result.hits" :key="item.chunkId" class="hit">
          <div>第 {{item.pageNumber}} 页 · 片段 {{item.chunkNumber}} <span>相似度 {{item.score.toFixed(3)}}</span></div>
          <p>{{ item.content }}</p>
          <button v-if="!example" class="text-link" @click="save('STAR',item)">收藏片段</button>
        </section>
      </template>
      <template v-else>
        <h2 class="answer-label"><Sparkles :size="18"/>{{ result.mode==='RAG'?'资料回答':'回答' }}</h2>
        <div class="prose" @click="openInline" v-html="rendered"></div>
        <div class="answer-actions"><button class="copy" @click="copyAnswer"><Check v-if="copied==='已复制'" :size="15"/><Copy v-else :size="15"/><span aria-live="polite">{{copied || '复制回答'}}</span></button>
        <div v-if="!example" class="save-links"><button class="text-link" @click="save('STAR')"><Bookmark :size="15"/>收藏回答</button><button class="text-link" @click="save('NOTE')"><NotebookPen :size="15"/>保存为笔记</button></div></div>
        <section class="sources" v-if="citations.length">
          <h3>{{ historic ? '当时引用的原文' : '引用原文' }} <span>{{citations.length}}</span></h3>
          <button v-for="(item,i) in citations" :key="item.number" class="source-row" @click="toggleSource(item.number, $event.currentTarget)" :aria-expanded="selected?.number === item.number">
            <b>[{{item.number}}]</b>
            <span class="source-title truncate">{{result.documentName}}</span>
            <small>第 {{item.pageNumber}} 页</small>
            <ChevronRight :size="16"/>
            <span class="source-excerpt">{{excerpts[i]}}</span>
          </button>
        </section>
        <Rating v-if="!example && result.id" :result="result"/>
      </template>
     </article>
   </div>
   <div v-if="narrow && selected" class="source-curtain" @click="close"></div>
   <aside v-if="selected" aria-label="引用原文" :role="narrow?'dialog':'complementary'" :aria-modal="narrow || undefined" class="source-pane" @keydown.tab="cycleFocus">
     <header><Quote :size="18"/>原文对照 <span class="ref-no">[{{selected.number}}]</span><button ref="closeButton" class="icon-btn" aria-label="关闭引用" @click="close"><X :size="19"/></button></header>
     <div class="source-content" ref="contentPane" :key="selected.number" tabindex="0" aria-label="原文内容">
      <div class="paper">
        <h3><FileText :size="18"/>{{result.documentName}}</h3>
        <p class="place">第 {{selected.pageNumber}} 页　·　{{ wholePage ? '整页文字' : '片段 '+selected.chunkNumber }}
          <button v-if="available" type="button" class="text-link" :disabled="readingPage" @click="togglePage">{{ readingPage?'读取中…':wholePage?'返回片段':'查看整页' }}</button>
        </p>
        <p class="page-error" v-if="pageError" role="status">{{pageError}}</p>

        <blockquote><template v-for="(part,i) in parts" :key="i"><mark v-if="part.marked">{{part.text}}</mark><template v-else>{{part.text}}</template></template></blockquote>
        <button v-if="!example && !wholePage" class="text-link paper-save" @click="save('STAR',selected)"><Bookmark :size="15"/>收藏片段</button>
      </div>
      <p class="note" v-if="parts.some(p=>p.marked)"><span class="swatch"></span>与回答一致的原文</p>
      <p class="note" v-if="historic && !wholePage"><History :size="15"/>这是提问时保存的原文快照。</p>
      <p class="note">检索相似度　{{selected.score.toFixed(4)}}</p>
     </div>
   </aside>
  <EntryDialog v-if="!example" ref="editor"/>
 </div>
</template>
<style scoped>
.rewrite{margin:0 0 16px;color:var(--muted);font-size:14px;line-height:1.6}
.save-links {display:flex;gap:20px;font-size:14px;margin-top:12px}
.reading {display:flex;height:100%;min-height:0;overflow:hidden}
.answer-page {flex:1;min-width:0;overflow:auto;overscroll-behavior:contain;scrollbar-gutter:stable both-edges}
article {margin:0 auto;max-width:824px;padding:48px 38px 44px;overflow-wrap:anywhere}
.context,.date,h2,.copy,.source-row,.note,header{display:flex;align-items:center;gap:8px}
.context,.date,.copy,.note {color:var(--muted);font-size:14px}
.date {margin-left:auto;white-space:nowrap;font-variant-numeric:tabular-nums}
h1 {text-wrap:balance;margin:16px 0 36px;font-size:clamp(22px,1.95vw,30px);letter-spacing:.005em;line-height:1.55}
h2 {font-size:15px;color:var(--accent);margin-bottom:13px;gap:9px}
.prose,blockquote,.hit p {font-size:16px;line-height:1.95;letter-spacing:.018em}
.prose :deep(p) {margin:0 0 14px}
.prose :deep(ol), .prose :deep(ul) {margin:0 0 16px;padding-left:1.6em}
.prose :deep(li) {margin-bottom:8px}
.prose :deep(li p) {margin-bottom:5px}
.prose :deep(pre) {tab-size:4;line-height:1.65;white-space:pre;max-width:100%}
.prose :deep(tr:nth-child(even)) {background:var(--soft)}
.prose :deep(th) {text-align:left;background:var(--tint)}
.prose {max-width:44em;overflow-wrap:anywhere}
.prose :deep(li::marker) {color:var(--accent);font-weight:600}
.prose :deep(h1),.prose :deep(h2),.prose :deep(h3) {font-size:18px;margin:20px 0 8px}
.prose :deep(pre),.prose :deep(code) {background:#edf1f3;border-radius:6px;padding:2px 5px;font-size:.94em}
.prose :deep(pre){padding:14px;overflow:auto}
.prose :deep(pre code){padding:0}
.prose :deep(blockquote){margin:10px 0;padding:15px;background:var(--soft)}
.prose :deep(table) {display:block;max-width:100%;overflow:auto;border-collapse:collapse}
.prose :deep(td),.prose :deep(th){border:1px solid var(--line);padding:8px}
.prose :deep(.cite),.source-row b {font-size:14px;color:var(--accent);padding:2px 6px;background:var(--tint);line-height:1.5;font-weight:600;border-radius:5px;font-variant-numeric:tabular-nums}
.prose :deep(.cite:hover) {color:white;background:var(--accent)}
.copy {padding:6px 0;min-height:36px;font-size:13px}
.copy:hover {color:var(--accent)}
.sources {border-top:1px solid var(--line);margin-top:22px;padding-top:19px}
.sources h3 {font-size:14px}
.sources h3 span {color:var(--quiet);margin-left:4px;font-weight:400}
.source-row {width:100%;font-size:14px;gap:10px;border-radius:9px;padding:11px 12px;margin-top:10px;background:var(--soft)}
.source-row:hover,.source-row[aria-expanded=true] {background:var(--tint);color:var(--accent)}
.source-row small {margin-left:auto;white-space:nowrap;color:var(--muted);font-size:13px}
.source-row b {background:#fff}
.hit {padding:18px 0;border-top:1px solid var(--line)}
.hit div {font-size:14px;color:var(--muted);margin-bottom:10px}
.hit span {float:right}
.source-pane {display:flex;flex-direction:column;width:clamp(336px,30%,440px);background:#f0f3f5;border-left:1px solid var(--line);flex-shrink:0}
.source-pane header {padding:18px 18px 8px 26px;gap:10px;font-weight:600}
.source-pane header .icon-btn {margin-left:auto}
.source-content {padding:10px 22px 32px;overflow:auto}
.paper {background:white;border-radius:10px;box-shadow:0 4px 16px #1333560a;padding:26px 23px 34px;overflow-wrap:anywhere}
.page-error {color:var(--muted);font-size:14px;margin-bottom:12px}
.paper h3 {font-size:16px}
.place .text-link {padding:6px 0}
.place {display:flex;align-items:center;flex-wrap:wrap;justify-content:space-between;gap:4px;font-size:13px;color:var(--muted);margin:6px 0 19px;border-bottom:1px solid var(--line);padding-bottom:16px}
blockquote {margin:0;font-size:15px;white-space:pre-wrap;line-height:2.05;user-select:text}
mark,.swatch {background:#fff0bb;color:var(--ink)}
.swatch {display:inline-block;width:16px;height:12px}
.source-content:focus-visible{outline-offset:-3px}
@media(min-width:1051px) {
  .qa .expanded .source-pane {position:absolute;inset:0 0 0 auto}
}
.note {padding:13px 5px 0;font-size:13px;font-variant-numeric:tabular-nums}
@media(max-width:1050px){
 .source-curtain {position:fixed;inset:0;background:#17293c55;z-index:2099}
 .source-pane {position:fixed;z-index:2100;top:0;right:0;height:100dvh;width:min(420px,95vw)}
}
@media(max-width:740px){
 article {padding:26px 17px}
 .context {flex-wrap:wrap;gap:6px;font-size:13px}
 .context span {max-width:calc(100% - 26px)}
 .date {margin:0;font-size:13px}
 h1 {margin:12px 0 26px}
 .source-pane {width:100%;top:auto;bottom:0;height:auto;max-height:80dvh;border-radius:18px 18px 0 0;border:0}
 .source-content {padding:8px 14px max(26px,env(safe-area-inset-bottom))}
 .source-pane header {padding:9px 10px 2px 20px}
 .copy {min-height:44px}
}
@media(prefers-reduced-motion:no-preference){.source-pane {animation:open .2s cubic-bezier(.16,1,.3,1)}}
@keyframes open {from{opacity:0;transform:translateY(9px)}}
</style>
