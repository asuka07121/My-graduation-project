<script setup>
import { computed, nextTick, ref, watch, onBeforeUnmount } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { Upload, PanelLeft, BookMarked, Search, X, Menu, LibraryBig, MessagesSquare, History, SquarePen, ChevronRight, FileText, Plus, BookOpenText } from 'lucide-vue-next'
import { canQuery, useStudy } from './store.js'
import {Users, NotebookPen, Bookmark, ChartColumn, ListChecks, BookOpenCheck, Layers} from 'lucide-vue-next'
import {ChevronDown} from 'lucide-vue-next'
import Brand from './Brand.vue'

const route = useRoute()
const router = useRouter()
const study = useStudy()
const hidden = ref(false)
const drawer = ref(false)
const navToggle = ref()
const sidebar = ref()
const admin = computed(()=>study.user?.role==='ADMIN')
const links = computed(()=>admin.value ? [
  {name:'admin',label:'数据看板',icon:ChartColumn},
  {name:'manageLibrary',label:'公共知识库',icon:LibraryBig},
  {name:'gaps',label:'待补充知识',icon:ListChecks},
  {name:'users',label:'用户管理',icon:Users},
  {name:'courses',label:'科目管理',icon:Layers},
] : [
  {name:'ask', label:'智能问答', icon:MessagesSquare},
  {name:'history', label:'历史记录', icon:History},
  {name:'library', group:'资料库', label:'个人知识库', icon:LibraryBig},
  {name:'shared', label:'公共知识库',icon:BookOpenText},
  {name:'stars',group:'学习空间',label:'我的收藏',icon:Bookmark},
  {name:'notes',label:'学习笔记',icon:NotebookPen},
  {name:'practice',group:'练习与分析',label:'智能练习',icon:ListChecks},
  {name:'mistakes',label:'错题本',icon:BookOpenCheck},
  {name:'stats',label:'学习统计',icon:ChartColumn},
])
const courseOpen = ref(true)
const selectedCourse = ref('')
const courseColors = ['#6889c3','#bb8c61','#699e88','#9783b9']
const courseDocs = computed(() => {
  const groups = new Map(study.courses.map(c => [c.code, {...c, docs:[]}]))
  for (const doc of study.documents) groups.get(doc.courseCode)?.docs.push(doc)
  return [...groups.values()]
})
const modes = [
  {id:'RAG', label:'资料问答', icon:BookOpenText},
  {id:'CHAT', label:'普通问答', icon:MessagesSquare},
  {id:'SEARCH', label:'语义检索', icon:Search},
]
const onDesk = computed(() => ['ask','search'].includes(route.name))
const documentMode = computed(() => route.name === 'search' ? 'SEARCH' : 'RAG')
async function openMode(mode) {
  if (mode !== 'SEARCH') study.switchMode(mode)
  await router.push(mode === 'SEARCH' ? '/search' : '/')
  await nextTick()
  document.querySelector('#question, .composer .reopen')?.focus()
}
function useDoc(doc) {
  const mode = documentMode.value
  const space = study.spaces[mode]
  if (space.running || study.documentBusy[doc.id] || !canQuery(doc)) return
  // 切换资料时清空旧引用和对话上下文，同时保留还未发送的问题。
  const draft = space.draft
  study.resetQuestion(mode, doc.id)
  study.spaces[mode].draft = draft
  openMode(mode)
}
watch(() => study.user?.id, () => {
  selectedCourse.value = ''
  courseOpen.value = true
})
let timer
watch(() => route.name, () => { study.message = '' })
watch(() => study.message, msg => {
  clearTimeout(timer)
  if (msg) timer = setTimeout(() => { study.message = '' }, 3600)
})
function toggleDrawer(open) {
  drawer.value = open
  nextTick(() => open ? sidebar.value?.querySelector('.mobile')?.focus() : navToggle.value?.focus())
}
function newQuestion() {
  study.resetQuestion()
  router.push('/')
  nextTick(() => document.querySelector('#question')?.focus())
}
const mobile = window.matchMedia('(max-width: 850px)')
function closeIfWide() { if (!mobile.matches) drawer.value = false }
mobile.addEventListener('change', closeIfWide)
onBeforeUnmount(() => { clearTimeout(timer); mobile.removeEventListener('change',closeIfWide) })
</script>

