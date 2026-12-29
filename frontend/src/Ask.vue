<script setup>
import {computed, nextTick, ref, watch} from 'vue'
import {ElSelect,ElOption} from 'element-plus/es/components/select/index.mjs'
import { BookOpenText, Search, MessageCircle, ArrowUp, CloudUpload, LoaderCircle, FileText, LibraryBig } from 'lucide-vue-next'
import Reading from './Reading.vue'
import {useStudy} from './store.js'

const study=useStudy()
const area=ref()
const options=[
  {mode:'RAG',label:'资料问答',icon:BookOpenText,prompt:'针对当前资料提问…',hint:'问题和相关原文将发送给 DeepSeek，回答会标注引用。'},
  {mode:'SEARCH',label:'语义检索',icon:Search,prompt:'描述你想找的内容…',hint:'仅在本机检索所选资料，按相似度显示相关片段。'},
  {mode:'CHAT',label:'普通问答',icon:MessageCircle,prompt:'输入一个学习问题…',hint:'仅将问题发送给 DeepSeek，不使用资料或历史对话。'},
]
const option=computed(()=>options.find(o=>o.mode===study.mode))
const missing=computed(()=>study.mode!=='CHAT' && study.selectedId==null)
const inProgress=computed(()=>study.running || study.result)
const canSend=computed(()=>!study.running && !missing.value && !!study.draft.trim() && study.draft.length <= 2000)
const title=computed(()=>study.mode==='SEARCH'?'想在资料里找什么？':study.mode==='CHAT'?'今天想了解什么？':'从一个问题开始')
const submitText=computed(()=>study.mode==='SEARCH'?'检索原文':'发送问题')
function resize() {
  if(!area.value) return
  area.value.style.height='auto'
  area.value.style.height=Math.min(156,area.value.scrollHeight)+'px'
}
watch(()=>study.draft, resize, {flush:'post'})
function submit() {
  if(canSend.value) study.send()
}
function enter(e) {
  if(e.isComposing || e.keyCode===229 || e.shiftKey) return
  e.preventDefault()
  submit()
}
function changeMode(mode) {
  study.mode=mode
  study.askError=''
  nextTick(()=>area.value?.focus())
}
</script>

