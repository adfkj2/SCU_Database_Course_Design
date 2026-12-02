<template>
  <div class="page-card">
    <h3 class="page-title">预约审批</h3>
    <p class="page-desc">只展示本人所辖实验室的待审批预约；审批后预约状态由触发器自动同步</p>

    <div class="toolbar">
      <el-select v-model="labId" placeholder="按实验室筛选" clearable style="width: 200px" @change="load">
        <el-option v-for="l in myLabs" :key="l.labId" :label="l.labName" :value="l.labId" />
      </el-select>
      <div class="spacer"></div>
      <el-tag type="warning" effect="plain">待处理 {{ rows.length }} 单</el-tag>
      <el-button :icon="Refresh" circle @click="load" />
    </div>

    <el-empty v-if="!loading && !rows.length" description="没有待审批的预约" />

    <el-table :data="rows" v-loading="loading" stripe>
      <el-table-column prop="reservationId" label="单号" width="80" />
      <el-table-column prop="userName" label="申请人" width="100" />
      <el-table-column prop="labName" label="实验室" min-width="140" show-overflow-tooltip />
      <el-table-column prop="reserveDate" label="日期" width="110" />
      <el-table-column prop="timeRange" label="时段" width="120" />
      <el-table-column prop="attendeeCount" label="人数" width="70" align="right" />
      <el-table-column prop="purpose" label="事由" min-width="150" show-overflow-tooltip />
      <el-table-column label="已等待" width="96" align="right">
        <template #default="{ row }">
          <el-tag size="small" :type="row.pendingDays >= 3 ? 'danger' : 'info'" effect="plain">
            {{ row.pendingDays ?? 0 }} 天
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="160" fixed="right">
        <template #default="{ row }">
          <el-button link type="success" @click="decide(row, 'APPROVED')">通过</el-button>
          <el-button link type="danger" @click="decide(row, 'REJECTED')">拒绝</el-button>
        </template>
      </el-table-column>
    </el-table>
  </div>
</template>

<script setup>
import { onMounted, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Refresh } from '@element-plus/icons-vue'
import { approvalApi, labApi } from '../api'

const loading = ref(false)
const rows = ref([])
const labId = ref('')
const myLabs = ref([])

async function load() {
  loading.value = true
  try {
    rows.value = (await approvalApi.pending({ labId: labId.value || undefined })) || []
  } finally {
    loading.value = false
  }
}

async function decide(row, decision) {
  const { value } = await ElMessageBox.prompt(
    `${decision === 'APPROVED' ? '通过' : '拒绝'} ${row.userName} 在 ${row.labName} ${row.reserveDate} ${row.timeRange} 的预约`,
    decision === 'APPROVED' ? '审批通过' : '审批拒绝',
    {
      inputType: 'textarea',
      inputPlaceholder: '审批意见（可空）',
      inputValidator: (v) => (v || '').length <= 200 || '不超过 200 字',
      confirmButtonText: '确认',
      cancelButtonText: '取消'
    }
  )
  await approvalApi.decide({ reservationId: row.reservationId, decision, comment: value })
  ElMessage.success(decision === 'APPROVED' ? '已通过' : '已拒绝')
  await load()
}

onMounted(async () => {
  const data = await labApi.page({ page: 1, size: 100, onlyOpen: false })
  myLabs.value = data.records || []
  await load()
})
</script>
