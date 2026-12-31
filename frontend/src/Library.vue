<script setup>
import PdfMark from './PdfMark.vue'
import { computed, nextTick, onBeforeUnmount, reactive, ref, shallowRef, watch } from 'vue'
import {
  Check, ChevronDown, ChevronLeft, ChevronRight, CircleAlert, CloudUpload, FileText,
  LoaderCircle, MessageSquareText, RefreshCw, Search, Trash2, Upload, X
} from 'lucide-vue-next'
import { api } from './api.js'
import { canQuery } from './store.js'

const props = defineProps({
  admin:Boolean, shared:Boolean,
  documents: { type: Array, default: () => [] },
  courses: { type: Array, default: () => [] },
  loading: Boolean,
  inUseIds: {type:Array, default:()=>[]},
  loadError: String,
  uploadOnOpen: Boolean,
  uploadCourse: String
})
const path=props.admin?'/admin/documents':'/documents'
const readonly=props.shared && !props.admin
const emit = defineEmits(['refresh', 'uploaded', 'ask', 'search', 'opened-upload', 'notify', 'busy', 'changed', 'removed'])
const filter = ref('')
const query = ref('')
const container = ref(null)
const visible = computed(() => props.documents.filter(d =>
  (!filter.value || d.courseCode === filter.value) &&
  d.originalName.toLowerCase().includes(query.value.trim().toLowerCase())))
const courseName = code => props.courses.find(course => course.code === code)?.name || code
const fileSize = bytes => bytes < 1024 ** 2
  ? Math.ceil(bytes / 1024) + ' KB'
  : (bytes / 1024 ** 2).toFixed(1) + ' MB'
let disposed = false
onBeforeUnmount(() => { disposed = true })

// 列表状态以服务端统计为准。本地只跟踪进行中的操作和最近一次失败。
const builds = reactive(new Map())
const deleteDialog = ref(null)
const deleteTarget = ref(null)
const deleting = ref(false)
const deleteError = ref('')
const uploadButton = ref(null)
const busy = doc => builds.get(doc.id)?.busy || (deleting.value && deleteTarget.value?.id === doc.id)
const inUse = doc => busy(doc) || props.inUseIds.includes(doc.id)
function nextStep(doc) {
  if (doc.status === 'PROCESSING' || (doc.status === 'FAILED' && doc.chunkCount > 0)) return 'embeddings'
  return 'chunks'
}
function confirmDelete(doc) {
  if (inUse(doc)) return
  deleteTarget.value = doc
  deleteError.value = ''
  deleteDialog.value.showModal()
}
async function remove() {
  const doc = deleteTarget.value
  if (!doc || disposed || inUse(doc)) return
  const index = visible.value.findIndex(row => row.id === doc.id)
  deleting.value = true
  emit('busy', doc.id, true)
  deleteError.value = ''
  let missing = false
  try {
    await api(path+'/' + doc.id, { method: 'DELETE' })
  } catch (error) {
    if (disposed || error.cancelled) return
    if (error.status !== 404) {
      deleteError.value = error.status === 409 ? '资料正在处理，请稍后重试。' : error.message
      emit('refresh')
      return
    }
    missing = true
  } finally {
    deleting.value = false
    if (!disposed) emit('busy', doc.id, false)
  }
  if (disposed) return
  builds.delete(doc.id)
  deleteDialog.value.close()
  emit('removed', doc.id)
  emit('notify', missing ? '资料已不存在，已更新列表。' : '资料已删除，历史问答和引用已保留。')
  emit('refresh')
  // 原按钮已随文件行移除，焦点落回相邻资料或上传按钮。
  await nextTick()
  const files = container.value?.querySelectorAll('.file')
  if (files) (files[index] || files[index - 1] || uploadButton.value)?.focus({ preventScroll: true })
}

watch(() => props.documents, documents => {
  for (const [id, job] of builds) {
    const doc = documents.find(item => item.id === id)
    if (!job.busy && (!doc || doc.status === 'READY')) builds.delete(id)
  }
})
const rebuildTarget = ref(null)
const rebuildDialog = ref(null)
function confirmRebuild(doc) {
  rebuildTarget.value = doc
  rebuildDialog.value.showModal()
}

