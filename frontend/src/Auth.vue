<script setup>
import { computed, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { UserRound, LockKeyhole, Eye, EyeOff, ArrowRight, ArrowUpRight, LoaderCircle, BookOpenText } from 'lucide-vue-next'
import { api } from './api.js'
import { useStudy } from './store.js'
import Brand from './Brand.vue'
import BookArt from './BookArt.vue'

const route = useRoute()
const router = useRouter()
const study = useStudy()
const creating = computed(() => route.name === 'register')
const username = ref('')
const password = ref('')
const visible = ref(false)
const busy = ref(false)
const error = ref('')
watch(creating, () => {
  error.value = ''
  visible.value = false
  password.value = ''
  study.notice = ''
})
async function submit() {
  if (busy.value) return
  error.value = ''
  study.notice = ''
  const name = username.value.trim()
  if (!/^[a-z0-9_]{3,32}$/i.test(name)) {
    error.value = '用户名需为 3 至 32 位英文字母、数字或下划线。'
    return
  }
  if (!password.value.trim() || (creating.value && password.value.length < 8)) {
    error.value = creating.value ? '请设置至少 8 个字符的非空密码。' : '请输入密码。'
    return
  }
  busy.value = true
  try {
    if (creating.value) {
      await api('/auth/register', {method:'POST', body:{username:name,password:password.value}})
      await router.replace('/login')
      study.notice = '账号已创建，请登录。'
    } else {
      await study.signIn(name, password.value)
      await router.replace('/')
    }
  } catch(e) { error.value = e.message }
  finally { busy.value = false }
}
</script>

<template>
 <main class="auth">
  <section class="cover" aria-label="拾页智能学习问答">
    <div class="signature"><Brand/><span class="descriptor">智能学习问答</span></div>
    <div class="cover-body">
      <div class="copy">
        <h2>带着问题读，<br>循着出处学。</h2>
        <p>从一份笔记开始，建立自己的学习资料库。</p>
      </div>
      <BookArt/>
    </div>
  </section>
  <div class="auth-main">
   <div class="form-wrap">
    <h1>{{ creating ? '创建账号' : '欢迎回来' }}</h1>
    <p class="subtitle">{{ creating ? '注册拾页，开始整理你的学习资料。' : '登录拾页，继续你的学习。' }}</p>
    <form :key="route.name" @submit.prevent="submit">
      <label for="username">用户名</label>
      <div class="field"><UserRound :size="19"/><input id="username" v-model="username" :disabled="busy" name="username" autocomplete="username" autocapitalize="none" :spellcheck="false" :placeholder="creating?'3 至 32 位字母、数字或下划线':'请输入用户名'" maxlength="32" required></div>
      <label for="password">密码</label>
      <div class="field"><LockKeyhole :size="19"/><input id="password" v-model="password" :disabled="busy" name="password" :autocomplete="creating?'new-password':'current-password'" :type="visible?'text':'password'" :placeholder="creating?'请设置至少 8 位密码':'请输入密码'" maxlength="128" required>
        <button type="button" class="icon-btn" :aria-label="visible?'隐藏密码':'显示密码'" @click="visible=!visible"><EyeOff v-if="visible" :size="18"/><Eye v-else :size="18"/></button>
      </div>
      <p v-if="error" role="alert" class="error">{{error}}</p>
      <p v-else-if="study.notice" role="status" class="notice">{{study.notice}}</p>
      <button class="primary submit" :disabled="busy">
        {{ creating ? (busy ? '正在注册…':'注册') : (busy ? '正在登录…':'登录') }}
        <LoaderCircle v-if="busy" :size="18" class="spin"/><ArrowRight v-else :size="18"/>
      </button>
    </form>
    <p class="switch">{{creating ? '已有账号？':'还没有账号？'}}<RouterLink v-if="!busy" class="text-link" :to="creating?'/login':'/register'">{{creating?'直接登录':'立即注册'}}</RouterLink></p>
    <RouterLink v-if="!creating && !busy" class="example" to="/example"><BookOpenText :size="17"/>查看问答示例<ArrowUpRight :size="15"/></RouterLink>
   </div>
  </div>
 </main>
</template>

<style scoped>
.auth {min-height:100vh;min-height:100dvh;display:grid;grid-template-columns:49% 1fr;background:#fff}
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
label {display:block;margin:22px 0 8px;font-weight:500;font-size:14px}
.field {display:flex;align-items:center;padding-left:15px;gap:10px;border:1px solid #cfd6dd;border-radius:10px;color:#657582;transition:border-color .16s}
.field:focus-within {border-color:var(--accent);box-shadow:0 0 0 3px var(--tint)}
.field input {outline:0;color:var(--ink);flex:1;background:transparent;border:0;height:49px;font-size:15px;padding:0}
.field button {margin-right:5px}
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
  .field input {font-size:16px}
  .example {position:static;transform:none;margin:28px auto 0;width:fit-content;min-height:44px}
  h1{font-size:28px}
  .subtitle {margin-bottom:28px}
}
</style>
