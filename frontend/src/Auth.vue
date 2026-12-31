<script setup>
import {computed, nextTick, ref, watch} from 'vue'
import {useRoute, useRouter} from 'vue-router'
import {UserRound, ArrowRight, ArrowUpRight, LoaderCircle, Copy, BookOpenText} from 'lucide-vue-next'
import {api} from './api.js'
import {useStudy} from './store.js'
import Brand from './Brand.vue'
import Academy from './Academy.vue'
import SecretField from './SecretField.vue'

const route = useRoute()
const router = useRouter()
const study = useStudy()
const mode = computed(() => route.name)
const role=ref('STUDENT')
const pages = {
  login: ['欢迎回来', '登录拾页，继续你的学习。', '登录'],
  register: ['创建账号', '注册后，请保存用于找回密码的恢复码。', '注册'],
  reset: ['找回密码', '输入最近保存的恢复码，可省略短横线。', '重设密码'],
  change: ['修改密码', '修改成功后，所有设备都需要重新登录。', '确认修改'],
  issue: ['生成恢复码', '请先验证当前密码。生成后，原恢复码立即失效。', '生成恢复码']
}
const page = computed(() => pages[mode.value])
const personal = computed(() => mode.value === 'change' || mode.value === 'issue')
const username = ref(study.user?.username || '')
const password = ref('')
const confirmation = ref('')
const current = ref('')
const recovery = ref('')
const issued = ref('')
const copyNotice = ref('')
const heading = ref(null)
const busy = ref(false)
const error = ref('')
function clearForm() {
  password.value = confirmation.value = current.value = recovery.value = ''
  issued.value = copyNotice.value = error.value = ''
}
watch(mode, () => {
  clearForm()
  study.notice = ''
})
async function copyCode() {
  try {
    await navigator.clipboard.writeText(issued.value)
    copyNotice.value = '已复制，请存到安全的地方。'
  } catch {
    copyNotice.value = '请选中上方恢复码，手动复制。'
  }
}
async function submit() {
  if (busy.value) return
  const action = mode.value
  error.value = study.notice = ''
  const name = username.value.trim()
  if (!personal.value && !/^[a-z0-9_]{3,32}$/i.test(name)) {
    error.value = '用户名需为 3 至 32 位英文字母、数字或下划线。'
    return
  }
  if (action !== 'issue') {
    if (!password.value.trim() || (action !== 'login' && password.value.length < 8)) {
      error.value = action === 'login' ? '请输入密码。' : '请设置至少 8 个字符的非空密码。'
      return
    }
    if (action !== 'login' && password.value !== confirmation.value) {
      error.value = '两次输入的密码不一致，请重新确认。'
      return
    }
  }
  busy.value = true
  try {
    if (action === 'login') {
      await study.signIn(name, password.value,role.value)
      await router.replace('/')
      return
    }
    const post = (path,body,params) => api('/auth/' + path, {method:'POST',body,params})
    let result
    if (action === 'register') {
      result = await post('register',{username:name,password:password.value},{withRecoveryCode:true})
    } else if (action === 'reset') {
      result = await post('reset-password',{username:name,recoveryCode:recovery.value,newPassword:password.value})
    } else if (action === 'change') {
      result = await post('change-password',{currentPassword:current.value,newPassword:password.value})
      study.clear()
    } else {
      result = await post('recovery-code',{currentPassword:current.value})
    }
    clearForm()
    issued.value = result.recoveryCode
    await nextTick()
    heading.value?.focus()
  } catch(e) { error.value = e.message }
  finally { busy.value = false }
}
</script>

