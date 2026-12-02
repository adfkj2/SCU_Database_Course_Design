<template>
  <div class="page-card">
    <h3 class="page-title">公告通知</h3>
    <p class="page-desc">系统管理员可发布与编辑公告，其余角色只读</p>

    <div class="toolbar">
      <div class="spacer"></div>
      <el-button v-if="authStore.isSysAdmin" type="primary" :icon="Plus" @click="openCreate">发布公告</el-button>
      <el-button :icon="Refresh" circle @click="load" />
    </div>

    <el-empty v-if="!loading && !rows.length" description="暂无公告" />

    <div v-for="a in rows" :key="a.announcementId" class="ann-card">
      <div class="ann-head">
        <el-tag v-if="a.isTop === 1" type="danger" size="small">置顶</el-tag>
        <el-tag size="small" type="info" effect="plain">{{ a.category || '通知' }}</el-tag>
        <span class="ann-title">{{ a.title }}</span>
        <span class="muted">{{ (a.publishTime || '').replace('T', ' ').slice(0, 16) }}</span>
        <span class="muted">· {{ a.publisherName || '系统' }}</span>
        <div class="spacer"></div>
        <el-button v-if="authStore.isSysAdmin" link type="primary" @click="openEdit(a)">编辑</el-button>
      </div>
      <div class="ann-body">{{ a.content }}</div>
    </div>

    <div class="toolbar" style="margin-top: 14px; margin-bottom: 0">
      <div class="spacer"></div>
      <el-pagination
        v-model:current-page="page"
        v-model:page-size="size"
        :total="total"
        layout="total, prev, pager, next"
        @current-change="load"
      />
    </div>

    <el-dialog v-model="dialogVisible" :title="form.announcementId ? '编辑公告' : '发布公告'" width="560px">
      <el-form :model="form" label-width="80px">
        <el-form-item label="标题" required>
          <el-input v-model="form.title" maxlength="100" show-word-limit />
        </el-form-item>
        <el-form-item label="分类">
          <el-select v-model="form.category" style="width: 100%">
            <el-option label="通知" value="通知" />
            <el-option label="维护安排" value="维护安排" />
            <el-option label="制度说明" value="制度说明" />
            <el-option label="紧急" value="紧急" />
          </el-select>
        </el-form-item>
        <el-form-item label="置顶">
          <el-switch v-model="form.isTop" :active-value="1" :inactive-value="0" />
        </el-form-item>
        <el-form-item label="内容" required>
          <el-input v-model="form.content" type="textarea" :rows="5" maxlength="1000" show-word-limit />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submit">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { Plus, Refresh } from '@element-plus/icons-vue'
import { announceApi } from '../api'
import { authStore } from '../store/auth'

const loading = ref(false)
const rows = ref([])
const total = ref(0)
const page = ref(1)
const size = ref(10)

const dialogVisible = ref(false)
const submitting = ref(false)
const form = reactive({ announcementId: null, title: '', category: '通知', isTop: 0, content: '' })

async function load() {
  loading.value = true
  try {
    const data = await announceApi.page({ page: page.value, size: size.value })
    rows.value = data.records || []
    total.value = data.total || 0
  } finally {
    loading.value = false
  }
}

function openCreate() {
  Object.assign(form, { announcementId: null, title: '', category: '通知', isTop: 0, content: '' })
  dialogVisible.value = true
}

function openEdit(a) {
  Object.assign(form, a)
  dialogVisible.value = true
}

async function submit() {
  if (!form.title.trim() || !form.content.trim()) {
    ElMessage.warning('标题与内容不能为空')
    return
  }
  submitting.value = true
  try {
    if (form.announcementId) {
      await announceApi.update(form.announcementId, { ...form })
    } else {
      await announceApi.create({ ...form })
    }
    ElMessage.success('已保存')
    dialogVisible.value = false
    await load()
  } finally {
    submitting.value = false
  }
}

onMounted(load)
</script>

<style scoped>
.ann-card {
  border: 1px solid var(--border);
  border-radius: 8px;
  padding: 14px 16px;
  margin-bottom: 12px;
}

.ann-head {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}

.ann-title {
  font-weight: 600;
  font-size: 15px;
}

.ann-body {
  margin-top: 8px;
  color: var(--text-muted);
  line-height: 1.75;
  white-space: pre-wrap;
}
</style>
