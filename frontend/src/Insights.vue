<script setup>
import {computed,ref,onMounted} from 'vue'
import {api} from './api'
import {useStudy} from './store'
const study=useStudy()
const data=ref(null),error=ref(''),metric=ref('questions'),focus=ref(29)
async function load(){
 error.value=''
 try{data.value=await api('/admin/insights')}catch(e){error.value=e.message}
}
onMounted(load)
const course=code=>study.courses.find(c=>c.code===code)?.name||code
const rate=(n,total)=>total?Math.round(n*1000/total)/10+'%':'暂无数据'
const state=key=>data.value.states.find(s=>s.label===key)?.amount||0
const waiting=computed(()=>state('OPEN')+state('WORKING')+state('VERIFIED'))
const value=d=>metric.value==='questions'?d.questions:d.rated?100*d.positive/d.rated:0
const peak=computed(()=>metric.value==='questions'?Math.max(1,...data.value.days.map(value)):100)
const caption=d=>d.date+' · '+d.questions+' 次问答 · '+d.rated+' 次评价 · 满意度 '+rate(d.positive,d.rated)
</script>
<template>
 <p v-if="error" class="error" role="alert">{{error}} <button class="text-link" @click="load">重试</button></p>
 <p v-else-if="!data" class="status-line" role="status">正在读取问答数据…</p>
 <template v-else>
  <div class="totals">
   <div><small>累计问答</small><strong>{{data.total}}</strong></div>
   <div><small>今日问答</small><strong>{{data.days[29].questions}}</strong></div>
   <div><small>今日新用户</small><strong>{{data.newUsers}}</strong></div>
   <div><small>回答满意度</small><strong>{{rate(data.positive,data.rated)}}</strong></div>
   <div><small>评价参与率</small><strong>{{rate(data.rated,data.total)}}</strong></div>
   <div><small>待解决主题</small><strong>{{waiting}}</strong></div>
  </div>
  <section class="study-section">
   <div class="study-line"><h2>近 30 天</h2>
    <div class="study-tools"><button v-for="(text,key) in {questions:'问答次数',rating:'满意度'}" :key="key"
     :class="metric===key?'primary':'secondary'" :aria-pressed="metric===key" @click="metric=key">{{text}}</button></div>
   </div>
   <p class="readout">{{caption(data.days[focus])}}</p>
   <div class="plot">
    <button v-for="(d,i) in data.days" :key="d.date" @focus="focus=i" @click="focus=i" @mouseenter="focus=i"
     :aria-label="caption(d)" :class="{current:focus===i}">
      <i :style="{height:100*value(d)/peak+'%'}"></i>
      <time v-if="i%7===0&&i<28||i===29">{{i===29?'今天':d.date.slice(5).replace('-','/')}}</time>
    </button>
   </div>
   <small>共 {{data.rated}} 次评价，其中 {{data.positive}} 次有帮助。未评价不计入满意度，趋势按提问日统计。</small>
  </section>
  <div class="columns">
   <section class="study-section">
    <h2>热门问题 · 前十</h2><small>仅汇总公共资料中的脱敏主题，同科目相似问题合并。</small>
    <p v-if="!data.hot.length" class="study-muted">暂无公共问答主题</p>
    <div v-for="(item,i) in data.hot" :key="i" class="study-row study-line">
      <span><small>{{i+1}}　{{course(item.course)}}</small>{{item.label}}</span><b>{{item.amount}} 次</b>
    </div>
   </section>
   <div>
    <section v-for="(title,key) in {courses:'科目提问占比',reasons:'未获帮助的原因'}" :key="key" class="study-section">
     <h2>{{title}}</h2>
     <p v-if="!data[key].length" class="study-muted">暂无记录</p>
     <div class="portion" v-for="item in data[key]" :key="item.label">
      <div class="study-line"><span>{{key==='courses'?course(item.label):item.label}}</span>
       <small>{{item.amount}} 次 · {{rate(item.amount,key==='courses'?data.total:data.rated-data.positive)}}</small>
      </div>
      <progress :value="item.amount" :max="key==='courses'?data.total:data.rated-data.positive" :aria-label="item.label"/>
     </div>
    </section>
   </div>
  </div>
  <section class="study-section">
    <div class="study-line"><h2>知识库补充</h2><RouterLink to="/admin/gaps" class="text-link">处理知识缺口</RouterLink></div>
    <p>已解决 {{state('DONE')}} 个主题 · 待解决 {{waiting}} 个 · 完成率 {{rate(state('DONE'),waiting+state('DONE'))}}</p>
    <small>共有 {{data.insufficient}} 次资料依据不足。完成率按进入审核的主题计算，已忽略 {{state('DISMISSED')}} 个。</small>
  </section>
 </template>
</template>
<style scoped>
.totals{display:grid;grid-template-columns:repeat(3,minmax(0,1fr));row-gap:22px;padding:20px 0 8px}
.totals strong{display:block;font-size:clamp(22px,2.3vw,32px);font-variant-numeric:tabular-nums}
.columns{display:grid;grid-template-columns:1.35fr 1fr;gap:32px}
.columns>*{min-width:0}
.columns b{white-space:nowrap;font-size:14px;color:var(--accent)}
.readout{font-size:14px;color:var(--accent);margin:16px 0 12px}
.plot{height:138px;display:flex;border-bottom:1px solid var(--line);background:repeating-linear-gradient(transparent 0 45px,var(--soft) 45px 46px);margin:0 8px 36px}
.plot button{position:relative;display:flex;flex:1;min-width:0;align-items:end;justify-content:center;padding:0}
.plot button:hover,.plot button.current{background:var(--tint)}
.plot i{width:65%;background:#90a9c8;border-radius:3px 3px 0 0}
.current i{background:var(--accent)}
time{position:absolute;top:calc(100% + 6px);font-size:11px;color:var(--muted);white-space:nowrap}
.portion{margin:14px 0}
progress{height:6px;width:100%;accent-color:var(--accent)}
@media(max-width:720px){.columns{display:block}.totals{grid-template-columns:1fr 1fr}}
</style>
