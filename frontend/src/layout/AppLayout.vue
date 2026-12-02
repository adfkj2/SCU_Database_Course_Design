<template>
  <el-container class="layout">
    <el-aside :width="collapsed ? '64px' : '216px'" class="aside">
      <div class="brand" @click="$router.push('/dashboard')">
        <el-icon :size="22"><School /></el-icon>
        <span v-show="!collapsed" class="brand-text">实验室预约系统</span>
      </div>

      <el-menu
        :default-active="route.path"
        :collapse="collapsed"
        :collapse-transition="false"
        router
        class="side-menu"
        background-color="#1c2536"
        text-color="#aab4c6"
        active-text-color="#ffffff"
      >
        <template v-for="item in menu" :key="item.path">
          <el-menu-item :index="item.path">
            <el-icon><component :is="item.icon" /></el-icon>
            <template #title>{{ item.title }}</template>
          </el-menu-item>
        </template>
      </el-menu>
    </el-aside>

    <el-container>
      <el-header class="header">
        <el-button text @click="collapsed = !collapsed">
          <el-icon :size="18"><Fold v-if="!collapsed" /><Expand v-else /></el-icon>
        </el-button>
        <span class="crumb">{{ route.meta.title }}</span>
        <div class="spacer"></div>
        <el-tag v-for="r in roles" :key="r" size="small" type="info" class="role-tag">
          {{ roleLabels[r] || r }}
        </el-tag>
        <el-dropdown @command="onCommand">
          <span class="user-chip">
            <el-avatar :size="26" class="avatar">{{ initials }}</el-avatar>
            <span>{{ user?.realName || '未登录' }}</span>
            <el-icon><ArrowDown /></el-icon>
          </span>
          <template #dropdown>
            <el-dropdown-menu>
              <el-dropdown-item command="profile">个人中心</el-dropdown-item>
              <el-dropdown-item command="logout" divided>退出登录</el-dropdown-item>
            </el-dropdown-menu>
          </template>
        </el-dropdown>
      </el-header>

      <el-main class="main">
        <router-view v-slot="{ Component }">
          <transition name="fade" mode="out-in">
            <component :is="Component" />
          </transition>
        </router-view>
      </el-main>
    </el-container>
  </el-container>
</template>

<script setup>
import { computed, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { authStore } from '../store/auth'
import { LABELS } from '../api/http'

const route = useRoute()
const router = useRouter()
const collapsed = ref(false)

const user = computed(() => authStore.state.user)
const roles = computed(() => authStore.roles)
const roleLabels = LABELS.roles
const initials = computed(() => (user.value?.realName || 'U').slice(0, 1))

const allMenu = [
  { path: '/dashboard', title: '统计概览', icon: 'DataLine' },
  { path: '/labs', title: '实验室与预约', icon: 'OfficeBuilding' },
  { path: '/reservations', title: '我的预约', icon: 'Calendar' },
  { path: '/approvals', title: '预约审批', icon: 'Stamp', manager: true },
  { path: '/devices', title: '设备台账', icon: 'Cpu' },
  { path: '/maintenances', title: '设备报修', icon: 'Tools' },
  { path: '/violations', title: '违规记录', icon: 'Warning' },
  { path: '/announcements', title: '公告通知', icon: 'Bell' },
  { path: '/analytics', title: '特色分析', icon: 'TrendCharts', manager: true },
  { path: '/users', title: '用户管理', icon: 'User', sysAdmin: true }
]

// 菜单按角色裁剪：隐藏项后端同样会拒绝，前端只是减少误点
const menu = computed(() =>
  allMenu.filter((m) => {
    if (m.sysAdmin) return authStore.isSysAdmin
    if (m.manager) return authStore.isAdmin
    return true
  })
)

async function onCommand(cmd) {
  if (cmd === 'logout') {
    await authStore.logout()
    router.push('/login')
  } else if (cmd === 'profile') {
    router.push('/profile')
  }
}
</script>

<style scoped>
.layout {
  height: 100vh;
}

.aside {
  background: #1c2536;
  transition: width 0.2s ease;
  overflow: hidden;
}

.brand {
  display: flex;
  align-items: center;
  gap: 8px;
  height: 56px;
  padding: 0 18px;
  color: #fff;
  font-weight: 600;
  cursor: pointer;
  white-space: nowrap;
  border-bottom: 1px solid rgba(255, 255, 255, 0.08);
}

.brand-text {
  font-size: 15px;
  letter-spacing: 0.5px;
}

.side-menu {
  border-right: none;
}

.header {
  display: flex;
  align-items: center;
  gap: 12px;
  height: 56px;
  background: #fff;
  border-bottom: 1px solid var(--border);
}

.crumb {
  font-weight: 600;
}

.spacer {
  flex: 1;
}

.role-tag {
  margin-right: 4px;
}

.user-chip {
  display: flex;
  align-items: center;
  gap: 8px;
  cursor: pointer;
  color: var(--text);
}

.avatar {
  background: var(--brand);
  font-size: 12px;
}

.main {
  padding: 18px;
  background: var(--bg);
  overflow-y: auto;
}

.fade-enter-active,
.fade-leave-active {
  transition: opacity 0.15s ease;
}

.fade-enter-from,
.fade-leave-to {
  opacity: 0;
}
</style>
