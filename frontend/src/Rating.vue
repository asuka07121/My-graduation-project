<script setup>
import {ref} from 'vue'
import {api} from './api.js'
import {ThumbsUp,ThumbsDown} from 'lucide-vue-next'
import {useStudy,canQuery} from './store'
import {useRouter} from 'vue-router'
const study=useStudy(),router=useRouter()
async function tryAgain(){
 const answer=props.result
 const id=answer.solution.id
 if(study.spaces.RAG.draft && !confirm('使用补充资料会替换当前资料问答草稿，确认继续？'))return
 await study.loadDocs()
 if(!study.documents.some(d=>d.id===id&&d.shared&&canQuery(d))){
   error.value='补充资料暂不可用，请刷新稍后重试'
   return
 }
 if(study.spaces.RAG.running)return
 study.resetQuestion('RAG',id)
 study.spaces.RAG.draft=answer.resolvedQuestion||answer.question
 await router.push('/')
}
const props=defineProps({result:Object})
const reasons=['回答错误','回答不完整','没有理解问题','引用不准确','资料缺少相关知识','其他']
const busy=ref(false),error=ref(''),label=ref(''),notice=ref('')
async function submit(report,rating,reason){
 if(busy.value)return
 busy.value=true
 error.value=notice.value=''
 const answer=props.result
 try{
  await api('/study/answers/'+answer.id+(report?'/report':'/rating'),{
    method:report?'POST':'PUT',body:report?{label:label.value}:{rating,reason}})
  if(report) answer.reported=true
  else {answer.rating=rating;answer.reason=reason}
  notice.value=report?'已提交知识点':rating?'已记录评价':'已撤销评价'
 }catch(e){error.value=e.message}
 finally{busy.value=false}
}
</script>
<template>
<section class="feedback">
 <div class="votes">
  <span>回答有帮助吗？</span>
  <button v-for="n in [1,-1]" :key="n" :disabled="busy" :aria-pressed="result.rating===n" @click="submit(false,result.rating===n?0:n,null)">
    <component :is="n===1?ThumbsUp:ThumbsDown" :size="15"/>{{n===1?'有帮助':'没帮助'}}
  </button>
  <span role="status">{{notice}}</span>
 </div>
 <div v-if="result.rating===-1" class="votes">
  <span>原因（选填）</span>
  <button v-for="r in reasons" :disabled="busy" :key="r" :aria-pressed="result.reason===r" @click="submit(false,-1,result.reason===r?null:r)">{{r}}</button>
 </div>
 <template v-if="result.insufficient">
   <p v-if="result.solution">已补充《{{result.solution.name}}》　<button class="text-link" :disabled="study.spaces.RAG.running" @click="tryAgain">用新资料重新提问</button></p>
   <p v-else-if="result.reported">知识点已提交给管理员审核补充。</p>
   <details v-else>
    <summary>向管理员反馈缺少的知识点</summary>
    <p>仅提交你在下方填写的问题和科目。请勿填写个人信息或私人原文。</p>
    <form @submit.prevent="submit(true)">
     <input v-model.trim="label" aria-label="待补充的知识点问题" maxlength="120" required placeholder="例如，如何预防死锁？">
     <button class="secondary" :disabled="busy||!label">同意并提交</button>
    </form>
   </details>
 </template>
 <p v-if="error" role="alert" class="error">{{error}}</p>
</section>
</template>
<style scoped>
.feedback{margin-top:22px;padding-top:12px;border-top:1px solid var(--line);color:var(--muted);font-size:14px}
.votes,form{display:flex;align-items:center;flex-wrap:wrap;gap:6px;margin:6px 0}
.votes button{display:inline-flex;align-items:center;gap:5px;padding:7px 9px;border-radius:7px;color:var(--muted)}
.votes button[aria-pressed=true],.votes button:hover{color:var(--accent);background:var(--tint)}
input{min-width:0;flex:1;padding:10px;border:1px solid var(--line);border-radius:6px;font:inherit}
summary{cursor:pointer;color:var(--accent);padding:10px 0}
</style>
