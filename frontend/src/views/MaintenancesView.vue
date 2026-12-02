<template>
  <div class="page-card">
    <h3 class="page-title">设备报修</h3>
    <p class="page-desc">
      状态机：待处理 → 维修中 → 已结单。报修后设备由触发器自动置为「维修中」，结单后恢复「完好」
    </p>

    <div class="toolbar">
      <el-select v-model="query.status" placeholder="状态" clearable style="width: 140px" @change="load">
        <el-option v-for="(v, k) in LABELS.maintenanceStatus" :key="k" :label="v" :value="k" />
      </el-select>
      <div class="spacer"></div>
      <el-button type="primary" :icon="Tools" @click="openReport">我要报修</el-button>
      <el-button :icon="Refresh" circle @click="load" />
    </div>

    <el-table :data="rows" v-loading="loading" stripe>
      <el-table-column prop="maintenanceId" label="工单" width="80" />
      <el-table-column prop="deviceName" label="设备" min-width="140" show-overflow-tooltip />
      <el-table-column prop="deviceCode" label="设备编号" width="140" />
      <el-table-column prop="labName" label="实验室" min-width="130" show-overflow-tooltip />
      <el-table-column label="故障类型" width="110">
        <template #default="{ row }">{{ LABELS.faultType[row.faultType] || row.faultType }}</template>
      </el-table-column>
      <el-table-column prop="faultDesc" label="故障描述" min-width="160" show-overflow-tooltip />
      <el-table-column prop="reporterName" label="报修人" width="90" />
      <el-table-column label="报修时间" width="150">
        <template #default="{ row }">{{ (row.reportTime || '').replace('T', ' ').slice(0, 16) }}</template>
      </el-table-column>
      <el-table-column label="状态" width="96">
        <template #default="{ row }">
          <el-tag size="small" :type="tagType(row.status)">{{ LABELS.maintenanceStatus[row.status] || row.status }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="修复(h)" width="86" align="right">
        <template #default="{ row }">{{ row.fixHours ?? '—' }}</template>
      </el-table-column>
      <el-table-column label="操作" width="150" fixed="right">
        <template #default="{ row }">
          <el-button v-if="row.status === 'REPORTED' && authStore.isAdmin" link type="primary" @click="assign(row)">
            派单
          </el-button>
          <el-button v-if="row.status === 'PROCESSING' && authStore.isAdmin" link type="success" @click="finish(row)">
            结单
          </el-button>
          <span v-if="!authStore.isAdmin" class="muted">—</span>
        </template>
      </el-table-column>
    </el-table>

    <div class="toolbar" style="margin-top: 14px; margin-bottom: 0">
      <div class="spacer"></div>
      <el-pagination
        v-model:current-page="query.page"
        v-model:page-size="query.size"
        :total="total"
        layout="total, prev, pager, next"
        @current-change="load"
      />
    </div>

    <el-dialog v-model="reportVisible" title="设备报修" width="480px">
      <el-form :model="reportForm" label-width="90px">
        <el-form-item label="实验室" required>
          <el-select v-model="labId" style="width: 100%" @change="loadDevices">
            <el-option v-for="l in labs" :key="l.labId" :label="l.labName" :value="l.labId" />
          </el-select>
        </el-form-item>
        <el-form-item label="故障设备" required>
          <el-select v-model="reportForm.deviceId" style="width: 100%" placeholder="请选择设备">
            <el-option
              v-for="d in devices"
              :key="d.deviceId"
              :label="`${d.deviceName}（${d.deviceCode}）`"
              :value="d.deviceId"
              :disabled="d.status === 'SCRAPPED'"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="故障类型" required>
          <el-select v-model="reportForm.faultType" style="width: 100%">
            <el-option v-for="(v, k) in LABELS.faultType" :key="k" :label="v" :value="k" />
          </el-select>
        </el-form-item>
        <el-form-item label="故障描述" required>
          <el-input v-model="reportForm.faultDesc" type="textarea" :rows="3" maxlength="300" show-word-limit placeholder="请描述现象与复现步骤" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="reportVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submitReport">提交报修</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Refresh, Tools } from '@element-plus/icons-vue'
import { maintenanceApi, labApi, deviceApi } from '../api'
import { LABELS, tagType } from '../api/http'
import { authStore } from '../store/auth'

const loading = ref(false)
const rows = ref([])
const total = ref(0)
const query = reactive({ status: '', page: 1, size: 10 })

const reportVisible = ref(false)
const submitting = ref(false)
const labs = ref([])
const devices = ref([])
const labId = ref(null)
const reportForm = reactive({ deviceId: null, faultType: 'HARDWARE', faultDesc: '' })

async function load() {
  loading.value = true
  try {
    const data = await maintenanceApi.page({
      status: query.status || undefined,
      page: query.page,
      size: query.size
    })
    rows.value = data.records || []
    total.value = data.total || 0
  } finally {
    loading.value = false
  }
}

async function loadDevices() {
  const d = await deviceApi.page({ labId: labId.value, page: 1, size: 100 })
  devices.value = d.records || []
}

function openReport() {
  reportForm.deviceId = null
  reportForm.faultType = 'HARDWARE'
  reportForm.faultDesc = ''
  labId.value = labs.value[0]?.labId || null
  loadDevices()
  reportVisible.value = true
}

async function submitReport() {
  if (!reportForm.deviceId) {
    ElMessage.warning('请选择故障设备')
    return
  }
  submitting.value = true
  try {
    await maintenanceApi.report({ ...reportForm })
    ElMessage.success('报修已提交')
    reportVisible.value = false
    await load()
  } finally {
    submitting.value = false
  }
}

async function assign(row) {
  await ElMessageBox.confirm(`确认受理「${row.deviceName}」的报修并派单给本人？`, '派单', {
    type: 'info', confirmButtonText: '确认派单', cancelButtonText: '取消'
  })
  await maintenanceApi.assign(row.maintenanceId, {})
  ElMessage.success('已派单，状态转为维修中')
  await load()
}

async function finish(row) {
  const { value } = await ElMessageBox.prompt('请填写维修费用（元）', '结单', {
    inputPattern: /^\d+(\.\d{1,2})?$/,
    inputErrorMessage: '请输入非负数字，最多两位小数',
    inputValue: '0',
    confirmButtonText: '确认结单',
    cancelButtonText: '取消'
  })
  await maintenanceApi.finish(row.maintenanceId, { cost: value })
  ElMessage.success('已结单，设备状态恢复为完好')
  await load()
}

onMounted(async () => {
  const data = await labApi.page({ page: 1, size: 100, onlyOpen: false })
  labs.value = data.records || []
  await load()
})
</script>