<template>
 <main class="auth" :class="{compact:mode!=='login'||issued}">
  <section class="cover" aria-label="拾页智能学习问答">
    <div class="signature"><Brand/><span class="descriptor">智能学习问答</span></div>
    <div class="cover-body">
      <div class="copy">
        <h2>带着问题读，<br>循着出处学。</h2>
        <p>把课件和笔记放在一起，提问时随时对照原文。</p>
      </div>
      <Academy class="book-art"/>
    </div>
  </section>
  <div class="auth-main">
   <div class="form-wrap">
    <template v-if="issued">
      <h1 ref="heading" tabindex="-1">请保存恢复码</h1>
      <p class="subtitle">{{ mode==='register' ? '账号已创建。' : mode==='issue' ? '已生成新的恢复码。' : '密码已更新，请使用新密码登录。' }}在任意设备上都能用它找回密码。</p>
      <div class="code-line">
        <code>{{ issued }}</code>
        <button type="button" class="icon-btn" aria-label="复制恢复码" @click="copyCode"><Copy :size="18"/></button>
      </div>
      <p v-if="copyNotice" role="status" class="notice">{{copyNotice}}</p>
      <p class="help">仅在此处显示一次。请单独妥善保存，不要发给他人。生成新码或更改密码后，旧码失效。</p>
      <button class="primary submit" @click="router.replace(mode==='issue'?'/account':'/login')">
        {{ mode==='issue' ? '已保存，返回我的账号' : '已保存，去登录' }}<ArrowRight :size="18"/>
      </button>
    </template>
    <template v-else>
      <h1>{{page[0]}}</h1>
      <p class="subtitle">{{mode==='login' && role==='ADMIN'?'管理公共知识库，查看学习反馈。':page[1]}}</p>
      <div v-if="mode==='login'" class="identities" role="group" aria-label="选择登录身份">
        <button v-for="(text,key) in {STUDENT:'学生登录',ADMIN:'管理员登录'}" :key="key" type="button"
          :aria-pressed="role===key" :disabled="busy" @click="role=key;error='';study.notice=''">{{text}}</button>
      </div>
      <form :key="mode" @submit.prevent="submit" @input="error=''">
        <template v-if="!personal">
          <div class="field-head"><label for="username">用户名</label></div>
          <div class="field">
            <UserRound :size="19" aria-hidden="true"/>
            <input id="username" v-model="username" :disabled="busy" name="username" autocomplete="username"
                   autocapitalize="none" :spellcheck="false" maxlength="32" required
                   :placeholder="mode==='register'?'3 至 32 位字母、数字或下划线':'请输入用户名'">
          </div>
        </template>
        <template v-else>
          <input type="text" class="sr-only" name="username" autocomplete="username" :value="username" readonly tabindex="-1" aria-label="用户名">
          <SecretField id="current" label="当前密码" placeholder="请输入当前密码" autocomplete="current-password" v-model="current" :disabled="busy"/>
        </template>
        <SecretField v-if="mode==='reset'" id="recovery" label="恢复码" placeholder="输入或粘贴恢复码" autocomplete="off" v-model="recovery" :disabled="busy"/>
        <SecretField v-if="mode!=='issue'" id="password" :label="mode==='reset'||mode==='change'?'新密码':'密码'"
                     :placeholder="mode==='login'?'请输入密码':'请设置至少 8 位密码'"
                     :autocomplete="mode==='login'?'current-password':'new-password'" v-model="password" :disabled="busy">
          <RouterLink v-if="mode==='login'&&!busy" class="text-link" to="/forgot-password">忘记密码？</RouterLink>
        </SecretField>
        <SecretField v-if="mode!=='login'&&mode!=='issue'" id="confirmation" label="确认密码" placeholder="请再次输入密码" v-model="confirmation" :disabled="busy"/>
        <p v-if="error" role="alert" class="error">{{error}}</p>
        <p v-else-if="study.notice" role="status" class="notice">{{study.notice}}</p>
        <button class="primary submit" :disabled="busy">
          {{ busy ? '请稍候…' : page[2] }}
          <LoaderCircle v-if="busy" :size="18" class="spin"/><ArrowRight v-else :size="18"/>
        </button>
      </form>
      <template v-if="!busy">
        <p v-if="mode==='login' && role==='ADMIN'" class="switch">管理员权限由已有管理员授予</p>
        <p v-else-if="mode==='login'" class="switch">还没有账号？<RouterLink class="text-link" to="/register">立即注册</RouterLink></p>
        <p v-else-if="mode==='register'" class="switch">已有账号？<RouterLink class="text-link" to="/login">直接登录</RouterLink></p>
        <p v-else-if="personal" class="switch"><RouterLink class="text-link" to="/account">返回我的账号</RouterLink></p>
        <template v-else>
          <p class="switch"><RouterLink class="text-link" to="/login">返回登录</RouterLink></p>
          <details class="help"><summary>没有恢复码怎么办？</summary>
            <p>还记得密码时，可登录后在「我的账号」生成恢复码。若两者都已遗失，请联系本机管理员核实身份后重置。</p>
          </details>
        </template>
        <RouterLink v-if="mode==='login' && role==='STUDENT'" class="example" to="/example"><BookOpenText :size="17"/>查看问答示例<ArrowUpRight :size="15"/></RouterLink>
      </template>
    </template>
   </div>
  </div>
 </main>
</template>

