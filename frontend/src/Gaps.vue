<script setup>
import {ref,onMounted} from 'vue'
import {api} from './api'
import {useStudy,canQuery} from './store'
const study=useStudy()
const states={OPEN:'待处理',WORKING:'处理中',VERIFIED:'待核对',DONE:'已解决',DISMISSED:'已忽略'}
const filter=ref(''),list=ref([]),busy=ref(''),error=ref(''),page=ref(1),selection=ref({})
const course=c=>study.courses.find(v=>v.code===c)?.name||c
const docs=g=>study.documents.filter(d=>d.shared&&d.courseCode===g.course&&canQuery(d))
async function load(n=1){
 const rows=await api('/admin/gaps',{params:{state:filter.value,page:n}})
 if(!rows.length&&n>1)return load(n-1)
 page.value=n
 list.value=rows.map(g=>({...g,proof:g.verification?JSON.parse(g.verification):null}))
}
async function run(label,fn){
 if(busy.value)return
 busy.value=label
 error.value=''
 try{await fn()}catch(e){error.value=e.message}finally{busy.value=''}
}
function refresh(n=1){return run('正在读取',async()=>{await Promise.all([study.loadDocs(),load(n)])})}
function update(g,state){
 const verify=state==='verify'
 run(verify?'正在检索公共资料并核对原文':'正在更新',async()=>{
   await api('/admin/gaps/'+g.id+(verify?'/verify':''),{method:verify?'POST':'PATCH',
     body:{state,revision:g.revision,documentId:selection.value[g.id]}})
   if(filter.value)filter.value=''
   await load()
 })
}
onMounted(()=>refresh())
</script>
<template>
<div class="scroll-page"><div class="study-page">
<header><div><h1>待补充知识</h1><small>汇总公共资料中缺少依据的问题和学生主动提交的知识点。</small></div>
<RouterLink class="secondary" to="/admin/library?upload=1">上传公共资料</RouterLink></header>
<div class="study-tools">
 <select v-model="filter" aria-label="处理状态" :disabled="!!busy" @change="refresh()"><option value="">全部状态</option><option v-for="(s,k) in states" :key="k" :value="k">{{s}}</option></select>
 <button class="secondary" @click="refresh(page)" :disabled="!!busy">刷新</button>
</div>
<p role="alert" v-if="error||study.loadError" class="error">{{error||study.loadError}}</p>
<p v-if="busy" role="status" class="status-line">{{busy}}…</p>
<p v-else-if="!list.length&&!error" class="study-empty">没有符合条件的知识点</p>
<article v-for="g in list.slice(0,20)" :key="g.id" class="study-row">
 <small>{{course(g.course)}} · 出现 {{g.amount}} 次 · {{g.updatedAt.slice(0,16)}}　<strong>{{states[g.state]}}</strong></small>
 <h3>{{g.label}}</h3>
 <div v-if="g.proof">
  <p>{{g.proof.result.answer}}</p>
  <blockquote class="study-source" v-for="c in g.proof.result.citations" :key="c.number">[{{c.number}}] {{g.proof.document}} · 第 {{c.pageNumber}} 页<br>{{c.content}}</blockquote>
 </div>
 <p v-if="g.state==='WORKING'"><small>选择同科目已就绪的公共资料验证。问题与检索片段将发送至 DeepSeek，可能产生费用。</small></p>
 <div class="study-tools">
  <button v-if="g.state==='OPEN'" class="primary" :disabled="!!busy" @click="update(g,'WORKING')">开始处理</button>
  <template v-if="g.state==='WORKING'">
   <select v-if="docs(g).length" v-model="selection[g.id]" aria-label="验证资料" :disabled="!!busy">
   <option disabled :value="undefined">选择验证资料</option><option v-for="d in docs(g)" :key="d.id" :value="d.id">{{d.originalName}}</option></select>
   <button v-if="docs(g).length" class="primary" :disabled="!!busy||!selection[g.id]" @click="update(g,'verify')">重新检索验证</button>
   <RouterLink class="text-link" to="/admin/library?upload=1">补充资料</RouterLink>
  </template>
  <template v-if="g.state==='VERIFIED'">
   <button class="primary" :disabled="!!busy" @click="update(g,'DONE')">已核对，标记解决</button>
   <button class="text-link" :disabled="!!busy" @click="update(g,'WORKING')">继续补充</button>
  </template>
  <button v-if="['OPEN','WORKING'].includes(g.state)" class="text-link" :disabled="!!busy" @click="update(g,'DISMISSED')">忽略</button>
  <button v-if="['DONE','DISMISSED'].includes(g.state)" class="text-link" :disabled="!!busy" @click="update(g,'OPEN')">重新打开</button>
 </div>
</article>
<div class="study-pages" v-if="page>1||list.length>20"><button class="secondary" :disabled="page===1||!!busy" @click="refresh(page-1)">上一页</button>第 {{page}} 页<button class="secondary" :disabled="list.length<=20||!!busy" @click="refresh(page+1)">下一页</button></div>
</div></div>
</template>