async function build(doc, step = 'chunks') {
  if (disposed || inUse(doc)) return
  const job = reactive({ busy: true, step, error: '' })
  builds.set(doc.id, job)
  emit('busy', doc.id, true)
  const post = part => api(path+'/' + doc.id + '/' + part, { method: 'POST' })
  try {
    if (step === 'chunks') {
      const result = await post('chunks')
      if (disposed) return
      emit('changed', doc.id, { status: 'PROCESSING', chunkCount: result.chunkCount, embeddingCount: 0 })
      job.step = 'embeddings'
    }
    const result = await post('embeddings')
    if (disposed) return
    emit('changed', doc.id, { status: 'READY', chunkCount: result.embeddingCount, embeddingCount: result.embeddingCount })
    emit('notify', doc.originalName + ' 已建好索引，可以开始提问')
  } catch (error) {
    if (disposed || error.cancelled) return
    if (error.status === 422) job.error = '未能提取文字，请检查 PDF 是否为扫描件或已加密。'
    else if (error.status === 502) job.error = '向量生成失败，请检查本机 Ollama 和 BGE-M3。'
    else if (error.status === 409) {
      job.error = '资料片段已变化，请重新生成索引。'
    } else job.error = error.message || '索引生成失败，请稍后重试。'
  } finally {
    job.busy = false
    if (!disposed) {
      emit('busy', doc.id, false)
      if (!job.error) builds.delete(doc.id)
      emit('refresh')
    }
  }
}

const uploadDialog = ref(null)
const fileInput = ref(null)
const selectedFile = shallowRef(null)
const course = ref('')
const dragging = ref(false)
const uploading = ref(false)
const uploadError = ref('')
function openUpload() {
  emit('refresh')
  const preferred = props.uploadCourse || filter.value
  course.value = props.courses.some(c=>c.enabled && c.code===preferred) ? preferred : ''
  selectedFile.value = null
  fileInput.value.value = ''
  uploadError.value = ''
  dragging.value = false
  uploadDialog.value.showModal()
}
watch(() => props.uploadOnOpen, async requested => {
  if (!requested) return
  await nextTick()
  if (disposed) return
  openUpload()
  emit('opened-upload')
}, { immediate: true })

function selectFile(files) {
  if (uploading.value || !files?.length) return
  const file = files[0]
  uploadError.value = ''
  if (files.length !== 1) uploadError.value = '每次只能上传一份 PDF。'
  else if (!/\.pdf$/i.test(file.name) || !file.size) uploadError.value = '请选择非空的 PDF 文件。'
  else if (file.size > 20 * 1024 ** 2) uploadError.value = '文件超过 20 MB，请压缩或拆分后上传。'
  selectedFile.value = uploadError.value ? null : file
  fileInput.value.value = ''
}

async function upload() {
  if (uploading.value || !selectedFile.value || !course.value) return
  uploading.value = true
  uploadError.value = ''
  try {
    const form = new FormData()
    form.append('courseCode', course.value)
    form.append('file', selectedFile.value)
    const doc = await api(path+'/upload', { method: 'POST', body: form })
    if (disposed) return
    uploadDialog.value.close()
    selectedFile.value = null
    query.value = ''
    filter.value = ''
    emit('uploaded', doc)
    container.value.scrollTop = 0
    build(doc)
  } catch (error) {
    uploadError.value = error.status === 413 ? '文件超过 20 MB，请拆分后重试。'
      : error.status === 400 ? '请检查科目和文件格式，选择有效的 PDF。'
        : error.message || '上传失败，请稍后重试。'
  } finally {
    uploading.value = false
  }
}

const reader = ref(null)
const previewDoc = ref(null)
const mode = ref('pages')
const pageIndex = ref(0)
const pages = shallowRef([])
const chunks = shallowRef(null)
const reading = ref(false)
const readError = ref('')
const readingArea = ref(null)
const page = computed(() => pages.value[pageIndex.value])
const pageChunks = computed(() => chunks.value?.filter(c => c.pageNumber === page.value?.pageNumber) ?? [])
let previewRequest = 0

