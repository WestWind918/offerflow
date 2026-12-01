<template>
  <div class="page">
    <div class="toolbar">
      <h2>投递看板</h2>
      <div>
        <el-button @click="$router.push('/applications')">列表视图</el-button>
        <el-button @click="$router.push('/catalog')">岗位管理</el-button>
        <el-button @click="$router.push('/notifications')">通知解析</el-button>
        <el-button @click="$router.push('/resume')">简历管理</el-button>
      </div>
    </div>

    <!-- 上周进展：近 7 天新增 + 状态变化，无动静的不出现 -->
    <el-card v-if="weekly && (weekly.newApplications.length || weekly.changes.length)" class="weekly" shadow="never">
      <template #header><span class="col-title">上周进展</span></template>
      <div v-if="weekly.newApplications.length" class="wk-group">
        <div class="wk-label">新增投递（{{ weekly.newApplications.length }}）</div>
        <div v-for="n in weekly.newApplications" :key="'n' + n.applicationId" class="wk-item">
          <el-tag size="small" type="success">新</el-tag>
          <span>{{ n.company }} · {{ n.position }}</span>
          <span class="wk-time">{{ n.createdAt }}</span>
        </div>
      </div>
      <div v-if="weekly.changes.length" class="wk-group">
        <div class="wk-label">进展变化（{{ weekly.changes.length }}）</div>
        <div v-for="c in weekly.changes" :key="'c' + c.applicationId" class="wk-item">
          <el-tag size="small">{{ labelOf(c.fromStatus) }} → {{ labelOf(c.toStatus) }}</el-tag>
          <span>{{ c.company }} · {{ c.position }}</span>
          <span v-if="c.transitionCount > 1" class="wk-remark">本周流转 {{ c.transitionCount }} 次</span>
          <span v-if="c.remark" class="wk-remark">（{{ c.remark }}）</span>
          <span class="wk-time">{{ c.at }}</span>
        </div>
      </div>
    </el-card>

    <!-- 漏斗统计 -->
    <el-card class="funnel" shadow="never">
      <template #header><span class="col-title">投递漏斗</span></template>
      <div v-for="f in funnel" :key="f.stage" class="funnel-row">
        <span class="funnel-name">{{ labelOf(f.stage) }}</span>
        <div class="funnel-track">
          <div class="funnel-bar" :style="{ width: barWidth(f.reached) }">
            <span class="funnel-count">{{ f.reached }}</span>
          </div>
        </div>
        <span class="funnel-pct">
          <template v-if="f.convPct !== null">上级转化 {{ f.convPct }}%</template>
          <template v-else>—</template>
        </span>
      </div>
    </el-card>

    <p class="hint">拖拽卡片到其他列即触发状态流转，非法流转会被后端拒绝并提示</p>
    <div class="board">
      <el-card
        v-for="s in statuses"
        :key="s.name"
        class="column"
        :class="{ 'drop-over': dragOver === s.name }"
        shadow="never"
        @dragover.prevent="dragOver = s.name"
        @dragleave="dragOver === s.name && (dragOver = '')"
        @drop="onDrop(s.name)"
      >
        <template #header>
          <span class="col-title">{{ s.label }}（{{ group(s.name).length }}）</span>
        </template>
        <div
          v-for="app in group(s.name)"
          :key="app.id"
          class="cell"
          draggable="true"
          @dragstart="dragging = app"
          @dragend="dragging = null; dragOver = ''"
        >
          <div>{{ catalog?.positionLabel(app.positionId) ?? `岗位 #${app.positionId}` }}</div>
          <div class="time">{{ app.nextActionDeadline ?? '' }}</div>
        </div>
      </el-card>
    </div>
  </div>
</template>

<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { loadCatalog, type Catalog } from '../api/catalog'
import { fetchFunnel, fetchWeekly, type FunnelStage, type WeeklySummary } from '../api/stats'
import {
  fetchApplications,
  fetchStatuses,
  transitionApplication,
  type Application,
  type AppStatus
} from '../api/application'

