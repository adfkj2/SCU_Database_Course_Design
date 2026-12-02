import { createRouter, createWebHashHistory } from 'vue-router'
import { authStore } from '../store/auth'

const routes = [
  { path: '/login', name: 'login', component: () => import('../views/LoginView.vue'), meta: { public: true, title: '登录' } },
  {
    path: '/',
    component: () => import('../layout/AppLayout.vue'),
    redirect: '/dashboard',
    children: [
      { path: 'dashboard', name: 'dashboard', component: () => import('../views/DashboardView.vue'), meta: { title: '统计概览' } },
      { path: 'labs', name: 'labs', component: () => import('../views/LabsView.vue'), meta: { title: '实验室与预约' } },
      { path: 'reservations', name: 'reservations', component: () => import('../views/ReservationsView.vue'), meta: { title: '我的预约' } },
      { path: 'approvals', name: 'approvals', component: () => import('../views/ApprovalsView.vue'), meta: { title: '预约审批', manager: true } },
      { path: 'devices', name: 'devices', component: () => import('../views/DevicesView.vue'), meta: { title: '设备台账' } },
      { path: 'maintenances', name: 'maintenances', component: () => import('../views/MaintenancesView.vue'), meta: { title: '设备报修' } },
      { path: 'violations', name: 'violations', component: () => import('../views/ViolationsView.vue'), meta: { title: '违规记录' } },
      { path: 'announcements', name: 'announcements', component: () => import('../views/AnnouncementsView.vue'), meta: { title: '公告通知' } },
      { path: 'analytics', name: 'analytics', component: () => import('../views/AnalyticsView.vue'), meta: { title: '特色分析', manager: true } },
      { path: 'users', name: 'users', component: () => import('../views/UsersView.vue'), meta: { title: '用户管理', sysAdmin: true } },
      { path: 'profile', name: 'profile', component: () => import('../views/ProfileView.vue'), meta: { title: '个人中心' } }
    ]
  },
  { path: '/:pathMatch(.*)*', redirect: '/dashboard' }
]

const router = createRouter({
  history: createWebHashHistory(),
  routes
})

// 前端路由守卫只做体验优化，真正的权限判定在后端（三级权限）
router.beforeEach((to) => {
  document.title = to.meta.title ? `${to.meta.title} · 实验室预约系统` : '实验室预约系统'

  if (to.meta.public) {
    return true
  }
  if (!authStore.isLoggedIn) {
    return { path: '/login', query: { redirect: to.fullPath } }
  }
  if (to.meta.sysAdmin && !authStore.isSysAdmin) {
    return { path: '/dashboard' }
  }
  if (to.meta.manager && !authStore.isAdmin) {
    return { path: '/dashboard' }
  }
  return true
})

export default router
