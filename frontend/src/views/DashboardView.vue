<template>
  <div>
    <div class="stat-grid section-gap" v-loading="loading">
      <div class="stat-card">
        <div class="label">预约总数（M-1）</div>
        <div class="value">{{ ov.reservationTotal ?? '—' }}</div>
        <div class="hint">待审批 {{ ov.pendingCount ?? 0 }} 单</div>
      </div>
      <div class="stat-card">
        <div class="label">累计使用时长（M-2）</div>
        <div class="value">{{ ov.totalHours ?? '—' }}<span class="unit">h</span></div>
        <div class="hint">按已通过/已完成时段 × 2 小时</div>
      </div>
      <div class="stat-card">
        <div class="label">预约通过率（M-3）</div>
        <div class="value">{{ ov.passRate ?? '—' }}<span class="unit">%</span></div>
        <div class="hint">{{ ov.approvedCnt ?? 0 }} / {{ ov.decidedCnt ?? 0 }}（分母不含待审与取消）</div>
      </div>
      <div class="stat-card">
        <div class="label">设备完好率（M-4）</div>
        <div class="value">{{ ov.intactRate ?? '—' }}<span class="unit">%</span></div>
        <div class="hint">完好 {{ ov.normalCnt ?? 0 }} 台 / 在册 {{ ov.activeCnt ?? 0 }} 台</div>
      </div>
    </div>

    <el-row :gutter="16">
      <el-col :xs="24" :lg="14">
        <div class="page-card section-gap">
          <h3 class="page-title">公告通知</h3>
          <p class="page-desc">来自实验室与设备管理处的最新安排</p>
          <el-empty v-if="!announcements.length" description="暂无公告" :image-size="70" />
          <div v-for="a in announcements" :key="a.announcementId" class="ann">
            <div class="ann-head">
              <el-tag v-if="a.isTop === 1" type="danger" size="small" effect="plain">置顶</el-tag>
              <el-tag size="small" type="info" effect="plain">{{ a.category || '通知' }}</el-tag>
              <span class="ann-title">{{ a.title }}</span>
              <span class="muted ann-time">{{ (a.publishTime || '').replace('T', ' ').slice(0, 16) }}</span>
            </div>
            <div class="ann-body">{{ a.content }}</div>
          </div>
        </div>
      </el-col>

      <el-col :xs="24" :lg="10">
        <div class="page-card section-gap">
          <h3 class="page-title">实验室使用排行</h3>
          <p class="page-desc">按使用时长排序，用于排班与值班安排</p>
          <el-table :data="usage" size="small" :show-header="true">
            <el-table-column prop="labCode" label="编号" width="94" />
            <el-table-column prop="labName" label="实验室" show-overflow-tooltip />
            <el-table-column prop="usedHours" label="时长(h)" width="80" align="right" />
            <el-table-column label="通过率" width="86" align="right">
              <template #default="{ row }">{{ row.passRate }}%</template>
            </el-table-column>
          </el-table>
        </div>
      </el-col>
    </el-row>

    <div class="page-card">
      <h3 class="page-title">预约热力图（星期 × 时段）</h3>
      <p class="page-desc">
        统计窗口 {{ heat.startDate || '—' }} ~ {{ heat.endDate || '—' }}；一单跨两个时段时两个格子各计 1，反映“该时段被占用”
      </p>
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
        <span v-for="s in 5" :key="s" class="swatch" :style="cellStyle(((s - 1) * maxVal()) / 4)"></span>
        <span>热（单格峰值 {{ heat.max ?? 0 }} 单）</span>
      </div>
      <div v-if="peaks.length" class="peaks">
        <span class="muted">高峰时段：</span>
        <el-tag v-for="p in peaks" :key="p.label" size="small" type="warning" effect="plain">
          {{ p.label }} · {{ p.count }} 单（{{ p.share }}%）
        </el-tag>
      </div>
    </div>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { statsApi, announceApi } from '../api'
import { SLOT_LABELS } from '../api/http'

const loading = ref(false)
const ov = ref({})
const usage = ref([])
const heat = ref({ matrix: [], max: 0, peaks: [] })
const peaks = computed(() => heat.value.peaks || [])
const announcements = ref([])
const slotLabels = SLOT_LABELS
const weekNames = ['周一', '周二', '周三', '周四', '周五', '周六', '周日']

function maxVal() {
  return heat.value.max || 1
}

/** 热度着色：越接近峰值颜色越深，与图例一一对应。 */
function cellStyle(v) {
  const ratio = Math.min(v / maxVal(), 1)
  const light = 96 - ratio * 46
  return {
    background: `hsl(215, ${30 + ratio * 55}%, ${light}%)`,
    color: ratio > 0.55 ? '#fff' : '#1f2937'
  }
}

onMounted(async () => {
  loading.value = true
  try {
    const [o, u, h, a] = await Promise.all([
      statsApi.overview(),
      statsApi.labs(),
      statsApi.heatmap(),
      announceApi.page({ page: 1, size: 4 })
    ])
    ov.value = o || {}
    usage.value = (u || []).slice(0, 6)
    heat.value = h || { matrix: [], max: 0, peaks: [] }
    announcements.value = a?.records || []
  } catch (e) {
    // 学生无统计权限时此处会 403，页面其余部分仍可正常使用
  } finally {
    loading.value = false
  }
})
</script>

<style scoped>
.unit {
  font-size: 14px;
  font-weight: 500;
  margin-left: 2px;
  color: var(--text-muted);
}

.ann {
  padding: 10px 0;
  border-bottom: 1px dashed var(--border);
}

.ann:last-child {
  border-bottom: none;
}

.ann-head {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}

.ann-title {
  font-weight: 600;
}

.ann-time {
  margin-left: auto;
  font-size: 12px;
}

.ann-body {
  color: var(--text-muted);
  font-size: 13px;
  margin-top: 6px;
  line-height: 1.7;
}

.peaks {
  margin-top: 12px;
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}
</style>