const statuses = ref<AppStatus[]>([])
const apps = ref<Application[]>([])
const catalog = ref<Catalog | null>(null)
const funnel = ref<FunnelStage[]>([])
const weekly = ref<WeeklySummary | null>(null)

const dragging = ref<Application | null>(null)
const dragOver = ref('')

function labelOf(name: string) {
  return statuses.value.find((s) => s.name === name)?.label ?? name
}

function group(name: string) {
  return apps.value.filter((a) => a.status === name)
}

function barWidth(reached: number) {
  const max = Math.max(...funnel.value.map((f) => f.reached), 1)
  return `${Math.max((reached / max) * 100, reached > 0 ? 8 : 2)}%`
}

async function onDrop(target: string) {
  dragOver.value = ''
  const app = dragging.value
  dragging.value = null
  if (!app || app.status === target) return
  try {
    await transitionApplication(app.id, { toStatus: target })
    ElMessage.success(`已流转：${labelOf(app.status)} → ${labelOf(target)}`)
  } catch {
    // 非法流转等错误已由 axios 拦截器弹提示，这里只需刷新回正
  } finally {
    await load()
    weekly.value = await fetchWeekly()
  }
}

async function load() {
  const data = await fetchApplications({ pageNo: 1, pageSize: 200 })
  apps.value = data.records
}

onMounted(async () => {
  const [s, cat, f, w] = await Promise.all([
    fetchStatuses(), loadCatalog(), fetchFunnel(), fetchWeekly()
  ])
  statuses.value = s.statuses
  catalog.value = cat
  funnel.value = f
  weekly.value = w
  load()
})
</script>

<style scoped>
.page {
  padding: 24px;
}
.toolbar {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 16px;
}
.toolbar h2 {
  margin: 0;
}
.hint {
  color: #909399;
  font-size: 13px;
  margin: 12px 0;
}
.funnel {
  margin-bottom: 8px;
}
.weekly {
  margin-bottom: 8px;
}
.wk-group {
  margin-bottom: 8px;
}
.wk-label {
  font-size: 13px;
  font-weight: 600;
  color: #303133;
  margin-bottom: 4px;
}
.wk-item {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 13px;
  color: #606266;
  padding: 3px 0;
}
.wk-remark {
  color: #909399;
}
.wk-time {
  margin-left: auto;
  color: #c0c4cc;
  font-size: 12px;
}
.funnel-row {
  display: flex;
  align-items: center;
  gap: 12px;
  margin: 6px 0;
}
.funnel-name {
  width: 70px;
  font-size: 13px;
  color: #606266;
}
.funnel-track {
  flex: 1;
}
.funnel-bar {
  background: linear-gradient(90deg, #409eff, #79bbff);
  border-radius: 4px;
  height: 20px;
  display: flex;
  align-items: center;
  min-width: 24px;
}
.funnel-count {
  color: #fff;
  font-size: 12px;
  padding-left: 8px;
}
.funnel-pct {
  width: 110px;
  font-size: 12px;
  color: #909399;
  text-align: right;
}
.board {
  display: flex;
  gap: 12px;
  align-items: flex-start;
  overflow-x: auto;
}
.column {
  flex: 1;
  min-width: 160px;
}
.column.drop-over :deep(.el-card__body) {
  background: #ecf5ff;
}
.col-title {
  font-weight: 600;
  font-size: 14px;
}
.cell {
  background: #fff;
  border: 1px solid #ebeef5;
  border-radius: 6px;
  padding: 8px 10px;
  margin-bottom: 8px;
  cursor: grab;
  font-size: 13px;
}
.cell:active {
  cursor: grabbing;
}
.time {
  color: #e6a23c;
  font-size: 12px;
  margin-top: 4px;
}
</style>