<template>
  <div class="qa" :class="{started:inProgress}">
    <Reading v-if="study.result" :result="study.result"/>
    <div class="pending" role="status" v-else-if="study.running">
      <h1>{{study.draft}}</h1>
      <p><LoaderCircle :size="19" class="spin"/>{{ study.mode==='SEARCH' ? '正在检索资料…' : study.mode==='CHAT' ? '正在生成回答…' : '正在查找原文并生成回答…' }}</p>
    </div>
    <div v-else class="intro">
      <svg viewBox="0 0 120 74" aria-hidden="true" fill="none" stroke="currentColor" stroke-width="1.7">
        <path v-for="n in 6" :key="n" :d="`M60 61Q42 ${47-n*3} ${7+n*4} ${49-n*6}M60 61Q78 ${47-n*3} ${113-n*4} ${49-n*6}`"/>
        <path fill="#c58b29" stroke="none" d="M65 2q1 12 11 13-10 1-11 13-1-12-11-13 10-1 11-13Z"/>
      </svg>
      <h1>{{ title }}</h1>
    </div>
    <div class="composer">
      <div v-if="study.askError" role="alert" class="error">{{study.askError}} <RouterLink v-if="study.mode!=='CHAT'" class="text-link" to="/library">查看资料</RouterLink></div>
      <form @submit.prevent="submit">
        <div class="modes" role="group" aria-label="提问方式">
          <button v-for="o in options" :key="o.mode" type="button" :disabled="study.running" :aria-pressed="study.mode===o.mode" @click="changeMode(o.mode)">
           <component :is="o.icon" :size="16"/>{{o.label}}
          </button>
        </div>
        <textarea ref="area" id="question" v-model="study.draft" :placeholder="option.prompt" :readonly="study.running" aria-label="问题" rows="1" maxlength="2000" @keydown.enter="enter" @vue:mounted="resize"/>
        <div class="foot">
          <template v-if="study.mode!=='CHAT'">
            <div class="choose" v-if="study.documents.length">
              <FileText :size="16"/>
              <ElSelect v-model="study.selectedId" filterable aria-label="选择资料" placeholder="选择资料" :disabled="study.running" no-match-text="没有匹配的资料" popper-class="picker" @change="study.askError=''">
                <ElOption v-for="doc in study.documents" :key="doc.id" :value="doc.id" :label="doc.originalName">
                  <span :title="doc.originalName">{{doc.originalName}}</span>
                </ElOption>
              </ElSelect>
            </div>
            <span v-else-if="study.loading">正在读取资料…</span>
            <button v-else-if="study.loadError" type="button" class="text-link" @click="study.loadDocs()">重新加载资料</button>
            <RouterLink v-else class="upload" to="/library?upload=1"><CloudUpload :size="17"/>选择 PDF 上传</RouterLink>
          </template>
          <span v-else class="quiet">单次提问</span>
          <small v-if="study.draft.length>1600">{{study.draft.length}} / 2000</small>
          <button class="go" type="submit" :disabled="!canSend" :aria-label="submitText" :title="submitText"><ArrowUp :size="21" :stroke-width="2.3"/></button>
        </div>
      </form>
      <div class="hint">
        <span v-if="study.loadError && study.mode!=='CHAT'" role="alert" class="error">{{study.loadError}}</span>
        <span v-else-if="missing && !study.loading">请先上传可提取文字的 PDF，或切换到普通问答。</span>
        <span v-else>{{option.hint}}</span>
      </div>
      <RouterLink v-if="!inProgress" class="shortcut" to="/library"><LibraryBig :size="16"/>前往知识库</RouterLink>
    </div>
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
.modes,.modes button,.foot,.go,.upload,.choose,.pending p,.shortcut{display:flex;align-items:center}
.modes {gap:4px}
.modes button,.upload {gap:7px;color:var(--muted);font-size:14px;border-radius:8px;padding:7px 12px}
.modes button[aria-pressed=true] {color:#244a81;background:var(--tint);font-weight:600}
.modes button[aria-pressed=false]:hover,.upload:hover,.choose:hover {background:var(--soft);color:var(--accent)}
textarea {height:33px;min-height:65px;margin:15px 0 10px;resize:none;display:block;border:0;outline:none!important;padding:4px 8px;font-size:16px;line-height:1.65;width:100%;background:transparent;scroll-margin:32px}
.started textarea {margin:7px 0 4px;min-height:36px}
.foot {gap:10px;font-size:14px;color:var(--muted)}
.foot small {margin-left:auto}
.quiet {margin-left:9px}
.go {margin-left:auto;color:white;border-radius:50%;background:var(--accent);width:38px;height:38px;flex-shrink:0;justify-content:center}
.go:disabled {background:#e1e6ec;color:#647389;opacity:1}
.go:enabled:hover {background:#1e3f71}
form:has(textarea:focus-visible) {outline:2px solid #6083b8;outline-offset:1px}
.foot small+.go {margin:0}
.choose {max-width:min(340px,calc(100% - 50px));min-width:0;gap:7px;border-radius:8px;background:#f4f6f8;color:#385783;padding:0 0 0 11px}
.choose :deep(.el-select) {width:270px;max-width:calc(100% - 24px)}
.choose :deep(.el-select__wrapper){background:transparent;box-shadow:none;padding:7px 10px 7px 0}
.choose:focus-within {outline:2px solid #6b88b1}
.choose :deep(.el-select__placeholder){color:inherit}
.choose :deep(.el-select__selection){min-width:0}
.upload {color:var(--accent);background:var(--soft)}
.hint{font-size:13px;line-height:1.65;text-align:center;color:var(--quiet);margin-top:12px}
.shortcut {gap:7px;font-size:14px;color:var(--accent);width:fit-content;margin:29px auto 0;padding:8px}
.shortcut:hover {text-decoration:underline}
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
 .foot small+.go {margin-left:auto}
 textarea{max-height:22dvh;margin:8px 0}
}
@media(max-width:370px){.modes button svg{display:none}}
@media(max-height:540px){.intro{display:none}.composer{margin:auto}.hint,.shortcut{margin-top:6px}.started .composer {max-height:62dvh;overflow:auto}}
</style>
