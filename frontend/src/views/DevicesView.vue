<template>
  <div>
    <div class="page-card">
      <h3 class="page-title">设备台账</h3>
      <p class="page-desc">按分类与实验室维护设备；报废为不可逆操作</p>

      <div class="toolbar">
        <el-cascader
          v-model="categoryPath"
          :options="categoryTree"
          :props="{ checkStrictly: true, value: 'categoryId', label: 'categoryName', children: 'children', emitPath: false }"
          placeholder="设备分类"
          clearable
          style="width: 200px"
          @change="load"
        />
        <el-select v-model="query.labId" placeholder="实验室" clearable style="width: 180px" @change="load">
          <el-option v-for="l in labs" :key="l.labId" :label="l.labName" :value="l.labId" />
        </el-select>
        <el-select v-model="query.status" placeholder="状态" clearable style="width: 130px" @change="load">
          <el-option v-for="(v, k) in LABELS.deviceStatus" :key="k" :label="v" :value="k" />
        </el-select>
        <el-input v-model="query.keyword" placeholder="名称/编号" clearable style="width: 170px" @keyup.enter="load" />
        <div class="spacer"></div>
        <el-button v-if="authStore.isAdmin" type="primary" :icon="Plus" @click="openCreate">新增设备</el-button>
        <el-button :icon="Refresh" circle @click="load" />
      </div>

      <el-table :data="rows" v-loading="loading" stripe>
        <el-table-column prop="deviceCode" label="设备编号" width="140" />
        <el-table-column prop="deviceName" label="名称" min-width="140" show-overflow-tooltip />
        <el-table-column prop="categoryName" label="分类" width="120" />
        <el-table-column prop="labName" label="所属实验室" min-width="140" show-overflow-tooltip />
        <el-table-column prop="model" label="型号" width="150" show-overflow-tooltip />
        <el-table-column prop="vendor" label="厂商" width="100" />
        <el-table-column label="价格" width="100" align="right">
          <template #default="{ row }">¥{{ Number(row.price || 0).toFixed(2) }}</template>
        </el-table-column>
        <el-table-column label="状态" width="100">
          <template #default="{ row }">
            <el-tag size="small" :type="tagType(row.status)">{{ LABELS.deviceStatus[row.status] || row.status }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column v-if="authStore.isAdmin" label="操作" width="150" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openEdit(row)">编辑</el-button>
            <el-button
              v-if="row.status !== 'SCRAPPED'"
              link
              type="danger"
              @click="scrap(row)"
            >
              报废
            </el-button>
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

    <el-dialog v-model="dialogVisible" :title="form.deviceId ? '编辑设备' : '新增设备'" width="520px">
      <el-form :model="form" label-width="100px">
        <el-form-item label="设备编号" required>
          <el-input v-model="form.deviceCode" :disabled="!!form.deviceId" placeholder="如 DEV-2024-0101" />
        </el-form-item>
        <el-form-item label="设备名称" required>
          <el-input v-model="form.deviceName" />
        </el-form-item>
        <el-form-item label="分类" required>
          <el-cascader
            v-model="form.categoryId"
            :options="categoryTree"
            :props="{ checkStrictly: true, value: 'categoryId', label: 'categoryName', children: 'children', emitPath: false }"
            style="width: 100%"
          />
        </el-form-item>
        <el-form-item label="所属实验室" required>
          <el-select v-model="form.labId" style="width: 100%">
            <el-option v-for="l in labs" :key="l.labId" :label="l.labName" :value="l.labId" />
          </el-select>
        </el-form-item>
        <el-form-item label="型号">
          <el-input v-model="form.model" />
        </el-form-item>
        <el-form-item label="厂商">
          <el-input v-model="form.vendor" />
        </el-form-item>
        <el-form-item label="购置日期">
          <el-date-picker v-model="form.purchaseDate" type="date" value-format="YYYY-MM-DD" style="width: 100%" />
        </el-form-item>
        <el-form-item label="价格(元)">
          <el-input-number v-model="form.price" :min="0" :precision="2" style="width: 100%" />
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model="form.remark" type="textarea" :rows="2" />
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
import { ElMessage, ElMessageBox } from 'element-plus'
import { Plus, Refresh } from '@element-plus/icons-vue'
import { deviceApi, labApi } from '../api'
import { LABELS, tagType } from '../api/http'
import { authStore } from '../store/auth'

const loading = ref(false)
const rows = ref([])
const total = ref(0)
const labs = ref([])
const categoryTree = ref([])
const categoryPath = ref(null)
const query = reactive({ labId: '', status: '', keyword: '', page: 1, size: 10 })

const dialogVisible = ref(false)
const submitting = ref(false)
const form = reactive({
  deviceId: null, deviceCode: '', deviceName: '', categoryId: null, labId: null,
  model: '', vendor: '', purchaseDate: '', price: 0, remark: ''
})

async function load() {
  loading.value = true
  try {
    const data = await deviceApi.page({
      labId: query.labId || undefined,
      categoryId: categoryPath.value || undefined,
      status: query.status || undefined,
      keyword: query.keyword || undefined,
      page: query.page,
      size: query.size
    })
    rows.value = data.records || []
    total.value = data.total || 0
  } finally {
    loading.value = false
  }
}

function openCreate() {
  Object.assign(form, {
    deviceId: null, deviceCode: '', deviceName: '', categoryId: null,
    labId: labs.value[0]?.labId || null, model: '', vendor: '',
    purchaseDate: new Date().toISOString().slice(0, 10), price: 0, remark: ''
  })
  dialogVisible.value = true
}

function openEdit(row) {
  Object.assign(form, row)
  dialogVisible.value = true
}

async function submit() {
  submitting.value = true
  try {
    const payload = { ...form }
    if (payload.deviceId) {
      await deviceApi.update(payload.deviceId, payload)
    } else {
      await deviceApi.create(payload)
    }
    ElMessage.success('已保存')
    dialogVisible.value = false
    await load()
  } finally {
    submitting.value = false
  }
}

async function scrap(row) {
  await ElMessageBox.confirm(
    `确认报废「${row.deviceName}」？报废后不可恢复，且不能再次借用。`,
    '报废设备',
    { type: 'warning', confirmButtonText: '确认报废', cancelButtonText: '取消' }
  )
  await deviceApi.scrap(row.deviceId)
  ElMessage.success('已报废')
  await load()
}

onMounted(async () => {
  const [labData, cats] = await Promise.all([
    labApi.page({ page: 1, size: 100, onlyOpen: false }),
    deviceApi.categories()
  ])
  labs.value = labData.records || []
  categoryTree.value = cats || []
  await load()
})
</script>
