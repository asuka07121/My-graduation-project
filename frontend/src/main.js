import { createApp } from 'vue'
import { createPinia } from 'pinia'
import { createRouter, createWebHashHistory } from 'vue-router'
import App from './App.vue'
import Auth from './Auth.vue'
import { useStudy } from './store.js'
import './base.css'

const router = createRouter({
  history: createWebHashHistory(),
  routes: [
    { path: '/login', name: 'login', component: Auth, meta: { public: true, title: '登录' } },
    { path: '/register', name: 'register', component: Auth, meta: { public: true, title: '注册' } },
    { path: '/example', name: 'example', component: () => import('./Example.vue'), meta: { public: true, title: '问答示例' } },
    { path: '/', name: 'ask', component: () => import('./Ask.vue'), meta: { title: '智能问答' } },
    { path: '/library', name: 'library', component: () => import('./Documents.vue'), meta: { title: '知识库' } },
    { path: '/history', name: 'history', component: () => import('./History.vue'), meta: { title: '历史记录' } },
    { path: '/history/:id(\\d+)', name: 'detail', component: () => import('./Detail.vue'), meta: { title: '历史记录' } },
    { path: '/account', name: 'account', component: () => import('./Account.vue'), meta: { title: '个人中心' } },
    { path: '/:any(.*)', redirect: '/' },
  ],
})

const app = createApp(App)
app.use(createPinia())
const study = useStudy()
window.addEventListener('session-expired', () => {
  study.clear('登录已过期，请重新登录。')
  router.replace({ name: 'login' })
})
router.beforeEach(async to => {
  await study.restore()
  if (to.meta.public) return study.user && to.name !== 'example' ? '/' : true
  if (!study.user) return { name: 'login', replace: true }
})
router.afterEach(to => { document.title = to.meta.title + ' · 拾页' })
app.use(router).mount('#app')