function preview(doc) {
  previewDoc.value = doc
  pages.value = []
  chunks.value = null
  pageIndex.value = 0
  mode.value = 'pages'
  reader.value.showModal()
  read('pages')
}
async function read(part) {
  mode.value = part
  const request = ++previewRequest
  readError.value = ''
  reading.value = false
  const list = part === 'pages' ? pages : chunks
  if (part === 'pages' ? list.value.length : list.value !== null) return
  reading.value = true
  try {
    const rows = await api(path+'/' + previewDoc.value.id + '/' + part)
    if (request === previewRequest) list.value = rows
  } catch (error) {
    if (request === previewRequest) {
      readError.value = error.status === 422 ? '暂时无法读取这份 PDF，请检查文件是否完好或已加密。'
        : error.message || '读取失败，请稍后重试。'
    }
  } finally {
    if (request === previewRequest) reading.value = false
  }
}
watch([pageIndex, mode], () => {
  if (readingArea.value) readingArea.value.scrollTop = 0
})
function closeReader() {
  previewRequest++
  pages.value = []
  chunks.value = null
  previewDoc.value = null
}
</script>

<template>
  <div ref="container" class="library scroll-page">
    <div class="library-inner content-width">
      <header class="library-head">
        <h1 class="page-title">{{shared?'公共知识库':'我的资料'}} <span v-if="documents.length">{{ documents.length }}</span></h1>
        <button v-if="!readonly" ref="uploadButton" class="primary" @click="openUpload"><Upload :size="17" />上传资料</button>
      </header>
      <p v-if="shared" class="sharing">{{admin?'上传内容面向所有学生，请只使用有权共享的资料。':'管理员提供的学习资料，可用于提问、检索和智能练习。'}}</p>
      <div class="filters">
        <label class="filter-box">
          <Search :size="17" aria-hidden="true" />
          <input v-model="query" type="search" aria-label="搜索资料名称" placeholder="搜索资料名称">
        </label>
        <label class="filter-box select-course">
          <select v-model="filter" aria-label="按科目筛选">
            <option value="">全部科目</option>
            <option v-for="c in courses" :key="c.code" :value="c.code">{{ c.name }}</option>
          </select>
          <ChevronDown :size="15" aria-hidden="true" />
        </label>
      </div>

      <div v-if="loadError" class="feedback" role="alert">
        <CircleAlert :size="18" />{{ loadError }}
        <button class="link" @click="emit('refresh')">重新加载</button>
      </div>
      <div v-if="loading && !documents.length" class="blank" role="status">正在读取资料…</div>
      <div v-else-if="!loadError && !documents.length" class="blank">
        <FileText :size="39" :stroke-width="1.45" />
        <h2>{{readonly?'暂无公共资料':'添加第一份学习资料'}}</h2>
        <p v-if="!readonly">上传带有文字的 PDF，就可以在原文中检索知识点、提问和核对引用。</p>
        <button v-if="!readonly" class="secondary" @click="openUpload">选择 PDF</button>
      </div>
      <div v-else-if="documents.length && !visible.length" class="blank">
        <h2>没有匹配的资料</h2>
        <button class="link" @click="filter = ''; query = ''">清除筛选</button>
      </div>
      <ul v-else class="documents">
        <li v-for="doc in visible" :key="doc.id">
          <div class="doc-row">
            <button class="file" :title="'预览 ' + doc.originalName" @click="preview(doc)">
              <span class="file-icon"><PdfMark/></span>
              <span class="file-meta">
                <strong>{{ doc.originalName }}</strong>
                <span>{{ courseName(doc.courseCode) }} · {{ fileSize(doc.fileSize) }}
                  <span v-if="doc.createdAt"> · {{ doc.createdAt.slice(0,10) }}</span>
                </span>
              </span>
            </button>
            <div class="row-actions">
              <button @click="preview(doc)">预览</button>
              <button v-if="!admin" :disabled="busy(doc) || !canQuery(doc)" @click="emit('search',doc.id)">
                <Search :size="15" />检索
              </button>
              <button v-if="!admin" class="ask" :disabled="busy(doc) || !canQuery(doc)" @click="emit('ask',doc.id)">
                <MessageSquareText :size="15" />提问
              </button>
              <button v-if="!readonly && canQuery(doc)" class="reindex" :disabled="inUse(doc)" :aria-label="'重新建库 ' + doc.originalName"
                      title="重新建库" @click="confirmRebuild(doc)">
                <RefreshCw :size="15" /><span>重新建库</span>
              </button>
              <button v-if="!readonly" class="delete-doc" :aria-label="'删除资料 ' + doc.originalName"
                      :disabled="inUse(doc)" :title="inUse(doc) ? '资料正在使用，请稍后再删除' : '删除资料'"
                      @click="confirmDelete(doc)">
                <Trash2 :size="16" />
              </button>
            </div>
          </div>
          <div class="stage" role="status">
            <template v-if="readonly && !canQuery(doc)">等待管理员完成建库</template>
            <template v-else-if="builds.get(doc.id)?.busy">
              <LoaderCircle class="spin" :size="15" />
              {{ builds.get(doc.id).step === 'chunks' ? '正在提取文字并切分…' : '正在生成向量，请保持页面打开…' }}
            </template>
            <template v-else-if="builds.get(doc.id)?.error || doc.status === 'FAILED'">
              <CircleAlert class="error-text" :size="15" />
              <span class="error-text">{{ builds.get(doc.id)?.error || '建库失败，请重试。' }}</span>
              <button class="link" :disabled="inUse(doc)" @click="build(doc, nextStep(doc))">重试</button>
            </template>
            <template v-else-if="doc.status === 'READY'">
              <Check :size="15" />已就绪
              <span v-if="doc.embeddingCount">· 已为 {{ doc.embeddingCount }} 个片段生成向量</span>
            </template>
            <template v-else-if="doc.status === 'PROCESSING'">
              已切分 {{ doc.chunkCount }} 个片段，等待向量
              <button class="link" :disabled="inUse(doc)" @click="build(doc, 'embeddings')">继续建库</button>
            </template>
            <template v-else>
              已上传
              <button v-if="!canQuery(doc)" class="link" :disabled="inUse(doc)" @click="build(doc)">开始建库</button>
            </template>
          </div>
        </li>
      </ul>
    </div>

    <dialog ref="uploadDialog" aria-labelledby="upload-title" @cancel="uploading && $event.preventDefault()">
      <form @submit.prevent="upload">
        <header class="dialog-head">
          <h2 id="upload-title">{{admin?'上传公共资料':'上传资料'}}</h2>
          <button type="button" class="icon-btn" aria-label="关闭上传" :disabled="uploading" @click="uploadDialog.close()"><X :size="19" /></button>
        </header>
        <label class="course-field">所属科目
          <select v-model="course" autofocus required :disabled="uploading">
            <option disabled value="">请选择科目</option>
            <option v-for="c in courses.filter(item=>item.enabled)" :key="c.code" :value="c.code">{{ c.name }}</option>
          </select>
        </label>
        <div v-if="!courses.some(c=>c.enabled) && !loading" class="feedback">
          暂无可用科目 <button class="link" type="button" @click="emit('refresh')">重试</button>
        </div>
        <input ref="fileInput" aria-label="选择 PDF 文件" hidden type="file" accept=".pdf,application/pdf" @change="selectFile($event.target.files)">
        <button type="button" class="drop" :class="{dragging}" :disabled="uploading"
                @dragover.prevent="dragging = true" @dragleave="dragging = false"
                @drop.prevent="dragging = false; selectFile($event.dataTransfer.files)" @click="fileInput.click()">
          <CloudUpload :size="27" :stroke-width="1.6" />
          <strong>{{ selectedFile ? selectedFile.name : '选择 PDF 或拖到这里' }}</strong>
          <span>{{ selectedFile ? fileSize(selectedFile.size) + ' · 点击更换文件' : '单份文件不超过 20 MB' }}</span>
        </button>
        <p>{{admin?'所有学生都可查看此资料。':'仅保存到个人知识库。'}}上传后自动提取文字并建库，暂不支持纯扫描件。</p>
        <p v-if="uploadError" class="error-text" role="alert">{{ uploadError }}</p>
        <footer>
          <button type="button" class="secondary" :disabled="uploading" @click="uploadDialog.close()">取消</button>
          <button class="primary" :disabled="!selectedFile || !course || uploading" type="submit">
            {{ uploading ? '正在上传…' : '上传并建库' }}
          </button>
        </footer>
      </form>
    </dialog>

    <dialog ref="deleteDialog" aria-labelledby="delete-title" aria-describedby="delete-details"
            @cancel="deleting && $event.preventDefault()">
      <header class="dialog-head">
        <h2 id="delete-title">删除这份资料？</h2>
        <button class="icon-btn" aria-label="关闭删除确认" :disabled="deleting" @click="deleteDialog.close()"><X :size="19" /></button>
      </header>
      <p id="delete-details">《{{ deleteTarget?.originalName }}》的 PDF 文件、切分片段和向量将永久删除。历史问答和当时引用的原文会保留，收藏、笔记、练习与错题也会保留。</p>
      <p v-if="deleteError" class="error-text" role="alert">{{ deleteError }}</p>
      <footer>
        <button autofocus class="secondary" :disabled="deleting" @click="deleteDialog.close()">取消</button>
        <button class="primary danger" :disabled="deleting" @click="remove">
          {{ deleting ? '正在删除…' : '确认删除' }}
        </button>
      </footer>
    </dialog>

    <dialog ref="rebuildDialog" aria-labelledby="rebuild-title">
      <header class="dialog-head">
        <h2 id="rebuild-title">重新建库</h2>
        <button class="icon-btn" aria-label="关闭" @click="rebuildDialog.close()"><X :size="19" /></button>
      </header>
      <p>将重新切分《{{ rebuildTarget?.originalName }}》并替换索引。完成前可能无法检索，已保存的历史引用会保留。</p>
      <footer>
        <button autofocus class="secondary" @click="rebuildDialog.close()">取消</button>
        <button class="primary" @click="rebuildDialog.close(); build(rebuildTarget)">确认重建</button>
      </footer>
    </dialog>

    <dialog ref="reader" class="reader" aria-labelledby="reader-title" @close="closeReader">
      <header class="dialog-head">
        <h2 id="reader-title">{{ previewDoc?.originalName }}</h2>
        <button autofocus class="icon-btn" aria-label="关闭预览" @click="reader.close()"><X :size="19" /></button>
      </header>
      <div class="toolbar">
        <div class="tabs">
          <button :aria-pressed="mode === 'pages'" @click="read('pages')">原文</button>
          <button :aria-pressed="mode === 'chunks'" :disabled="!pages.length" @click="read('chunks')">切分片段</button>
        </div>
        <div v-if="page" class="pager">
          <button class="icon-btn" aria-label="上一页" :disabled="pageIndex < 1" @click="pageIndex--"><ChevronLeft :size="17" /></button>
          <select v-model="pageIndex" aria-label="选择页码">
            <option v-for="(p, i) in pages" :key="p.pageNumber" :value="i">第 {{ p.pageNumber }} 页</option>
          </select>
          <span> / {{ pages.length }}</span>
          <button class="icon-btn" aria-label="下一页" :disabled="pageIndex >= pages.length-1" @click="pageIndex++"><ChevronRight :size="17" /></button>
        </div>
      </div>
      <section ref="readingArea" class="reading-area" tabindex="0" aria-label="资料正文">
        <div v-if="reading" class="blank" role="status">正在读取内容…</div>
        <div v-else-if="readError" class="feedback" role="alert">
          {{ readError }} <button class="link" @click="read(mode)">重试</button>
        </div>
        <p v-else-if="mode === 'pages' && page?.text" class="original">{{ page.text }}</p>
        <template v-else-if="mode === 'chunks' && pageChunks.length">
          <article v-for="chunk in pageChunks" :key="chunk.chunkNumber">
            <h3>片段 {{ chunk.chunkNumber }}</h3>
            <p>{{ chunk.text }}</p>
          </article>
        </template>
        <p v-else class="blank">这一页没有可提取的文字。</p>
      </section>
    </dialog>
  </div>
