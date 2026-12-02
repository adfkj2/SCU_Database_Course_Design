<template>
  <div>
    <div class="page-card">
      <h3 class="page-title">实验室列表</h3>
      <p class="page-desc">选择日期查看时段占用情况，空闲时段可直接提交预约</p>

      <div class="toolbar">
        <el-select v-model="query.building" placeholder="楼栋" clearable style="width: 120px" @change="load">
          <el-option label="A座" value="A座" />
          <el-option label="B座" value="B座" />
          <el-option label="C座" value="C座" />
          <el-option label="D座" value="D座" />
        </el-select>
        <el-select v-model="query.labType" placeholder="类型" clearable style="width: 150px" @change="load">
          <el-option v-for="(v, k) in LABELS.labType" :key="k" :label="v" :value="k" />
        </el-select>
        <el-input-number v-model="query.minCapacity" :min="0" :step="10" placeholder="最小容量" style="width: 140px" @change="load" />
        <el-checkbox v-model="query.onlyOpen" @change="load">仅看开放中</el-checkbox>
        <div class="spacer"></div>
        <el-button :icon="Refresh" circle @click="load" />
      </div>

      <el-table :data="rows" v-loading="loading" stripe>
        <el-table-column prop="labCode" label="实验室编号" width="130" />
        <el-table-column prop="labName" label="名称" min-width="150" show-overflow-tooltip />
        <el-table-column label="位置" width="120">
          <template #default="{ row }">{{ row.building }} {{ row.roomNo }}</template>
        </el-table-column>
        <el-table-column prop="capacity" label="容量" width="80" align="right" />
        <el-table-column label="类型" width="120">
          <template #default="{ row }">
            <el-tag size="small" effect="plain">{{ LABELS.labType[row.labType] || row.labType }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="开放时间" width="150">
          <template #default="{ row }">{{ (row.openStart || '').slice(0, 5) }} - {{ (row.openEnd || '').slice(0, 5) }}</template>
        </el-table-column>
        <el-table-column prop="managerName" label="负责人" width="100" />
        <el-table-column label="状态" width="90">
          <template #default="{ row }">
            <el-tag size="small" :type="row.status === 1 ? 'success' : 'info'">
              {{ row.status === 1 ? '开放' : '停用' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="120" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openSlots(row)">查看时段</el-button>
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
    </div>

    <!-- 时段选择 -->
    <el-dialog v-model="slotVisible" :title="`${current?.labName || ''} · 时段占用`" width="640px">
      <div class="toolbar">
        <span class="muted">选择日期</span>
        <el-date-picker v-model="date" type="date" value-format="YYYY-MM-DD" :disabled-date="disabledDate" style="width: 170px" @change="loadSlots" />
        <div class="spacer"></div>
        <el-tag size="small" type="success" effect="plain">空闲</el-tag>
        <el-tag size="small" type="danger" effect="plain">已占用</el-tag>
        <el-tag size="small" type="info" effect="plain">不开放</el-tag>
      </div>

      <el-row :gutter="10">
        <el-col v-for="s in slots" :key="s.slot" :span="8">
          <div
            class="slot-box"
            :class="s.state.toLowerCase()"
            @click="pickSlot(s)"
          >
            <div class="slot-name">第 {{ s.slot }} 时段</div>
            <div class="slot-time">{{ s.label }}</div>
            <div class="slot-state">{{ stateText(s.state) }}</div>
          </div>
        </el-col>
      </el-row>

      <el-divider content-position="left">提交预约</el-divider>

      <el-form :model="form" label-width="90px">
        <el-form-item label="使用时段">
          <el-input :model-value="rangeText" readonly placeholder="点击上方空闲时段选择" />
        </el-form-item>
        <el-form-item label="使用事由" required>
          <el-input v-model="form.purpose" type="textarea" :rows="2" maxlength="200" show-word-limit placeholder="如：数据结构课程实验" />
        </el-form-item>
        <el-form-item label="使用人数" required>
          <el-input-number v-model="form.attendeeCount" :min="1" :max="current?.capacity || 999" />
          <span class="muted" style="margin-left: 10px">不超过容量 {{ current?.capacity }}</span>
        </el-form-item>
        <el-form-item label="借用设备">
          <el-select v-model="form.deviceIds" multiple clearable placeholder="可选，仅列出本室设备" style="width: 100%">
            <el-option
              v-for="d in devices"
              :key="d.deviceId"
              :label="`${d.deviceName}（${d.deviceCode}）`"
              :value="d.deviceId"
              :disabled="d.status === 'SCRAPPED'"
            />
          </el-select>
        </el-form-item>
      </el-form>

      <template #footer>
        <el-button @click="slotVisible = false">关闭</el-button>
        <el-button type="primary" :loading="submitting" :disabled="!form.startSlot" @click="submit">
          提交预约
        </el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { Refresh } from '@element-plus/icons-vue'
import { labApi, deviceApi, reservationApi } from '../api'
import { LABELS } from '../api/http'

const loading = ref(false)
const rows = ref([])
const total = ref(0)
const query = reactive({ building: '', labType: '', minCapacity: undefined, onlyOpen: true, page: 1, size: 10 })

const slotVisible = ref(false)
const current = ref(null)
const slots = ref([])
const date = ref(new Date(Date.now() + 86400000).toISOString().slice(0, 10))
const devices = ref([])
const submitting = ref(false)

const form = reactive({ startSlot: null, endSlot: null, purpose: '', attendeeCount: 1, deviceIds: [] })

const rangeText = computed(() => {
  if (!form.startSlot) return ''
  const a = slots.value.find((s) => s.slot === form.startSlot)
  const b = slots.value.find((s) => s.slot === form.endSlot)
  return `${a?.label || ''} ~ ${b?.label || ''}（共 ${form.endSlot - form.startSlot + 1} 个时段）`
})

function stateText(s) {
  return { FREE: '空闲', OCCUPIED: '已占用', OUT_OF_WINDOW: '不开放' }[s] || s
}

function disabledDate(d) {
  const today = new Date()
  today.setHours(0, 0, 0, 0)
  const max = new Date(today.getTime() + 14 * 86400000)
  return d < today || d > max
}

async function load() {
  loading.value = true
  try {
    const data = await labApi.page({
      building: query.building || undefined,
      labType: query.labType || undefined,
      minCapacity: query.minCapacity || undefined,
      onlyOpen: query.onlyOpen,
      page: query.page,
      size: query.size
    })
    rows.value = data.records || []
    total.value = data.total || 0
  } finally {
    loading.value = false
  }
}

async function openSlots(lab) {
  current.value = lab
  slotVisible.value = true
  form.startSlot = null
  form.endSlot = null
  form.purpose = ''
  form.attendeeCount = 1
  form.deviceIds = []
  await loadSlots()
  try {
    const d = await deviceApi.page({ labId: lab.labId, page: 1, size: 100 })
    devices.value = d.records || []
  } catch (e) {
    devices.value = []
  }
}

async function loadSlots() {
  if (!current.value) return
  slots.value = (await labApi.availability(current.value.labId, date.value)) || []
}

/** 点击空闲时段：第一次选起点，第二次选终点（跨 2 个连续时段）。 */
function pickSlot(s) {
  if (s.state !== 'FREE') {
    ElMessage.info(s.state === 'OCCUPIED' ? '该时段已被预约' : '该时段不在实验室开放时间内')
    return
  }
  if (!form.startSlot || (form.startSlot && form.endSlot)) {
    form.startSlot = s.slot
    form.endSlot = s.slot
    return
  }
  const lo = Math.min(form.startSlot, s.slot)
  const hi = Math.max(form.startSlot, s.slot)
  if (hi - lo + 1 > 2) {
    ElMessage.warning('单次预约不得超过 2 个连续时段')
    form.startSlot = s.slot
    form.endSlot = s.slot
    return
  }
  const blocked = slots.value.some((x) => x.slot >= lo && x.slot <= hi && x.state !== 'FREE')
  if (blocked) {
    ElMessage.warning('所选区间内有不可用时段')
    return
  }
  form.startSlot = lo
  form.endSlot = hi
}

async function submit() {
  if (!form.purpose.trim()) {
    ElMessage.warning('请填写使用事由')
    return
  }
  submitting.value = true
  try {
    await reservationApi.create({
      labId: current.value.labId,
      reserveDate: date.value,
      startSlot: form.startSlot,
      endSlot: form.endSlot,
      purpose: form.purpose,
      attendeeCount: form.attendeeCount,
      deviceIds: form.deviceIds.length ? form.deviceIds : undefined
    })
    ElMessage.success('预约已提交，等待管理员审批')
    form.startSlot = null
    form.endSlot = null
    form.purpose = ''
    await loadSlots()
  } catch (e) {
    // 冲突等错误已由拦截器提示
  } finally {
    submitting.value = false
  }
}

onMounted(load)
</script>

<style scoped>
.slot-box {
  border: 1px solid var(--border);
  border-radius: 8px;
  padding: 12px;
  text-align: center;
  cursor: pointer;
  margin-bottom: 10px;
  transition: all 0.15s ease;
  user-select: none;
}

.slot-box.free {
  background: #f2fbf4;
  border-color: #b7e4c2;
}

.slot-box.free:hover {
  box-shadow: 0 0 0 2px #7ccb90 inset;
}

.slot-box.occupied {
  background: #fdf0ef;
  border-color: #f5c2c0;
  cursor: not-allowed;
}

.slot-box.out_of_window {
  background: #f5f6f8;
  color: var(--text-muted);
  cursor: not-allowed;
}

.slot-name {
  font-weight: 600;
}

.slot-time {
  font-size: 12px;
  color: var(--text-muted);
  margin: 2px 0;
}

.slot-state {
  font-size: 12px;
}
</style>
