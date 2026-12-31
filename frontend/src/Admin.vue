<script setup>
import {onMounted,ref,nextTick} from 'vue'
import {useRoute} from 'vue-router'
import {useStudy} from './store.js'
import {api} from './api.js'
import Stats from './Stats.vue'
const users=useRoute().name==='users'
const study=useStudy()
const page=ref(1),term=ref(''),search=ref(''),rows=ref([]),total=ref(0)
const error=ref(''),loading=ref(false),busy=ref(false),modal=ref(),action=ref(''),draft=ref({}),issue=ref('')
let request=0
async function load(n=1){
  const id=++request
  loading.value=true
  error.value=''
  try {
    const data=await api(users?'/admin/users':'/admin/courses',{params:users?{page:n,q:search.value}:undefined})
    if(request!==id)return
    page.value=n
    rows.value=users?data.items:data
    total.value=users?data.total:data.length
  } catch(e){error.value=e.message}
  finally{if(id===request)loading.value=false}
}
onMounted(()=>load())
async function open(label,row={code:'',name:'',enabled:true}){
  draft.value={...row}
  action.value=label
  issue.value=''
  await nextTick()
  modal.value.showModal()
}
async function save(){
  if(busy.value)return
  busy.value=true
  issue.value=''
  const item=draft.value
  const toggle=['启用','停用'].includes(action.value)
  try {
    if(users) {
      const body=toggle?{enabled:!item.enabled}:{role:item.role==='ADMIN'?'STUDENT':'ADMIN'}
      await api('/admin/users/'+item.id,{method:'PATCH',body})
    } else {
      const add=action.value==='新增科目',remove=action.value==='删除科目'
      await api('/admin/courses'+(add?'':'/'+item.code),{
        method:add?'POST':remove?'DELETE':'PUT',body:remove?undefined:{...item,enabled:toggle?!item.enabled:item.enabled}})
    }
    modal.value.close()
    study.message=action.value+'成功'
    await load(page.value)
  }catch(e){issue.value=e.message}
  finally{busy.value=false}
}
</script>
<template>
<div class="scroll-page"><div class="study-page">
 <header><div><h1>{{users?'用户管理':'科目管理'}}</h1>
 <small>{{users?'管理登录权限和角色，查看学生学习概况。':'停用后不能新增资料，已有资料仍可使用。'}}</small></div>
 <button v-if="!users" class="primary" @click="open('新增科目')">新增科目</button></header>
 <form v-if="users" class="study-tools" @submit.prevent="search=term.trim();load()">
  <input type="search" maxlength="32" placeholder="输入用户名" aria-label="搜索用户" v-model="term">
  <button class="primary">搜索</button>
  <button v-if="search" type="button" class="secondary" @click="search=term='';load()">清空</button>
 </form>
 <p v-if="error" role="alert" class="error">{{error}} <button class="text-link" @click="load(page)">重试</button></p>
 <p v-else-if="loading" role="status" class="status-line">正在加载…</p>
 <div v-else-if="!rows.length" class="study-empty">{{users?'没有匹配的账号':'还没有科目'}}</div>
 <div v-else class="study-section">
  <div v-for="row in rows" :key="row.id||row.code" class="study-line study-row">
   <div><h3>{{row.username||row.name}} <span class="study-tag" :class="{danger:!row.enabled}">{{row.enabled?'已启用':'已停用'}}</span></h3>
    <small>{{users?(row.role==='ADMIN'?'管理员':'学生')+' · 注册于 '+row.createdAt.slice(0,10):row.code}}</small>
   </div>
   <div class="study-actions">
    <span v-if="users&&row.id===study.user.id" class="study-muted">当前账号</span>
    <template v-else>
     <button v-if="users&&row.role==='STUDENT'" class="text-link" @click="open('学习概况',row)">学习概况</button>
     <button v-if="users" class="text-link" @click="open(row.role==='ADMIN'?'撤销管理员':'授予管理员',row)">{{row.role==='ADMIN'?'撤销管理员':'授予管理员'}}</button>
     <button v-else class="text-link" @click="open('编辑科目',row)">编辑</button>
     <button class="text-link" :class="{danger:row.enabled}" @click="open(row.enabled?'停用':'启用',row)">{{row.enabled?'停用':'启用'}}</button>
     <button v-if="!users" class="text-link danger" @click="open('删除科目',row)">删除</button>
    </template>
   </div>
  </div>
  <div class="study-pages" v-if="users">
   <button class="secondary" :disabled="page===1" @click="load(page-1)">上一页</button>
   <small>第 {{page}} 页 · 共 {{total}} 人</small>
   <button class="secondary" :disabled="page*10>=total" @click="load(page+1)">下一页</button>
  </div>
 </div>
 <dialog ref="modal" class="study-sheet" aria-labelledby="admin-action" @cancel="busy && $event.preventDefault()" @close="action=''">
  <form @submit.prevent="save">
   <h2 id="admin-action">{{action}} {{draft.username||draft.name}}</h2>
   <Stats v-if="action==='学习概况'" :key="draft.id" :user-id="draft.id"/>
   <template v-else-if="['编辑科目','新增科目'].includes(action)">
    <label>科目代码<input required v-model="draft.code" :disabled="action==='编辑科目'" pattern="[A-Z][A-Z0-9_]{0,9}" maxlength="10" placeholder="例如 OS" @input="draft.code=$event.target.value.toUpperCase()"></label>
    <label>科目名称<input required v-model.trim="draft.name" maxlength="50" placeholder="例如 操作系统"></label>
   </template>
   <p v-else class="study-muted">{{users?'操作后该账号的现有登录会失效，原有学习记录会保留。':action==='停用'?'已有资料可以继续学习，不能新增资料。':action==='删除科目'?'删除后无法恢复。有关联记录时请改为停用。':'启用后学生可向本科目上传资料。'}}</p>
   <p v-if="issue" role="alert" class="error">{{issue}}</p>
   <footer>
    <button type="button" class="secondary" :disabled="busy" @click="modal.close()">{{action==='学习概况'?'关闭':'取消'}}</button>
    <button v-if="action!=='学习概况'" class="primary" :disabled="busy">{{busy?'处理中…':'确认'+action}}</button>
   </footer>
  </form>
 </dialog>
</div></div>
</template>