<template>
  <div v-if="!route.name" class="starting" role="status">正在打开拾页…</div>
  <RouterView v-else-if="route.meta.public || route.meta.standalone"/>
  <div v-else-if="study.user" :key="study.user.id" class="workspace" :class="{hidden,drawer}" @keydown.esc="drawer && toggleDrawer(false)">
    <div v-if="drawer" class="shade" @click="toggleDrawer(false)"></div>
    <aside class="side" ref="sidebar" aria-label="侧边栏" @click="e => drawer && e.target.closest('a,button') && toggleDrawer(false)">
      <div class="top">
        <RouterLink to="/" aria-label="拾页首页"><Brand/></RouterLink>
        <button class="icon-btn wide" aria-label="收起侧栏" @click="hidden=true"><PanelLeft :size="19"/></button>
        <button class="icon-btn mobile" aria-label="关闭导航"><X :size="20"/></button>
      </div>
      <p v-if="admin" class="admin-name">管理后台</p>
      <button v-else class="primary fresh" :disabled="study.spaces[study.lastAsk].running" @click="newQuestion"><SquarePen :size="17"/>新问答</button>
      <nav aria-label="主要功能">
        <template v-for="item in links" :key="item.name">
          <h2 v-if="item.group" class="group-label">{{ item.group }}</h2>
          <RouterLink :to="{name:item.name}" :class="{current: (onDesk && item.name==='ask') || route.name===item.name || (route.name==='detail' && item.name==='history')}">
           <component :is="item.icon" :size="17"/>{{item.label}}
          </RouterLink>
          <section v-if="item.name==='shared' && courseDocs.length" class="course-list">
            <button class="group-label" :aria-expanded="courseOpen" @click.stop="courseOpen=!courseOpen">我的课程<ChevronDown :size="14"/></button>
            <template v-if="courseOpen">
              <div v-for="(c,i) in courseDocs" :key="c.code">
               <button class="course" :class="{studying: onDesk && study.mode!=='CHAT' && c.docs.some(d=>d.id===study.active.selectedId)}" :aria-expanded="selectedCourse===c.code" @click.stop="selectedCourse=selectedCourse===c.code?'':c.code">
                 <BookMarked :size="16" :style="{color:courseColors[i % courseColors.length]}"/><span class="truncate">{{c.name}}</span><small v-if="c.docs.length">{{c.docs.length}}</small>
               </button>
               <div class="course-files" v-if="selectedCourse===c.code">
                <button v-for="d in c.docs" :key="d.id" :title="d.originalName"
                  :disabled="study.spaces[documentMode].running || study.documentBusy[d.id] || !canQuery(d)"
                  @click="useDoc(d)">
                 <FileText :size="14"/><span class="truncate">{{ d.originalName }}</span><small v-if="study.documentBusy[d.id] || !canQuery(d)">{{ study.documentBusy[d.id] ? "处理中" : "待建库" }}</small>
                </button>
                <RouterLink v-if="!c.docs.length && c.enabled" :to="{name:'library',query:{upload:'1',course:c.code}}"><Plus :size="14"/>上传资料</RouterLink>
                <p v-if="!c.docs.length && !c.enabled">科目已停用，暂无资料</p>
               </div>
              </div>
            </template>
          </section>
        </template>
      </nav>
      <section v-if="!admin && (study.history.length || study.historyError)" class="recent">
        <h2>最近提问</h2>
        <p v-if="study.historyError">暂时无法加载。<button class="text-link" @click="study.loadHistory()">重试</button></p>
        <RouterLink v-for="item in study.history.slice(0,8)" :key="item.id" :to="'/history/'+item.id" :title="item.question">
          <span class="truncate">{{ item.question }}</span>
        </RouterLink>
      </section>
      <RouterLink to="/account" class="user-link">
        <span class="portrait">{{study.user.username[0].toUpperCase()}}</span><span class="truncate">{{study.user.username}}<small class="role">{{admin?'管理员':'学生'}}</small></span><ChevronRight :size="16"/>
      </RouterLink>
    </aside>
    <div class="stage" :inert="drawer || undefined">
      <header class="bar">
        <button class="icon-btn mobile" ref="navToggle" aria-label="打开导航" @click="toggleDrawer(true)"><Menu :size="21"/></button>
        <button v-if="hidden" class="icon-btn wide" aria-label="展开侧栏" @click="hidden=false"><PanelLeft :size="19"/></button>
        <RouterLink v-if="route.name==='detail'" to="/history" class="trail">历史记录 <ChevronRight :size="15"/></RouterLink>
        <div v-if="onDesk" class="desk-tabs" role="group" aria-label="选择学习方式">
          <button v-for="mode in modes" :key="mode.id" :aria-pressed="study.mode===mode.id" @click="openMode(mode.id)">
            <component :is="mode.icon" :size="16"/>{{ mode.label }}
          </button>
        </div>
        <b v-else>{{route.name==='detail' ? '问答详情' : route.meta.title}}</b>
        <span v-if="route.name==='detail'" class="bar-meta"><BookOpenText :size="16"/>历史快照</span>
        <RouterLink aria-label="上传资料" v-if="onDesk" class="to-docs" to="/library?upload=1"><Upload :size="16"/><span>上传资料</span></RouterLink>
        <RouterLink v-if="route.name==='history'" class="to-docs" to="/library"><FileText :size="16"/>我的资料</RouterLink>
      </header>
      <main class="main-view">
        <RouterView v-slot="{Component}">
          <KeepAlive include="Documents,History"><component :is="Component" :key="route.name"/></KeepAlive>
        </RouterView>
      </main>
    </div>
    <div class="toast" v-if="study.message" role="status">{{study.message}}</div>
  </div>
