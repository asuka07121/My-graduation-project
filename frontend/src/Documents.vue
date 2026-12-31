<script setup>
import {onActivated, onDeactivated} from 'vue'
import {useRoute,useRouter} from 'vue-router'
import {useStudy} from './store.js'
import Library from './Library.vue'

const route=useRoute()
const router=useRouter()
const study=useStudy()
const admin=study.user.role==='ADMIN'
const shared=admin || route.name==='shared'
function refresh() {
  if (!study.loading) study.loadDocs()
}
onActivated(() => {
  refresh()
  window.addEventListener('focus', refresh)
})
onDeactivated(() => window.removeEventListener('focus', refresh))

function start(id,mode) {
  if(study.spaces[mode].running) {
    study.message = '当前问题还在处理中，请稍后再试。'
    return
  }
  study.resetQuestion(mode,id)
  router.push(mode==='SEARCH'?'/search':'/')
}
function uploaded(doc) {
  study.setDocuments([doc,...study.documents.filter(d=>d.id!==doc.id)])
  for (const space of [study.spaces.RAG,study.spaces.SEARCH]) {
    if(!space.running && !space.draft && !space.result) space.selectedId = doc.id
  }
}
function busy(id, value) {
  if (value) study.documentBusy[id] = true
  else delete study.documentBusy[id]
}
function changed(id, fields) {
  study.setDocuments(study.documents.map(d => d.id === id ? {...d, ...fields} : d))
}
function removed(id) {
  study.setDocuments(study.documents.filter(d => d.id !== id))
}
</script>
<template>
  <Library :admin="admin" :shared="shared" :documents="study.documents.filter(d=>!!d.shared===shared)" :courses="study.courses" :loading="study.loading"
    :load-error="study.loadError" :upload-on-open="route.query.upload==='1' && (admin||!shared)"
    :upload-course="typeof route.query.course==='string' ? route.query.course : undefined"
    :in-use-ids="study.busyIds"
    @busy="busy" @changed="changed" @removed="removed"
    @refresh="study.loadDocs()" @uploaded="uploaded" @ask="id=>start(id,'RAG')" @search="id=>start(id,'SEARCH')"
    @opened-upload="router.replace(admin?'/admin/library':'/library')" @notify="text=>study.message=text"/>
</template>
