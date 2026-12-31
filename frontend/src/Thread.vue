<script setup>
import {computed,ref,nextTick,watch} from 'vue'
import {useRouter} from 'vue-router'
import {useStudy,canQuery} from './store.js'
import Reading from './Reading.vue'
import {ChevronLeft,ChevronRight} from 'lucide-vue-next'
const props=defineProps({turns:Array,historic:Boolean})
const study=useStudy(),router=useRouter()
const last=computed(()=>props.turns.at(-1))
const index=ref(0)
watch(last,()=>index.value=props.turns.length-1,{immediate:true})
const canResume=computed(()=>last.value.mode==='CHAT'||study.documents.some(d=>d.id===last.value.documentId&&canQuery(d)))
async function resume(){
  if(!canResume.value||study.spaces[last.value.mode].running)return
  if(study.spaces[last.value.mode].draft && !confirm('继续对话会替换当前草稿，确认继续？'))return
  study.resume(props.turns)
  await router.push('/')
  await nextTick()
  document.querySelector('#question')?.focus()
}
</script>
<template>
 <div class="thread">
  <div class="turns" v-if="turns.length>1||historic">
   <template v-if="turns.length>1">
    <button class="icon-btn" :disabled="!index" aria-label="上一轮" @click="index--"><ChevronLeft :size="17"/></button>
    <select v-model="index" aria-label="切换问答轮次">
     <option v-for="(item,i) in turns" :key="item.id" :value="i">第 {{i+1}} 轮 · {{item.question.slice(0,45)}}</option>
    </select>
    <button class="icon-btn" :disabled="index===turns.length-1" aria-label="下一轮" @click="index++"><ChevronRight :size="17"/></button>
   </template>
   <button v-if="historic && canResume" class="text-link" :disabled="study.spaces[last.mode].running" @click="resume">继续追问</button>
   <span v-else-if="historic">仅可回看快照</span>
   <button v-else-if="index!==turns.length-1" class="text-link" @click="index=turns.length-1">回到最新</button>
  </div>
  <Reading :key="turns[index].id" :result="turns[index]" :historic="historic"/>
 </div>
</template>
<style scoped>
.thread{height:100%;flex:1;min-height:0;display:flex;flex-direction:column}
.turns{display:flex;align-items:center;gap:6px;padding:8px clamp(12px,4vw,40px);border-bottom:1px solid var(--line);font-size:14px;color:var(--muted);min-height:48px}
.turns select{flex:1;min-width:0;max-width:650px;white-space:nowrap;text-overflow:ellipsis;background:transparent;border:none;color:var(--ink);font:inherit}
.turns .text-link,.turns span{margin-left:auto;white-space:nowrap}
</style>
