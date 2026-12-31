<script setup>
import {ref,nextTick} from 'vue'
import {useStudy} from './store.js'
import {api} from './api.js'
const study=useStudy(),sheet=ref(),draft=ref({}),folders=ref([]),error=ref(''),busy=ref(false)
const emit=defineEmits(['saved'])
async function open(item){
 draft.value={folderId:null,title:'',body:'',snapshot:'',...item}
 draft.value.title=draft.value.title.slice(0,200)
 error.value=''
 folders.value=[]
 await nextTick()
 sheet.value.showModal()
 if(item.kind==='STAR'){
  try{folders.value=await api('/study/folders')}catch(e){error.value=e.message}
 }
}
async function save(){
 if(busy.value)return
 busy.value=true
 try{
  await api('/study/entries',{method:'POST',body:draft.value})
  sheet.value.close()
  study.message=draft.value.kind==='STAR'?'已保存到我的收藏':'学习笔记已保存'
  emit('saved')
 }catch(e){error.value=e.message}
 finally{busy.value=false}
}
defineExpose({open})
</script>
<template>
<dialog class="study-sheet" ref="sheet" aria-labelledby="entry-title" @cancel="busy && $event.preventDefault()">
 <form @submit.prevent="save">
  <h2 id="entry-title">{{draft.id?'编辑':draft.kind==='NOTE'?'新建':'添加'}}{{draft.kind==='NOTE'?'笔记':'收藏'}}</h2>
  <label>标题<input v-model="draft.title" required maxlength="200" autofocus></label>
  <label v-if="draft.kind==='STAR'">收藏夹<select v-model="draft.folderId"><option :value="null">未分类</option><option v-for="f in folders" :value="f.id" :key="f.id">{{f.name}}</option></select></label>
  <label>正文<textarea v-model="draft.body" required maxlength="15000" rows="7"></textarea></label>
  <details v-if="draft.snapshot"><summary>随记录保存的原文</summary><p class="study-source">{{draft.snapshot}}</p></details>
  <small>保存独立副本，删除来源后仍可查看。</small>
  <p v-if="error" class="error" role="alert">{{error}}</p>
  <footer><button type="button" class="secondary" :disabled="busy" @click="sheet.close()">取消</button><button class="primary" :disabled="busy">{{busy?'保存中…':'保存'}}</button></footer>
 </form>
</dialog>
</template>
