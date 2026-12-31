import { createApp } from 'vue'
import { createPinia } from 'pinia'
import { createRouter, createWebHashHistory } from 'vue-router'
import App from './App.vue'
import Auth from './Auth.vue'
import { useStudy } from './store.js'
import './base.css'
import './study.css'
import './desk.css'

const router = createRouter({
  history: createWebHashHistory(),
  routes: [
    { path: '/login', name: 'login', component: Auth, meta: { public: true, title: '登录' } },
    { path: '/register', name: 'register', component: Auth, meta: { public: true, title: '注册' } },
    { path: '/forgot-password', name: 'reset', component: Auth, meta: { public: true, title: '找回密码' } },
    { path: '/account/password', name: 'change', component: Auth, meta: { standalone: true, title: '修改密码' } },
    { path: '/account/recovery', name: 'issue', component: Auth, meta: { standalone: true, title: '生成恢复码' } },
    { path: '/example', name: 'example', component: () => import('./Example.vue'), meta: { public: true, title: '问答示例' } },
    { path: '/', name: 'ask', component: () => import('./Ask.vue'), meta: { title: '智能问答' } },
    { path: '/search', name: 'search', component: () => import('./Ask.vue'), meta: { title: '语义检索' } },
    { path: '/library', name: 'library', component: () => import('./Documents.vue'), meta: { title: '知识库' } },
    { path: '/history', name: 'history', component: () => import('./History.vue'), meta: { title: '历史记录' } },
    { path: '/history/:id(\\d+)', name: 'detail', component: () => import('./Detail.vue'), meta: { title: '历史记录' } },
    { path: '/admin', name: 'admin', component: () => import('./Stats.vue'), meta: { title: '数据看板', admin: true } },
    { path: '/admin/library', name:'manageLibrary',component:()=>import('./Documents.vue'),meta:{title:'公共知识库',admin:true} },
    { path: '/public-library', name:'shared',component:()=>import('./Documents.vue'),meta:{title:'公共知识库'} },
    { path: '/admin/gaps', name:'gaps',component:()=>import('./Gaps.vue'),meta:{title:'待补充知识',admin:true} },
    { path: '/admin/users', name: 'users', component: () => import('./Admin.vue'), meta: { title: '用户管理', admin: true } },
    { path: '/admin/courses', name: 'courses', component: () => import('./Admin.vue'), meta: { title: '科目管理', admin: true } },
    { path: '/stars', name: 'stars', component: () => import('./Notebook.vue'), meta: { title: '我的收藏', admin: false } },
    { path: '/notes', name: 'notes', component: () => import('./Notebook.vue'), meta: { title: '学习笔记', admin: false } },
    { path: '/practice', name: 'practice', component: () => import('./Practice.vue'), meta: { title: '智能练习', admin: false } },
    { path: '/mistakes', name: 'mistakes', component: () => import('./Practice.vue'), meta: { title: '错题本', admin: false } },
    { path: '/stats', name: 'stats', component: () => import('./Stats.vue'), meta: { title: '学习统计', admin: false } },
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
  const admin = study.user?.role === 'ADMIN'
  if (to.meta.public && admin) return '/admin'
  if (to.meta.public) return study.user && to.name !== 'example' ? '/' : true
  if (!study.user) return { name: 'login', replace: true }
  if (to.meta.standalone || to.name === 'account') return true
  if (admin && !to.meta.admin) return '/admin'
  if (!admin && to.meta.admin) return '/'
})
function syncTitle() {
  const current = router.currentRoute.value
  const title = !study.user && !current.meta.public ? '登录' : current.meta.title
  document.title = title ? title + ' · 拾页' : '拾页'
}
router.afterEach((to, _from, failure) => {
  if (!failure && (to.name === 'ask' || to.name === 'search')) {
    study.switchMode(to.name === 'search' ? 'SEARCH' : study.lastAsk)
  }
  syncTitle()
})
// 浏览器恢复历史项时可能先还原旧标题，等本次导航完成后按实际页面校正。
window.addEventListener('popstate', () => requestAnimationFrame(syncTitle))
window.addEventListener('pageshow', syncTitle)
app.use(router).mount('#app')
