<script setup>
import {computed,ref,onMounted} from 'vue'
import {useRoute,onBeforeRouteLeave} from 'vue-router'
import {api} from './api.js'
import {useStudy,canQuery} from './store.js'
import {CheckCircle2, CircleAlert, RotateCcw, ListChecks} from 'lucide-vue-next'
const study=useStudy(), mistakes=useRoute().name==='mistakes'
const kinds=['单选题','多选题','判断题']
const docs=computed(()=>study.documents.filter(canQuery))
const form=ref({documentId:null,topic:'',count:5,types:[...kinds],difficulty:'基础'})
const paper=ref(null),answers=ref({}),list=ref([]),page=ref(1),filter=ref('')
const busy=ref(''),error=ref(''),scroll=ref()
const finished=computed(()=>!!paper.value?.responses)
const answered=computed(()=>Object.values(answers.value).filter(a=>a.length).length)
const letters=a=>a?.length?a.map(n=>'ABCD'[n-1]).join('、'):'未答'
const correct=q=>q.answer.length===answers.value[q.id].length&&q.answer.every(v=>answers.value[q.id].includes(v))
const folder=mistakes?'mistakes':'attempts'
const course=c=>study.courses.find(v=>v.code===c)?.name||c
async function run(label,action){
 if(busy.value)return
 busy.value=label
 error.value=''
 try{await action()}
 catch(e){error.value=e.message}
 finally{busy.value=''}
}
async function load(n=1){
 const rows=await api('/study/'+folder,{params:{page:n,mastered:filter.value===''?undefined:filter.value}})
 if(!rows.length&&n>1)return load(n-1)
 list.value=rows
 page.value=n
}
const reload=(n=1)=>run('加载记录',()=>load(n))
onMounted(()=>run('加载记录',async()=>{
 if(!mistakes){
  await study.loadDocs()
  form.value.documentId=docs.value.find(d=>d.id===study.spaces.RAG.selectedId)?.id||docs.value[0]?.id||null
 }
 await load()
}))
function show(data){
 answers.value=Object.fromEntries(data.items.map(q=>[q.id,data.responses?.[q.id]||[]]))
 paper.value=data
 scroll.value.scrollTop=0
}
function generate(){
 run('根据资料出题并核对依据',async()=>{
  show(await api('/study/attempts',{method:'POST',body:form.value,timeout:210000}))
 })
}
function submit(){
 if(answered.value<paper.value.items.length&&!confirm('还有未作答的题目，提交后按错误计分。确认交卷？'))return
 run('提交答案',async()=>{
  show(await api('/study/attempts/'+paper.value.info.id+'/submit',{method:'POST',body:{answers:answers.value}}))
 })
}
function canLeave(){
 return !study.user || !paper.value || finished.value || !answered.value || confirm('离开会清空本次未提交的选项，可以稍后从练习记录重新作答。确认离开？')
}
onBeforeRouteLeave(canLeave)
function close(){
 if(!canLeave())return
 paper.value=null
 reload()
}
function remove(id){
 if(!confirm(mistakes?'从错题本移除？原练习记录仍会保留。':'删除这次练习及其统计记录？已收录的错题仍会保留。'))return
 run('删除记录',async()=>{await api('/study/'+folder+'/'+id,{method:'DELETE'});await load(page.value)})
}
function mark(row){
 run('更新掌握状态',async()=>{
  await api('/study/mistakes/'+row.question.id,{method:'PATCH',body:{mastered:!row.mastered}})
  await load(page.value)
 })
}
function retry(row){
 run('准备重练',async()=>show(await api('/study/mistakes/'+row.question.id+'/retry',{method:'POST'})))
}
</script>
<template>
<div class="scroll-page" ref="scroll"><div class="study-page slim">
 <header>
  <div><h1>{{paper?(finished?'练习结果':paper.info.retry?'错题重练':'在线答题'):mistakes?'错题本':'智能练习'}}</h1>
   <small v-if="paper">{{paper.info.title}} · {{course(paper.info.course)}}</small>
   <small v-else>{{mistakes?'答错的题目会自动收录，掌握后可手动标记。':'从你的知识库出题，交卷后对照原文复习。'}}</small>
  </div>
  <button v-if="paper" class="secondary" @click="close" :disabled="!!busy">返回{{mistakes?'错题本':'练习列表'}}</button>
  <RouterLink v-else class="secondary" :to="mistakes?'/practice':'/mistakes'">{{mistakes?'开始练习':'查看错题本'}}</RouterLink>
 </header>
 <p v-if="busy" class="status-line" role="status">正在{{busy}}…</p>
 <p v-if="error" class="error" role="alert">{{error}} <button v-if="!paper" class="text-link" @click="reload()">刷新记录</button></p>
 <template v-if="paper">
  <p class="notice" v-if="paper.info.total<paper.info.requested">计划生成 {{paper.info.requested}} 题，核对原文后保留 {{paper.info.total}} 题，按实际题数评分。</p>
  <div class="study-line result-strip">
   <strong v-if="finished">答对 {{paper.info.correct}} / {{paper.info.total}} 题</strong>
   <strong v-else>已作答 {{answered}} / {{paper.info.total}} 题</strong>
   <span v-if="finished" class="study-tag">正确率 {{Math.round(1000*paper.info.correct/paper.info.total)/10}}%</span>
   <small v-else>多选题需全部选对</small>
  </div>
  <form @submit.prevent="submit">
   <fieldset class="question" v-for="(q,i) in paper.items" :key="q.id" :disabled="finished||!!busy">
    <legend><small>{{i+1}} / {{paper.items.length}}　{{q.type}}</small>{{q.stem}}</legend>
    <label v-for="(option,j) in q.options" :key="j" class="option" :class="{picked:answers[q.id].includes(j+1),right:finished&&q.answer.includes(j+1)}">
     <input v-if="q.type==='多选题'" type="checkbox" :value="j+1" v-model="answers[q.id]">
     <input v-else type="radio" :name="q.id" :checked="answers[q.id].includes(j+1)" @change="answers[q.id]=[j+1]">
     <b>{{'ABCD'[j]}}.</b><span>{{option}}</span>
    </label>
    <div v-if="finished" class="explain">
     <p :class="correct(q)?'positive':'danger'"><component :is="correct(q)?CheckCircle2:CircleAlert" :size="17"/> 你的答案 {{letters(answers[q.id])}}　正确答案 {{letters(q.answer)}}</p>
     <p class="reading-text">{{q.explanation}}</p>
     <small>{{paper.info.title}} · 第 {{q.page}} 页 · 片段 {{q.chunk}}</small>
     <blockquote class="study-source">{{q.quote}}</blockquote>
    </div>
   </fieldset>
   <p v-if="error" class="error">{{error}}</p>
   <button v-if="!finished" class="primary" :disabled="!!busy">提交答案</button>
   <button v-else class="secondary" type="button" @click="close">返回{{mistakes?'错题本':'练习列表'}}</button>
  </form>
 </template>
 <template v-else>
  <template v-if="!mistakes">
   <p v-if="study.loadError" class="error">{{study.loadError}} <button class="text-link" @click="study.loadDocs()">刷新资料</button></p>
   <form v-if="docs.length" @submit.prevent="generate">
    <fieldset class="settings" :disabled="!!busy">
     <label class="study-field full">练习资料<select required v-model="form.documentId"><option disabled :value="null">选择已建库资料</option><option v-for="doc in docs" :key="doc.id" :value="doc.id">{{doc.shared?'公共 · ':''}}{{doc.originalName}}</option></select></label>
     <label class="study-field full">知识点（选填）<input v-model.trim="form.topic" placeholder="例如 死锁的必要条件，留空则从全文取样" maxlength="100"></label>
     <label class="study-field">难度<select v-model="form.difficulty"><option>基础</option><option>提高</option><option>综合</option></select></label>
     <label class="study-field">计划题数<input type="number" min="1" max="10" required v-model.number="form.count"></label>
     <div class="full study-actions"><label v-for="type in kinds" :key="type"><input type="checkbox" v-model="form.types" :value="type"> {{type}}</label></div>
     <small class="full">知识点、所选资料片段和候选题将发送至 DeepSeek 出题与审核，可能产生费用。依据不足时会减少题数。</small>
     <div class="full"><button class="primary" :disabled="!form.types.length||!form.documentId"><ListChecks :size="18"/>生成练习</button>
      <span v-if="!form.types.length" class="error"> 请至少选择一种题型</span></div>
    </fieldset>
   </form>
   <p v-else-if="!busy&&!study.loadError" class="study-empty">请先在 <RouterLink class="text-link" to="/library">个人知识库</RouterLink> 建库或使用 <RouterLink class="text-link" to="/public-library">公共资料</RouterLink>。</p>
   <h2 class="study-section">练习记录</h2>
   <div v-for="row in list.slice(0,20)" :key="row.id" class="study-row study-line">
    <div><h3>{{row.title}}</h3><small>{{row.createdAt.slice(0,16)}} · {{row.retry?'错题重练':'首次练习'}} · {{row.correct===null?'待作答 '+row.total+' 题':'答对 '+row.correct+' / '+row.total+' 题'}}</small></div>
    <div class="study-actions">
     <button class="text-link" @click="run('读取练习',async()=>show(await api('/study/attempts/'+row.id)))">{{row.correct===null?'去答题':'查看结果'}}</button>
     <button class="text-link danger" @click="remove(row.id)">删除</button>
    </div>
   </div>
  </template>
  <template v-else>
   <div class="study-tools"><button v-for="(label,key) in {'':'全部','false':'待复习','true':'已掌握'}" :key="key" :class="filter===key?'primary':'secondary'" :aria-pressed="filter===key" :disabled="!!busy" @click="filter=key;reload()">{{label}}</button></div>
   <article class="study-row" v-for="row in list.slice(0,20)" :key="row.question.id">
    <small>{{course(row.course)}} · {{row.question.type}} · {{row.mastered?'已掌握':'待复习'}}</small>
    <h3>{{row.question.stem}}</h3>
    <details><summary>查看选项、解析和原文</summary>
     <p v-for="(o,i) in row.question.options" :key="i">{{'ABCD'[i]}}. {{o}}</p>
     <p class="reading-text">正确答案 {{letters(row.question.answer)}} · {{row.question.explanation}}</p>
     <small>{{row.title}} · 第 {{row.question.page}} 页</small><blockquote class="study-source">{{row.question.quote}}</blockquote>
    </details>
    <div class="study-actions">
     <button class="text-link" @click="retry(row)"><RotateCcw :size="16"/>重新练习</button>
     <button class="text-link" @click="mark(row)">{{row.mastered?'取消掌握':'标记掌握'}}</button>
     <button class="text-link danger" @click="remove(row.question.id)">移除</button>
    </div>
   </article>
  </template>
  <p v-if="!list.length&&!busy&&!error" class="study-empty">{{mistakes?'当前分类暂无错题':'还没有练习记录'}}</p>
  <div class="study-pages" v-if="page>1||list.length>20">
   <button class="secondary" :disabled="page===1" @click="reload(page-1)">上一页</button>第 {{page}} 页
   <button class="secondary" :disabled="list.length<=20" @click="reload(page+1)">下一页</button>
  </div>
 </template>
</div></div>
</template>
<style scoped>
fieldset {border:none;margin:0;padding:0;min-width:0}
.settings {display:grid;grid-template-columns:repeat(2,minmax(0,1fr));gap:18px 20px;border-block:1px solid var(--line);padding:22px 0}
.full {grid-column:1/-1}
.settings label {cursor:pointer}
.settings input[type=checkbox],.option input {width:17px;height:17px;vertical-align:middle;margin:0}
.result-strip,.notice {padding:15px 18px;background:var(--tint);color:var(--accent);border-radius:10px}
.notice {background:var(--soft);color:var(--muted);margin-bottom:12px}
.question {margin:28px 0;padding-bottom:24px;border-bottom:1px solid var(--line)}
legend {font-size:18px;font-weight:600;line-height:1.7;margin-bottom:14px;padding:0}
.option {display:flex;align-items:center;gap:10px;cursor:pointer;border:1px solid var(--line);padding:12px 16px;border-radius:9px;margin:8px 0}
.option.picked {background:var(--tint);border-color:#859dc1}
.option.right {background:#eff7f2;border-color:#6d9c87}
.explain {padding-top:12px}
</style>
