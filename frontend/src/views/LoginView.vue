<template>
  <div class="login-page">
    <div class="login-left">
      <h1>校园实验室<br />预约与设备管理系统</h1>
      <p class="sub">统一台账 · 时段化预约 · 在线审批 · 使用与维护闭环 · 统计分析</p>
      <ul class="bullets">
        <li><el-icon><Calendar /></el-icon> 一天固定 6 个两小时时段，按冲突检测自动拦截重复占用</li>
        <li><el-icon><Stamp /></el-icon> 三级权限：认证 → 功能级 → 数据级（只能管自己负责的实验室）</li>
        <li><el-icon><TrendCharts /></el-icon> 特色分析：预约热力图（星期 × 时段）与设备故障排行</li>
      </ul>
    </div>

    <div class="login-right">
      <el-card class="login-card" shadow="never">
        <div class="card-head">
          <h2>{{ mode === 'login' ? '登录' : '学生注册' }}</h2>
          <span class="muted">{{ mode === 'login' ? '请使用学号或工号对应的账号' : '注册后获得学生角色' }}</span>
        </div>

        <el-form
          ref="formRef"
          :model="form"
          :rules="rules"
          label-position="top"
          @keyup.enter="submit"
        >
          <el-form-item label="用户名" prop="username">
            <el-input v-model="form.username" placeholder="如 s_lipeng" size="large" clearable>
              <template #prefix><el-icon><User /></el-icon></template>
            </el-input>
          </el-form-item>

          <el-form-item label="密码" prop="password">
            <el-input v-model="form.password" type="password" show-password placeholder="至少 8 位" size="large">
              <template #prefix><el-icon><Lock /></el-icon></template>
            </el-input>
          </el-form-item>

          <template v-if="mode === 'register'">
            <el-form-item label="姓名" prop="realName">
              <el-input v-model="form.realName" size="large" />
            </el-form-item>
            <el-form-item label="学号" prop="userNo">
              <el-input v-model="form.userNo" size="large" />
            </el-form-item>
            <el-form-item label="邮箱" prop="email">
              <el-input v-model="form.email" size="large" />
            </el-form-item>
            <el-form-item label="院系">
              <el-input v-model="form.dept" size="large" placeholder="如 计算机学院" />
            </el-form-item>
          </template>

          <el-button type="primary" size="large" class="submit" :loading="loading" @click="submit">
            {{ mode === 'login' ? '登录' : '注册并登录' }}
          </el-button>
        </el-form>

        <div class="switch">
          <span class="muted">{{ mode === 'login' ? '还没有账号？' : '已有账号？' }}</span>
          <el-link type="primary" :underline="false" @click="toggleMode">
            {{ mode === 'login' ? '注册' : '返回登录' }}
          </el-link>
        </div>

        <el-divider><span class="muted" style="font-size: 12px">演示账号（密码均为 Lab@123456）</span></el-divider>
        <div class="demo-accounts">
          <el-tag v-for="a in demo" :key="a.u" size="small" class="demo-tag" @click="fill(a.u)">
            {{ a.label }}
          </el-tag>
        </div>
      </el-card>
    </div>
  </div>
</template>

<script setup>
import { reactive, ref } from 'vue'
import { useRouter, useRoute } from 'vue-router'
import { ElMessage } from 'element-plus'
import { authStore } from '../store/auth'

const router = useRouter()
const route = useRoute()
const formRef = ref()
const loading = ref(false)
const mode = ref('login')

const form = reactive({
  username: '',
  password: '',
  realName: '',
  userNo: '',
  email: '',
  dept: ''
})

const rules = {
  username: [{ required: true, message: '请输入用户名', trigger: 'blur' }],
  password: [{ required: true, min: 8, message: '密码至少 8 位', trigger: 'blur' }],
  realName: [{ required: true, message: '请输入姓名', trigger: 'blur' }],
  userNo: [{ required: true, message: '请输入学号', trigger: 'blur' }],
  email: [{ required: true, type: 'email', message: '请输入正确邮箱', trigger: 'blur' }]
}

const demo = [
  { u: 's_lipeng', label: '学生 李鹏' },
  { u: 't_liuwei', label: '教师 刘伟' },
  { u: 'labadmin1', label: '实验室管理员 王磊' },
  { u: 'admin', label: '系统管理员 张明' }
]

function fill(u) {
  form.username = u
  form.password = 'Lab@123456'
  mode.value = 'login'
}

function toggleMode() {
  mode.value = mode.value === 'login' ? 'register' : 'login'
}

async function submit() {
  await formRef.value.validate(async (valid) => {
    if (!valid) return
    loading.value = true
    try {
      if (mode.value === 'register') {
        await authStore.register({
          username: form.username,
          password: form.password,
          realName: form.realName,
          userNo: form.userNo,
          email: form.email,
          dept: form.dept
        })
        ElMessage.success('注册成功，已自动登录')
      }
      const user = await authStore.login({ username: form.username, password: form.password })
      ElMessage.success(`欢迎回来，${user.realName || user.username}`)
      router.push(route.query.redirect || '/dashboard')
    } catch (e) {
      // 错误提示已由 http 拦截器统一处理
    } finally {
      loading.value = false
    }
  })
}
</script>

<style scoped>
.login-page {
  display: flex;
  height: 100vh;
  background: var(--bg);
}

.login-left {
  flex: 1.1;
  background: linear-gradient(150deg, #1c2536 0%, #2b3f66 55%, #2f6feb 100%);
  color: #fff;
  padding: 64px 56px;
  display: flex;
  flex-direction: column;
  justify-content: center;
}

.login-left h1 {
  font-size: 32px;
  line-height: 1.35;
  margin: 0 0 14px;
  letter-spacing: 1px;
}

.login-left .sub {
  color: rgba(255, 255, 255, 0.75);
  margin: 0 0 32px;
  font-size: 14px;
}

.bullets {
  list-style: none;
  padding: 0;
  margin: 0;
  display: flex;
  flex-direction: column;
  gap: 16px;
  max-width: 520px;
}

.bullets li {
  display: flex;
  gap: 10px;
  align-items: flex-start;
  font-size: 13.5px;
  color: rgba(255, 255, 255, 0.86);
  line-height: 1.6;
}

.login-right {
  flex: 0.9;
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 24px;
}

.login-card {
  width: 100%;
  max-width: 400px;
  border-radius: 14px;
  border: 1px solid var(--border);
}

.card-head {
  margin-bottom: 16px;
}

.card-head h2 {
  margin: 0 0 6px;
  font-size: 22px;
}

.submit {
  width: 100%;
  margin-top: 6px;
}

.switch {
  margin-top: 14px;
  text-align: center;
  font-size: 13px;
}

.demo-accounts {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.demo-tag {
  cursor: pointer;
}

@media (max-width: 900px) {
  .login-left {
    display: none;
  }
}
</style>
