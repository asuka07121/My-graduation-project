<script setup>
import {useRoute,useRouter} from 'vue-router'
import {useStudy} from './store.js'
import Library from './Library.vue'

const route=useRoute()
const router=useRouter()
const study=useStudy()
function start(id,mode) {
  if(study.running) {
    study.message = '当前问题还在处理中，请稍后再试。'
    return
  }
  study.resetQuestion(mode,id)
  router.push('/')
}
function uploaded(doc) {
  study.documents = [doc,...study.documents.filter(d=>d.id!==doc.id)]
  if(!study.running) study.selectedId = doc.id
}
</script>
<template>
  <Library :documents="study.documents" :courses="study.courses" :loading="study.loading"
    :load-error="study.loadError" :upload-on-open="route.query.upload==='1'"
    @refresh="study.loadDocs()" @uploaded="uploaded" @ask="id=>start(id,'RAG')" @search="id=>start(id,'SEARCH')"
    @opened-upload="router.replace('/library')" @notify="text=>study.message=text"/>
</template>
