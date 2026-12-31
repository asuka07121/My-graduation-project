<script setup>
import {ref, watch} from 'vue'
import {useRoute} from 'vue-router'
import {api} from './api.js'
import Thread from './Thread.vue'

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
  try{result.value=await api('/history/'+id+'/turns',{signal:controller.signal})}
  catch(e){if(!e.cancelled) error.value=e.message}
},{immediate:true})
</script>
<template>
  <Thread v-if="result?.length" :turns="result" historic/>
  <div v-else class="detail-state" role="status">
   {{error||'正在读取记录…'}}
   <button v-if="error" class="text-link" @click="retry++">重试</button>
   <RouterLink v-if="error" class="text-link" to="/history">返回历史记录</RouterLink>
  </div>
</template>
<style scoped>
.detail-state {display:flex;align-items:center;flex-wrap:wrap;gap:12px 18px;padding:30px 32px;color:var(--muted);font-size:15px}
@media(max-width:850px){.detail-state{padding:24px 14px}}
</style>