</template>

<style scoped>
.starting {height:100dvh;display:grid;place-items:center;color:var(--muted)}
.workspace {height:100vh;height:100dvh;display:flex;overflow:hidden}
.admin-name {color:var(--accent);margin:12px 14px;font-weight:600}
.admin-name ~ .user-link {margin-top:auto}
.side {overflow-y:auto;display:flex;flex-direction:column;flex-shrink:0;width:242px;padding:0 16px 14px;background:var(--soft);border-right:1px solid var(--line)}
.hidden .side {display:none}
.stage {display:flex;flex:1;flex-direction:column;min-width:0}
.bar,.top {min-height:68px;display:flex;align-items:center;flex-shrink:0}
.top {justify-content:space-between;padding:0 1px 0 9px}
.top a {display:inline-flex}
.fresh {margin:14px 4px 18px;height:43px;font-size:15px;gap:10px}
nav,.recent {display:flex;flex-direction:column;gap:4px}
nav a,.recent a,.user-link {display:flex;align-items:center;border-radius:8px;gap:13px;flex-shrink:0;padding:10px 13px;color:#38444d}
nav a:hover,.recent a:hover,.user-link:hover {background:#e6eae9}
nav a.current,.recent a.router-link-active,.user-link.router-link-active {background:#e0e7ef;color:#243f6a;font-weight:600}
nav {flex:none}
.recent {border-top:1px solid #dce2e2;margin:22px 0 auto;padding:22px 0 12px;min-height:112px;overflow-y:auto}
.recent h2 {font-size:13px;color:var(--quiet);padding:0 13px 5px;font-weight:500}
.recent a,.recent p {font-size:14px;padding:8px 13px;color:#46545d}
.user-link {font-size:14px;gap:10px;padding:9px;margin-top:10px}
.user-link svg,.bar .to-docs,.bar-meta {margin-left:auto}
.portrait {display:grid;place-items:center;width:32px;aspect-ratio:1;flex-shrink:0;background:#dce5f1;color:#2f4e7b;font-weight:600;border-radius:50%;font-size:16px}
.bar {padding:0 32px;border-bottom:1px solid var(--line);gap:12px;background:var(--paper)}
.bar b {font-size:16px}
.bar-meta,.trail,.to-docs {color:var(--muted);font-size:14px;display:flex;align-items:center;gap:7px}
.to-docs {color:var(--accent);padding:8px;border-radius:8px}
.to-docs:hover {background:var(--tint)}
.main-view {flex:1;min-height:0;position:relative;isolation:isolate}
.toast {position:fixed;pointer-events:none;overflow-wrap:anywhere;left:50%;bottom:36px;transform:translateX(-50%);background:var(--ink);color:white;z-index:3000;padding:11px 20px;max-width:90%;width:max-content;text-align:center;border-radius:10px}
.mobile {display:none}
@media(max-width:850px){
 .mobile {display:inline-flex}
 .wide,.side,.hidden .side {display:none}
 .drawer .side {display:flex;position:fixed;inset:0 auto 0 0;z-index:2102;width:min(86vw,300px)}
 .shade {position:fixed;inset:0;z-index:2101;background:#17293c55}
 .bar,.top {min-height:58px}
 .bar {padding:0 14px 0 7px;gap:5px}
 .trail {gap:3px}
 .bar-meta {font-size:13px}
 .recent a,.to-docs {min-height:44px}
}
@media(max-width:390px){.bar-meta{display:none}}
</style>
