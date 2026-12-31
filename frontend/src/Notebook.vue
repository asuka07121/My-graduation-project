<script setup>
import {ref,onMounted,computed} from 'vue'
import {useRoute} from 'vue-router'
import {api} from './api.js'
import EntryDialog from './EntryDialog.vue'
const stars=useRoute().name==='stars'
const folders=ref([]),folderId=ref(null),page=ref(1),q=ref(''),rows=ref([]),loading=ref(false)
const editor=ref(),error=ref(''),expanded=ref(null)
const folder=computed(()=>folders.value.find(f=>f.id===folderId.value))
let seq=0
async function load(n=1){
 const current=++seq
 loading.value=true
 error.value=''
 try{
  const [list,groups]=await Promise.all([
   api('/study/entries',{params:{kind:stars?'STAR':'NOTE',folderId:folderId.value,page:n,q:q.value}}),
   stars?api('/study/folders'):[]
  ])
  if(seq!==current)return
  folders.value=groups
  if(!list.length&&n>1)return load(n-1)
  page.value=n
  rows.value=list
 }catch(e){if(current===seq)error.value=e.message}
 finally{if(current===seq)loading.value=false}
}
async function change(path,body){
 try{
  await api('/study/'+path,{method:body?'POST':'DELETE',body})
  if(!body&&path.startsWith('folders/'))folderId.value=null
  await load(page.value)
 }catch(e){error.value=e.message}
}
function group(existing){
 const name=prompt(existing?'重命名收藏夹':'新建收藏夹',existing?.name||'')?.trim()
 if(name)change('folders',{id:existing?.id||0,name})
}
function remove(row){
 if(confirm('确认删除《'+row.title+'》？删除后无法恢复。'))change('entries/'+row.id)
}
function removeFolder(){
 if(confirm('删除收藏夹后，其中的收藏将移到未分类。确认删除？'))change('folders/'+folderId.value)
}
onMounted(()=>load())
</script>
<template>
<div class="scroll-page"><div class="study-page slim">
 <header><div><h1>{{stars?'我的收藏':'学习笔记'}}</h1><small>{{stars?'保存的问答与原文摘录':'记录思路，回看当时的依据'}}</small></div>
 <button class="primary" v-if="stars" @click="group()">新建收藏夹</button>
 <button class="primary" v-else @click="editor.open({kind:'NOTE'})">新建笔记</button></header>
 <form class="study-tools" @submit.prevent="load()">
  <select v-if="stars" v-model="folderId" aria-label="筛选收藏夹" @change="load()">
   <option :value="null">全部收藏</option><option :value="0">未分类</option>
   <option v-for="f in folders" :key="f.id" :value="f.id">{{f.name}}</option>
  </select>
  <input type="search" v-model="q" maxlength="200" placeholder="搜索标题、正文或原文" aria-label="搜索内容" @search="load()"><button class="secondary">搜索</button>
 </form>
 <div v-if="folder" class="study-actions"><button class="text-link" @click="group(folder)">重命名</button><button class="text-link danger" @click="removeFolder">删除收藏夹</button></div>
 <p v-if="error" class="error" role="alert">{{error}} <button class="text-link" @click="load()">刷新</button></p>
 <p v-if="loading" class="status-line" role="status">正在加载…</p>
 <div v-else-if="!rows.length&&!error" class="study-empty"><h2>{{q?'未找到匹配内容':stars?'还没有收藏':'还没有笔记'}}</h2>
  <RouterLink class="text-link" to="/">{{stars?'去问答页收藏回答或片段':'从回答保存笔记'}}</RouterLink></div>
 <article v-for="item in rows.slice(0,20)" :key="item.id" class="study-row">
  <small>{{item.updatedAt.slice(0,16)}} {{stars?' · '+(folders.find(f=>f.id===item.folderId)?.name||'未分类'):''}}</small>
  <h2><button class="item-title" :aria-expanded="expanded===item.id" @click="expanded=expanded===item.id?null:item.id">{{item.title}}</button></h2>
  <p class="reading-text" :class="{preview:expanded!==item.id}">{{item.body}}</p>
  <p class="study-source" v-if="item.snapshot&&expanded===item.id">{{item.snapshot}}</p>
  <div class="study-actions">
   <button class="text-link" @click="expanded=expanded===item.id?null:item.id">{{expanded===item.id?'收起':'展开查看'}}</button>
   <button class="text-link" @click="editor.open(item)">{{stars?'编辑 / 移动':'编辑'}}</button>
   <button v-if="stars" class="text-link" @click="editor.open({...item,id:0,kind:'NOTE',folderId:null})">保存为笔记</button>
   <button class="text-link danger" @click="remove(item)">删除</button>
  </div>
 </article>
 <div class="study-pages" v-if="page>1||rows.length>20">
  <button class="secondary" :disabled="page===1" @click="load(page-1)">上一页</button>第 {{page}} 页
  <button class="secondary" :disabled="rows.length<=20" @click="load(page+1)">下一页</button>
 </div>
 <EntryDialog ref="editor" @saved="load()"/>
</div></div>
</template>
<style scoped>
.item-title {text-align:left;overflow-wrap:anywhere;margin-top:8px}
.preview {display:-webkit-box;-webkit-box-orient:vertical;-webkit-line-clamp:2;overflow:hidden;color:var(--muted)}
</style>