</template>

<style scoped>
.sharing{color:var(--muted);font-size:14px;line-height:1.65;margin:0 0 16px}
.library { background:var(--paper) }
.library-inner { max-width:1060px }
.library-head, .filters, .doc-row, .dialog-head, .toolbar, footer {
  display:flex;
  align-items:center;
  justify-content:space-between;
  gap:16px;
}
.library-head h1 span { color:var(--quiet); font-size:16px; font-weight:500; margin-left:6px }
.filters { margin:26px 0 18px; gap:10px; justify-content:flex-start }
.filter-box, .course-field select {
  display:flex;
  align-items:center;
  position:relative;
  gap:10px;
  min-width:0;
  font-size:14px;
  color:var(--ink);
  border-radius:9px;
  border:1px solid #d9dfe2;
  background:white;
}
.filter-box:first-child { flex:1; max-width:345px; padding:0 12px }
.filter-box svg { color:var(--muted) }
.filter-box:focus-within { border-color:var(--accent) }
.filter-box input, .filter-box select {
  width:100%;
  border:none;
  background:none;
  min-height:39px;
  padding:0;
  font:inherit;
}
.select-course { flex-shrink:0 }
.select-course select { padding:0 35px 0 13px; appearance:none; cursor:pointer }
.select-course svg { position:absolute; right:11px; pointer-events:none }
.documents { list-style:none; margin:0; padding:0; border-top:1px solid var(--line) }
.documents li { border-bottom:1px solid var(--line); padding:19px 0 }
.file { display:flex; align-items:center; gap:14px; min-width:0 }
.file-icon {
  flex-shrink:0;
  width:44px;
  height:52px;
  color:var(--accent);
  background:var(--tint);
  display:grid;
  place-items:center;
  border-radius:6px;
}
.file-meta { min-width:0; text-align:left; font-size:13px; color:var(--muted) }
.file-meta strong { display:block; font-size:16px; color:var(--ink); overflow-wrap:anywhere; margin-bottom:3px }
.file:hover strong { color:var(--accent); text-decoration:underline; text-underline-offset:4px }
.row-actions, .stage, .feedback, .pager, .tabs { display:flex; align-items:center; gap:6px }
.row-actions { flex-shrink:0 }
.row-actions button, .tabs button {
  display:inline-flex;
  align-items:center;
  justify-content:center;
  gap:6px;
  padding:0 10px;
  min-height:35px;
  color:var(--muted);
  border-radius:7px;
  font-size:14px;
}
.row-actions .ask, .tabs button[aria-pressed="true"] { background:var(--tint); color:var(--accent); font-weight:600 }
.row-actions button:enabled:hover, .tabs button:enabled:hover { background:#e0e8f1; color:var(--accent) }
.row-actions .delete-doc { width:40px; margin-left:2px }
.row-actions .delete-doc:enabled:hover { background:#fcf0ed; color:var(--warn) }
.danger { background:var(--warn) }
.danger:enabled:hover { background:#842c1e }
#delete-details + .error-text { margin-top:12px }
.stage { flex-wrap:wrap; padding:9px 0 0 58px; font-size:13px; color:var(--accent) }
.feedback { padding:14px 0; flex-wrap:wrap }
.link { color:var(--accent); font-weight:600; text-decoration:underline; text-underline-offset:4px }
.error-text, .feedback { color:var(--warn) }
.blank {
  display:flex;
  flex-direction:column;
  align-items:center;
  text-align:center;
  gap:12px;
  padding:clamp(45px,11vh,126px) 10px 30px;
  color:var(--muted);
}
.blank svg { color:var(--accent) }
.blank h2 { color:var(--ink); font-size:19px }
.blank p { font-size:14px; max-width:23em; line-height:1.85 }
.blank .secondary { margin-top:8px }

dialog {
  padding:24px;
  color:var(--ink);
  width:min(440px,calc(100% - 28px));
  max-height:calc(100dvh - 44px);
  border:0;
  border-radius:16px;
  background:#fff;
  box-shadow:0 20px 65px #0c182c29;
  overscroll-behavior:contain;
  overflow-wrap:anywhere;
}
dialog::backdrop { background:#19233761 }
.dialog-head { margin-bottom:18px }
.dialog-head h2 { font-size:19px; line-height:1.4 }
dialog p { font-size:14px; color:var(--muted); line-height:1.8 }
.course-field { display:block; font-size:14px }
.course-field select { margin-top:7px; width:100%; padding:0 11px; height:43px }
.drop {
  width:100%;
  margin:18px 0 12px;
  padding:26px 10px;
  border:1px dashed #a7b9d5;
  color:var(--accent);
  background:#f6f9fd;
  display:flex;
  flex-direction:column;
  align-items:center;
  gap:8px;
  border-radius:10px;
  text-align:center;
}
.drop > * { pointer-events:none; max-width:100% }
.drop:hover, .drop.dragging { background:var(--tint); border-color:var(--accent) }
.drop span { font-size:13px; color:var(--muted) }
footer { margin-top:24px; justify-content:flex-end; gap:10px }
.reader[open] { display:flex; flex-direction:column; width:min(790px,calc(100% - 28px)); height:85dvh; padding:0 }
.reader .dialog-head { padding:18px 24px 0; margin-bottom:12px }
.reader h2 { font-size:17px; max-height:4.2em; overflow:auto }
.toolbar { padding:0 24px 12px; gap:8px; flex-wrap:wrap; border-bottom:1px solid var(--line) }
.pager { gap:3px; font-size:14px; color:var(--muted) }
.pager select { border:none; background:transparent; color:var(--ink); cursor:pointer; padding:5px 0 }
.reading-area { padding:22px clamp(20px,4vw,50px) 40px; flex:1; overflow-y:auto; overscroll-behavior:contain }
.reading-area:focus-visible { outline-offset:-3px }
.reading-area p { font-size:16px; line-height:2; color:var(--ink) }
.original { white-space:pre-wrap }
.reading-area h3 { margin-bottom:8px; font-size:14px; color:var(--accent) }
.reading-area article + article { margin-top:22px; padding-top:22px; border-top:1px solid var(--line) }

@media (max-width:1100px) and (min-width:741px) {
  .row-actions .reindex span { display:none }
}
@media (max-width:880px) {
  .doc-row { flex-direction:column; align-items:stretch; gap:10px }
  .row-actions { margin-left:48px }
  .row-actions button { min-height:44px }
}
@media (max-width:740px) {
  .library-head h1 { font-size:23px }
  .filters { margin:21px 0 12px }
  .filter-box input, .filter-box select, .course-field select { font-size:16px; min-height:44px }
  .select-course { max-width:46% }
  .select-course select { padding-left:9px; padding-right:24px }
  .select-course svg { right:6px }
  .documents li { padding:16px 0 10px }
  .file { gap:11px }
  .file-meta { font-size:12px }
  .file-meta strong { font-size:15px }
  .row-actions { margin-left:0; gap:0; justify-content:space-between }
  .row-actions button { padding:0 8px }
  .row-actions .delete-doc, .row-actions .reindex { min-width:44px; margin:0 }
  .stage { padding:6px 0 }
  .link, .tabs button, .pager select { min-height:44px }
  dialog { padding:18px }
  .reader[open] { height:100dvh; max-height:100dvh; width:100%; max-width:100%; border-radius:0 }
  .reader .dialog-head { padding:12px 14px 0 }
  .toolbar { padding:0 12px 9px }
}
@media (max-width:410px) {
  .toolbar { gap:0 }
  .tabs button { padding:0 6px }
  .tabs { gap:2px }
  .pager button { width:31px }
  .pager span, .row-actions .reindex span { display:none }
  .row-actions button { padding:0 5px; gap:3px }
}
</style>