<style scoped>
.identities{display:flex;background:#f0f3f7;padding:4px;border-radius:10px;margin:-10px 0 22px}
.identities button{flex:1;text-align:center;padding:10px 4px;border-radius:7px;color:var(--muted);font-size:15px}
.identities button[aria-pressed=true]{background:white;color:var(--accent);font-weight:600;box-shadow:0 1px 4px #18385417}
.auth {min-height:100vh;min-height:100dvh;display:grid;grid-template-columns:49% minmax(0,1fr);background:#fff}
.cover {--brand-color:#fff;--leaf-color:#efc577;display:flex;flex-direction:column;background:#233f67;color:white;position:relative;overflow:hidden;padding:clamp(32px,5.4vh,64px) 0 0}
.signature {display:flex;align-items:center;gap:18px;padding-left:11.5%;z-index:1}
.signature .brand {font-size:25px}
.descriptor {border-left:1px solid #7891af;padding-left:18px;line-height:1.2;font-size:15px;color:#deebfc;letter-spacing:.08em}
.cover-body {display:flex;flex-direction:column;justify-content:center;flex:1;align-items:center;padding:40px 0 0}
.copy {width:77%;position:relative;z-index:1}
.copy h2 {font-size:clamp(36px,min(3.38vw,5.8vh),62px);font-weight:600;line-height:1.42;letter-spacing:.07em}
.copy p {margin-top:18px;color:#c3d4e9;letter-spacing:.03em;font-size:clamp(14px,1.14vw,17px)}
.book-art {width:min(88%,65vh,770px);margin-top:clamp(72px,12vh,142px)}
.auth-main {display:flex;align-items:center;justify-content:center;padding:50px}
.form-wrap {width:100%;max-width:388px;position:relative;margin-bottom:30px}
h1 {font-size:32px;line-height:1.4;letter-spacing:.02em}
.subtitle {color:var(--muted);margin:9px 0 36px}
.form-wrap :deep(.field-head) {display:flex;align-items:center;justify-content:space-between;margin:19px 0 7px;font-weight:500;font-size:14px}
.form-wrap :deep(.field-head) a {font-weight:500}
.compact .subtitle {margin:8px 0 24px}
.compact .form-wrap :deep(.field-head) {margin-top:14px}
.compact .submit {margin-top:24px}
.compact .form-wrap {margin-bottom:0}
.code-line {display:flex;align-items:center;gap:6px;background:var(--tint);border-radius:10px;padding:14px;margin:24px 0 8px;color:var(--accent)}
.code-line code {flex:1;min-width:0;user-select:all;overflow-wrap:anywhere;font:600 16px/1.75 Consolas,monospace;letter-spacing:.03em}
.help {font-size:14px;line-height:1.8;color:var(--muted)}
details.help {margin-top:20px}
summary {cursor:pointer;color:var(--accent);width:fit-content}
details[open] p {margin-top:8px}
.code-line + .notice {margin:8px 0}
.code-line .icon-btn {color:var(--accent)}
.auth-main {min-width:0}
h1:focus {outline:0}
@media(max-height:780px){.compact .auth-main{padding-block:30px}}
.form-wrap :deep(.field) {display:flex;align-items:center;padding-left:15px;gap:10px;border:1px solid #cfd6dd;border-radius:10px;color:#657582;transition:border-color .16s}
.form-wrap :deep(.field):focus-within {border-color:var(--accent);box-shadow:0 0 0 3px var(--tint)}
.form-wrap :deep(.field) input {outline:0;color:var(--ink);flex:1;background:transparent;border:0;height:49px;font-size:15px;padding:0}
.form-wrap :deep(.field) button {margin-right:5px}
.submit {width:100%;font-size:16px;font-weight:600;margin:30px 0 22px;min-height:50px;gap:12px}
.switch {text-align:center;font-size:14px;color:var(--muted)}
.switch a {margin-left:5px}
.example {position:absolute;top:calc(100% + 62px);left:50%;transform:translateX(-50%);white-space:nowrap;display:flex;align-items:center;gap:8px;font-size:14px;padding:9px;color:var(--muted)}
.example:hover {color:var(--accent);text-decoration:underline}
.notice,.error {margin:15px 0 -10px;font-size:14px}
.notice {color:var(--accent)}
@media(max-height:720px){.form-wrap{margin-bottom:72px}.example{top:calc(100% + 20px)}}
@media(max-width:820px) {
  .auth {display:flex;flex-direction:column}
  .cover {padding:0;height:clamp(108px,20dvh,184px);flex-shrink:0;justify-content:center}
  .signature {padding-left:max(7%,calc(50% - 194px))}
  .signature .brand {font-size:23px}
  .descriptor,.copy {display:none}
  .cover-body {position:absolute;inset:0 0 0 auto;width:45%;justify-content:end;padding:0}
  .book-art {width:min(100%,24vh);margin:0 12px -4px 0}
  .auth-main {padding:44px max(25px,7vw) 36px}
  .form-wrap{margin-bottom:0}
  .form-wrap :deep(.field) input {font-size:16px}
  .example {position:static;transform:none;margin:28px auto 0;width:fit-content;min-height:44px}
  h1{font-size:28px}
  .subtitle {margin-bottom:28px}
}
</style>
