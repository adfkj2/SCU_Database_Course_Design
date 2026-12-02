<template>
  <div>
    <el-row :gutter="16">
      <el-col :xs="24" :lg="14">
        <div class="page-card section-gap">
          <h3 class="page-title">特色分析一 · 预约热力图</h3>
          <p class="page-desc">按「星期 × 时段」统计被占用次数，用于识别高峰并支撑排班决策</p>

          <div class="toolbar">
            <el-select v-model="labId" placeholder="全部实验室" clearable style="width: 200px" @change="loadHeat">
              <el-option v-for="l in labs" :key="l.labId" :label="l.labName" :value="l.labId" />
            </el-select>
            <div class="spacer"></div>
            <span class="muted">{{ heat.startDate }} ~ {{ heat.endDate }}</span>
          </div>

          <div class="heat-wrap">
            <table class="heat-table">
              <thead>
                <tr>
                  <th></th>
                  <th v-for="c in 6" :key="c">第{{ c }}时段<br /><span class="muted">{{ slotLabels[c] }}</span></th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="(row, i) in heat.matrix" :key="i">
                  <td class="rowhead">{{ weekNames[i] }}</td>
                  <td
                    v-for="(v, j) in row"
                    :key="j"
                    class="heat-cell"
                    :style="cellStyle(v)"
                    :title="`${weekNames[i]} 第${j + 1}时段：${v} 单`"
                  >
                    {{ v }}
                  </td>
                </tr>
              </tbody>
            </table>
          </div>

          <div class="legend">
            <span>冷</span>
            <span v-for="s in 5" :key="s" class="swatch" :style="cellStyle(((s - 1) * (heat.max || 1)) / 4)"></span>
            <span>热（峰值 {{ heat.max ?? 0 }} 单）</span>
          </div>

          <el-divider content-position="left">高峰结论（TOP5）</el-divider>
          <el-table :data="heat.peaks || []" size="small">
            <el-table-column type="index" label="#" width="48" />
            <el-table-column prop="label" label="时段" />
            <el-table-column prop="count" label="占用次数" width="100" align="right" />
            <el-table-column prop="share" label="占比(%)" width="100" align="right" />
          </el-table>
        </div>
      </el-col>

      <el-col :xs="24" :lg="10">
        <div class="page-card section-gap">
          <h3 class="page-title">特色分析二 · 设备故障排行</h3>
          <p class="page-desc">按故障次数排序，同时给出平均修复时长（未结单不计入分母）</p>
          <el-table :data="faultRanking" size="small" v-loading="loadingRank">
            <el-table-column type="index" label="#" width="44" />
            <el-table-column prop="deviceName" label="设备" min-width="120" show-overflow-tooltip />
            <el-table-column prop="categoryName" label="分类" width="94" />
            <el-table-column prop="faultCount" label="故障" width="66" align="right" />
            <el-table-column label="平均修复" width="94" align="right">
              <template #default="{ row }">{{ row.avgFixHours ?? '—' }} h</template>
            </el-table-column>
          </el-table>
        </div>

        <div class="page-card">
          <h3 class="page-title">故障月度趋势</h3>
          <p class="page-desc">近 6 个月故障单量与维修支出</p>
          <div class="bars">
            <div v-for="m in faultTrend" :key="m.month" class="bar-item">
              <span class="bar-val">{{ m.faultCount }}</span>
              <div class="bar" :style="{ height: barHeight(m.faultCount) }"></div>
              <span class="bar-label">{{ m.month.slice(5) }}月</span>
            </div>
          </div>
          <el-divider style="margin: 8px 0" />
          <div class="muted" style="font-size: 12px">
            累计维修支出 ¥{{ totalCost }}；最近一个月 {{ lastMonth?.month || '—' }} 共 {{ lastMonth?.faultCount ?? 0 }} 单
          </div>
        </div>
      </el-col>
    </el-row>
  </div>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import { statsApi, labApi } from '../api'
import { SLOT_LABELS } from '../api/http'

const labs = ref([])
const labId = ref('')
const heat = ref({ matrix: [], max: 0, peaks: [], startDate: '', endDate: '' })
const faultRanking = ref([])
const faultTrend = ref([])
const loadingRank = ref(false)
const slotLabels = SLOT_LABELS
const weekNames = ['周一', '周二', '周三', '周四', '周五', '周六', '周日']

const totalCost = computed(() =>
  faultTrend.value.reduce((s, m) => s + Number(m.totalCost || 0), 0).toFixed(2)
)
const lastMonth = computed(() => faultTrend.value[faultTrend.value.length - 1])

function cellStyle(v) {
  const ratio = Math.min(v / (heat.value.max || 1), 1)
  return {
    background: `hsl(215, ${30 + ratio * 55}%, ${96 - ratio * 46}%)`,
    color: ratio > 0.55 ? '#fff' : '#1f2937'
  }
}

function barHeight(v) {
  const max = Math.max(...faultTrend.value.map((m) => m.faultCount || 0), 1)
  return `${Math.max((v / max) * 110, 3)}px`
}

async function loadHeat() {
  heat.value = (await statsApi.heatmap(labId.value ? { labId: labId.value } : {})) || heat.value
}

onMounted(async () => {
  const [labData, h, r, t] = await Promise.all([
    labApi.page({ page: 1, size: 100, onlyOpen: false }),
    statsApi.heatmap(),
    statsApi.faultRanking(10),
    statsApi.faultTrend()
  ])
  labs.value = labData.records || []
  heat.value = h || heat.value
  faultRanking.value = r || []
  faultTrend.value = t || []
})
</script>
