<script setup>
import {ref} from 'vue'
import {useRouter} from 'vue-router'
import {LogOut, LibraryBig, History, ChevronRight, LockKeyhole, KeyRound} from 'lucide-vue-next'
import {useStudy} from './store.js'
const study=useStudy()
const router=useRouter()
const leaving=ref(false)
async function logout() {
  leaving.value=true
  await study.logout()
  router.replace('/login')
}
</script>
<template>
  <div class="scroll-page">
    <div class="content-width profile" v-if="study.user">
      <h1 class="page-title">我的账号</h1>
      <div class="identity">
        <div class="avatar">{{study.user.username[0].toUpperCase()}}</div>
        <div><h2>{{study.user.username}}</h2><p>账号 ID　{{study.user.id}}</p></div>
      </div>
      <RouterLink v-if="study.user.role!=='ADMIN'" to="/library"><LibraryBig :size="19"/>个人知识库<ChevronRight :size="16"/></RouterLink>
      <RouterLink v-if="study.user.role!=='ADMIN'" to="/history"><History :size="19"/>历史记录<ChevronRight :size="16"/></RouterLink>
      <RouterLink to="/account/password"><LockKeyhole :size="19"/>修改密码<ChevronRight :size="16"/></RouterLink>
      <RouterLink to="/account/recovery"><KeyRound :size="19"/>生成恢复码<ChevronRight :size="16"/></RouterLink>
      <p>恢复码用于忘记密码时验证身份。请提前生成并妥善保存。</p>
      <section v-if="study.user.role!=='ADMIN'">
        <h3>资料与隐私</h3>
        <p>语义检索使用本地向量模型。追问会将问题和对话上下文发送给 DeepSeek，资料问答和智能练习还会发送相关原文片段。公共资料问题会提炼为脱敏主题，用于热榜和补库。请只使用可以发送到云端的内容。</p>
        <p>问答记录保留当时的回答和引用原文。重新构建资料不会更新已有记录，可在历史记录中删除整段对话。累计统计、已提交的评价和补库主题将保留。</p>
      </section>
      <button class="secondary" @click="logout" :disabled="leaving"><LogOut :size="17"/>{{leaving?'正在退出…':'退出登录'}}</button>
    </div>
  </div>
</template>
<style scoped>
.profile{max-width:760px}
.identity,.profile a{display:flex;align-items:center;gap:14px;padding:18px 4px;border-bottom:1px solid var(--line)}
.identity {padding:32px 0;gap:20px;overflow-wrap:anywhere}
.avatar {display:grid;place-items:center;flex-shrink:0;border-radius:50%;width:68px;aspect-ratio:1;background:var(--tint);color:var(--accent);font-weight:600;font-size:28px}
.profile a:hover{color:var(--accent)}
.profile a svg:last-child{margin-left:auto}
.profile section{margin:36px 0}
p{font-size:14px;color:var(--muted);margin-top:7px;line-height:1.9}
h2{font-size:21px}
h3{font-size:16px}
</style>
