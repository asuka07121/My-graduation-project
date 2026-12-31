<script setup>
import Insights from './Insights.vue'
import {computed,ref,onMounted} from 'vue'
import {api} from './api.js'
import {useStudy} from './store.js'
const props=defineProps({userId:Number})
const study=useStudy()
const admin=study.user.role==='ADMIN'
const data=ref(null),error=ref(''), metric=ref('questions')
async function load(){
  error.value=''
  try{ data.value=await api(admin?'/admin/stats':'/study/stats',{params:{userId:props.userId}}) }
  catch(e){error.value=e.message}
}
onMounted(load)
const scores=computed(()=>[false,true].map(retry=>data.value?.scores.find(s=>s.retry===retry) || {retry,total:0,sessions:0,correct:0}))
const count=key=>scores.value.reduce((n,v)=>n+v[key],0)
const rate=s=>s.total?Math.round(1000*s.correct/s.total)/10+'%':'暂无数据'
const summary=computed(()=>[
  ...(admin&&!props.userId?[['用户数',data.value.users]]:[]),
  ['资料数',data.value.documents],[admin&&!props.userId?'保留的问答':'提问次数',data.value.questions],['练习次数',count('sessions')],['答题量',count('total')]
])
const peak=computed(()=>Math.max(1,...data.value.trend.map(d=>d[metric.value])))
const course=code=>study.courses.find(c=>c.code===code)?.name||code
</script>
<template>
<div :class="{'scroll-page':!userId}">
 <div :class="userId?'overview':'study-page'">
  <header v-if="!userId"><div><h1>{{admin?'全站概况':'我的学习统计'}}</h1><small>{{admin?'累计问答包含升级时保留的记录及此后完成的每轮问答。':'根据当前保留的资料、问答和已提交练习统计'}}</small></div>
  <RouterLink class="secondary" :to="admin?'/admin/users':'/practice'">{{admin?'管理用户':'开始练习'}}</RouterLink></header>
  <p v-if="error" role="alert" class="error">{{error}} <button class="text-link" @click="load">重试</button></p>
  <p v-else-if="!data" role="status">正在统计…</p>
  <template v-else>
   <div class="metrics"><div v-for="[label,v] in summary" :key="label"><small>{{label}}</small><strong>{{v}}</strong></div></div>
   <Insights v-if="admin&&!userId"/>
   <section v-if="data.trend&&!admin" class="study-section">
    <div class="study-line"><h2>近 14 天</h2><div class="study-tools">
     <button v-for="(label,key) in {questions:'提问次数',items:'答题量'}" :key="key" :class="metric===key?'primary':'secondary'" :aria-pressed="metric===key" @click="metric=key">{{label}}</button>
    </div></div>
    <div class="bars"><div v-for="(d,i) in data.trend" :key="d.day" :title="d.day+' · '+d[metric]" :aria-label="d.day+'，'+d[metric]">
      <span>{{d[metric]||''}}</span><i :style="{height:d[metric]*105/peak+'px'}"></i><time>{{i===13?'今天':i%3===0 && i<12?d.day.slice(5).replace('-','/'):'　'}}</time></div>
    </div>
   </section>
   <section class="study-section"><h2>答题正确率</h2>
    <div class="study-row study-line" v-for="s in scores" :key="s.retry">
     <div>{{s.retry?'错题重练':'首次答题'}}<small>{{s.sessions}} 次练习 · 答对 {{s.correct}} / {{s.total}} 题</small></div>
     <strong>{{rate(s)}}</strong>
    </div>
   </section>
   <section v-if="data.mistakes" class="study-section">
    <div class="study-line"><h2>错题分布</h2><RouterLink class="text-link" to="/mistakes">查看错题本</RouterLink></div>
    <p v-if="!data.mistakes.length" class="study-muted">还没有错题记录。</p>
    <div class="study-row study-line" v-for="m in data.mistakes" :key="m.code">
     <span>{{course(m.code)}} · {{m.count}} 题</span><small>待复习 {{m.count-m.mastered}}　已掌握 {{m.mastered}}</small>
    </div>
   </section>
  </template>
 </div>
</div>
</template>
<style scoped>
.metrics {display:grid;grid-template-columns:repeat(auto-fit,minmax(102px,1fr));gap:18px;padding:22px 0;border-block:1px solid var(--line)}
.metrics strong {display:block;font-size:27px;font-variant-numeric:tabular-nums}
.overview {margin-top:12px}
.overview small {font-size:14px;color:var(--muted)}
.bars {display:flex;align-items:end;gap:6px;height:180px;margin:14px 0 0;border-top:1px solid var(--line);background:repeating-linear-gradient(transparent 0 51px,var(--soft) 51px 52px)}
.bars div {flex:1;min-width:0;display:flex;flex-direction:column;align-items:center;color:var(--muted);font-size:12px;white-space:nowrap}
.bars i {width:min(28px,85%);background:var(--accent);border-radius:4px 4px 0 0;margin-top:4px}
time {border-top:1px solid var(--line);padding-top:6px}
@media(max-width:520px){.metrics{grid-template-columns:1fr 1fr}.bars{gap:2px}.bars div{font-size:10px}}
</style>
