<template>
  <div class="page-card">
    <h3 class="page-title">{{ authStore.isAdmin ? '预约管理' : '我的预约' }}</h3>

    <div class="toolbar">
      <el-select v-model="query.status" placeholder="状态" clearable style="width: 150px" @change="load">
        <el-option v-for="(v, k) in LABELS.reservationStatus" :key="k" :label="v" :value="k" />
      </el-select>
      <el-date-picker
        v-model="range"
        type="daterange"
        value-format="YYYY-MM-DD"
        start-placeholder="开始日期"
        end-placeholder="结束日期"
        style="width: 260px"
        @change="load"
      />
      <div class="spacer"></div>
      <el-button :icon="Refresh" circle @click="load" />
    </div>

    <el-table :data="rows" v-loading="loading" stripe>
      <el-table-column prop="reservationId" label="单号" width="80" />
      <el-table-column prop="labName" label="实验室" min-width="140" show-overflow-tooltip />
      <el-table-column prop="reserveDate" label="日期" width="110" />
      <el-table-column prop="timeRange" label="时段" width="120" />
      <el-table-column prop="purpose" label="事由" min-width="160" show-overflow-tooltip />
      <el-table-column prop="attendeeCount" label="人数" width="70" align="right" />
      <el-table-column label="状态" width="100">
        <template #default="{ row }">
          <el-tag size="small" :type="tagType(row.status)">{{ LABELS.reservationStatus[row.status] || row.status }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="190" fixed="right">
        <template #default="{ row }">
          <el-button
            v-if="canEdit(row)"
            link
            type="primary"
            @click="openReschedule(row)"
          >
            改期
          </el-button>
          <el-button
            v-if="canEdit(row)"
            link
            type="danger"
            @click="cancel(row)"
          >
            取消
          </el-button>
          <el-button v-if="canFinish(row)" link type="success" @click="finish(row)">核销</el-button>
          <span v-if="!canEdit(row) && !canFinish(row)" class="muted">—</span>
        </template>
      </el-table-column>
    </el-table>

    <div class="toolbar" style="margin-top: 14px; margin-bottom: 0">
      <div class="spacer"></div>
      <el-pagination
        v-model:current-page="query.page"
        v-model:page-size="query.size"
        :total="total"
        :page-sizes="[10, 20, 50]"
        layout="total, sizes, prev, pager, next"
        @current-change="load"
        @size-change="load"
      />
    </div>

    <el-dialog v-model="dialogVisible" title="预约改期" width="460px">
      <el-alert
        type="info"
        :closable="false"
        show-icon
        title="改期后预约回到待审批状态，需重新审批"
        style="margin-bottom: 14px"
      />
      <el-form :model="form" label-width="90px">
        <el-form-item label="新日期">
          <el-date-picker v-model="form.reserveDate" type="date" value-format="YYYY-MM-DD" :disabled-date="disabledDate" style="width: 100%" />
        </el-form-item>
        <el-form-item label="起始时段">
          <el-select v-model="form.startSlot" style="width: 100%">
            <el-option v-for="(label, s) in SLOT_LABELS" :key="s" :label="`第${s}时段 ${label}`" :value="Number(s)" />
          </el-select>
        </el-form-item>
        <el-form-item label="结束时段">
          <el-select v-model="form.endSlot" style="width: 100%">
            <el-option v-for="(label, s) in SLOT_LABELS" :key="s" :label="`第${s}时段 ${label}`" :value="Number(s)" />
          </el-select>
        </el-form-item>
        <el-form-item label="事由">
          <el-input v-model="form.purpose" type="textarea" :rows="2" maxlength="200" />
        </el-form-item>
        <el-form-item label="人数">
          <el-input-number v-model="form.attendeeCount" :min="1" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submitReschedule">确认改期</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Refresh } from '@element-plus/icons-vue'
import { reservationApi } from '../api'
import { LABELS, SLOT_LABELS, tagType } from '../api/http'
import { authStore } from '../store/auth'

const loading = ref(false)
const rows = ref([])
const total = ref(0)
const range = ref([])
const query = reactive({ status: '', page: 1, size: 10 })

const dialogVisible = ref(false)
const submitting = ref(false)
const editing = ref(null)
const form = reactive({ reserveDate: '', startSlot: 1, endSlot: 1, purpose: '', attendeeCount: 1 })

function disabledDate(d) {
  const today = new Date()
  today.setHours(0, 0, 0, 0)
  return d < today || d > new Date(today.getTime() + 14 * 86400000)
}

async function load() {
  loading.value = true
  try {
    const data = await reservationApi.page({
      status: query.status || undefined,
      startDate: range.value?.[0],
      endDate: range.value?.[1],
      page: query.page,
      size: query.size
    })
    rows.value = data.records || []
    total.value = data.total || 0
  } finally {
    loading.value = false
  }
}

function openReschedule(row) {
  editing.value = row
  form.reserveDate = row.reserveDate
  form.startSlot = row.startSlot
  form.endSlot = row.endSlot
  form.purpose = row.purpose
  form.attendeeCount = row.attendeeCount
  dialogVisible.value = true
}

function canEdit(row) {
  return row.userId === authStore.state.user?.userId && ['PENDING', 'APPROVED'].includes(row.status)
}

function canFinish(row) {
  return authStore.isAdmin && row.status === 'APPROVED'
}

async function submitReschedule() {
  submitting.value = true
  try {
    await reservationApi.reschedule(editing.value.reservationId, {
      labId: editing.value.labId,
      reserveDate: form.reserveDate,
      startSlot: form.startSlot,
      endSlot: form.endSlot,
      purpose: form.purpose,
      attendeeCount: form.attendeeCount
    })
    ElMessage.success('改期成功，已重新进入待审批')
    dialogVisible.value = false
    await load()
  } catch (e) {
    // 冲突提示由拦截器给出
  } finally {
    submitting.value = false
  }
}

async function cancel(row) {
  await ElMessageBox.confirm(
    `确认取消 ${row.labName} ${row.reserveDate} ${row.timeRange} 的预约？`,
    '取消预约',
    { type: 'warning', confirmButtonText: '确认取消', cancelButtonText: '再想想' }
  )
  await reservationApi.cancel(row.reservationId)
  ElMessage.success('已取消')
  await load()
}

async function finish(row) {
  await ElMessageBox.confirm(
    `确认核销 ${row.labName} ${row.reserveDate} ${row.timeRange} 的预约？`,
    '核销预约',
    { type: 'warning', confirmButtonText: '确认核销', cancelButtonText: '返回' }
  )
  await reservationApi.finish(row.reservationId)
  ElMessage.success('已核销')
  await load()
}

onMounted(load)
</script>
