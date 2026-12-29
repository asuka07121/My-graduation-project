<script setup>
import {ref, watch} from 'vue'
import {useRoute} from 'vue-router'
import {api} from './api.js'
import Reading from './Reading.vue'

const route=useRoute()
const result=ref(null)
const error=ref('')
const retry=ref(0)
watch([()=>route.params.id, retry], async ([id],_,cleanup)=>{
  if(!id) return
  const controller=new AbortController()
  cleanup(()=>controller.abort())
  result.value=null
  error.value=''
  try{result.value=await api('/history/'+id,{signal:controller.signal})}
  catch(e){if(!e.cancelled) error.value=e.message}
},{immediate:true})
</script>
<template>
  <Reading v-if="result" :result="result" historic/>
  <div v-else class="content-width status-line" role="status">
   {{error||'正在读取记录…'}}
   <button v-if="error" class="text-link" @click="retry++">重试</button>
   <RouterLink v-if="error" class="text-link" to="/history">返回历史记录</RouterLink>
  </div>
</template>
