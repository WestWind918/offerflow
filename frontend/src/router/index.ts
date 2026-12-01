import { createRouter, createWebHistory } from 'vue-router'
import { useUserStore } from '../stores/user'

const router = createRouter({
  history: createWebHistory(),
  routes: [
    { path: '/login', name: 'login', component: () => import('../views/LoginView.vue') },
    { path: '/', redirect: '/board' },
    {
      path: '/applications',
      name: 'applications',
      component: () => import('../views/ApplicationListView.vue')
    },
    { path: '/board', name: 'board', component: () => import('../views/BoardView.vue') },
    { path: '/catalog', name: 'catalog', component: () => import('../views/CatalogView.vue') },
    { path: '/notifications', name: 'notifications', component: () => import('../views/NotificationView.vue') },
    { path: '/resume', name: 'resume', component: () => import('../views/ResumeView.vue') }
  ]
})

// 全局守卫：无 token 一律去登录页
router.beforeEach((to) => {
  const user = useUserStore()
  if (to.name !== 'login' && !user.token) {
    return { name: 'login' }
  }
})

export default router
