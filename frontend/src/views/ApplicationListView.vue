<template>
  <div class="page">
    <div class="toolbar">
      <h2>投递记录</h2>
      <div>
        <el-select v-model="statusFilter" clearable placeholder="按状态筛选" style="width: 160px" @change="load">
          <el-option v-for="s in statuses" :key="s.name" :label="s.label" :value="s.name" />
        </el-select>
        <el-button type="primary" @click="openCreate">新建投递</el-button>
        <el-button @click="$router.push('/board')">看板视图</el-button>
        <el-button @click="$router.push('/catalog')">岗位管理</el-button>
        <el-button @click="$router.push('/notifications')">通知解析</el-button>
        <el-button @click="$router.push('/resume')">简历管理</el-button>
      </div>
    </div>

    <el-table :data="rows" v-loading="loading" border>
      <el-table-column prop="id" label="ID" width="70" />
      <el-table-column label="岗位" min-width="180">
        <template #default="{ row }">{{ catalog?.positionLabel(row.positionId) ?? '-' }}</template>
      </el-table-column>
      <el-table-column label="状态" width="110">
        <template #default="{ row }">
          <el-tag>{{ labelOf(row.status) }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="nextActionDeadline" label="下次截止" width="180" />
      <el-table-column prop="updatedAt" label="更新时间" width="180" />
      <el-table-column label="操作">
        <template #default="{ row }">
          <el-button size="small" @click="openTransition(row)">流转</el-button>
          <el-button size="small" @click="showTimeline(row.id)">时间线</el-button>
          <el-button size="small" @click="openCredentials(row)">凭证</el-button>
          <el-button size="small" type="warning" plain @click="openMatch(row)">匹配</el-button>
          <el-button size="small" type="success" plain @click="openCustomize(row)">定制</el-button>
        </template>
      </el-table-column>
    </el-table>

    <el-pagination
      class="pager"
      layout="prev, pager, next, total"
      :total="total"
      :page-size="pageSize"
      v-model:current-page="pageNo"
      @current-change="load"
    />

    <!-- 状态流转弹窗：只展示当前状态允许的下一站 -->
    <el-dialog v-model="transitionDialog" title="状态流转" width="420px">
      <el-form label-width="90px">
        <el-form-item label="当前状态">
          <el-tag>{{ labelOf(current?.status) }}</el-tag>
        </el-form-item>
        <el-form-item label="目标状态">
          <el-select v-model="toStatus" placeholder="仅显示合法流转">
            <el-option v-for="s in nextOptions" :key="s" :label="labelOf(s)" :value="s" />
          </el-select>
        </el-form-item>
        <el-form-item label="截止时间">
          <el-date-picker v-model="deadline" type="datetime" value-format="YYYY-MM-DDTHH:mm:ss" />
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model="remark" type="textarea" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button type="primary" @click="doTransition">提交</el-button>
      </template>
    </el-dialog>

    <!-- 新建投递：公司 → 岗位 两级选择 -->
    <el-dialog v-model="createDialog" title="新建投递" width="420px">
      <el-form label-width="60px">
        <el-form-item label="公司">
          <el-select v-model="newCompanyId" filterable placeholder="选择公司" style="width: 100%"
                     @change="newPositionId = undefined">
            <el-option v-for="c in catalog?.companies ?? []" :key="c.id" :label="c.name" :value="c.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="岗位">
          <el-select v-model="newPositionId" filterable placeholder="选择岗位" style="width: 100%"
                     :disabled="!newCompanyId">
            <el-option v-for="p in positionOptions" :key="p.id" :label="p.title" :value="p.id" />
          </el-select>
        </el-form-item>
      </el-form>
      <p v-if="catalog && catalog.companies.length === 0" class="hint">
        还没有公司数据，请先到<router-link to="/catalog">岗位管理</router-link>添加
      </p>
      <template #footer>
        <el-button type="primary" :disabled="!newPositionId" @click="doCreate">创建</el-button>
      </template>
    </el-dialog>

    <!-- 投递凭证：键值对编辑（网申账号/邮箱/内推码等，可自定义键） -->
    <el-drawer v-model="credDrawer" title="投递凭证" size="420px">
      <p class="cred-tip">{{ credAppName }}</p>
      <div v-for="(r, i) in credRows" :key="i" class="cred-row">
        <el-input v-model="r.key" placeholder="字段名，如：网申账号" style="width: 150px" />
        <el-input v-model="r.value" placeholder="值" style="flex: 1" />
        <el-button link type="danger" @click="credRows.splice(i, 1)">删</el-button>
      </div>
      <el-button size="small" @click="credRows.push({ key: '', value: '' })">+ 添加字段</el-button>
      <template #footer>
        <el-button type="primary" @click="saveCred">保存</el-button>
      </template>
    </el-drawer>

    <!-- 匹配分析 -->
    <el-dialog v-model="matchDialog" title="JD 匹配分析" width="520px">
      <div v-loading="matchLoading" class="match-body">
        <template v-if="matchResult">
          <div class="score-line">
            <span>匹配度</span>
            <el-progress :percentage="matchResult.score" :stroke-width="14"
                         :color="scoreColor" style="flex: 1" />
          </div>
          <h4>已满足</h4>
          <ul><li v-for="m in matchResult.matched" :key="m">{{ m }}</li></ul>
          <h4>差距</h4>
          <ul class="gaps"><li v-for="g in matchResult.gaps" :key="g">{{ g }}</li></ul>
          <h4>补强建议</h4>
          <ul><li v-for="a in matchResult.advice" :key="a">{{ a }}</li></ul>
        </template>
      </div>
    </el-dialog>

    <!-- 定制简历 -->
    <el-dialog v-model="custDialog" title="LLM 定制简历" width="600px">
      <div style="display: flex; gap: 10px; align-items: center">
        <el-select v-model="custResumeId" placeholder="选择母版" style="width: 200px">
          <el-option v-for="r in resumes" :key="r.id" :label="r.title + (r.isCurrent ? '（主投）' : '')" :value="r.id" />
        </el-select>
        <el-button type="primary" :loading="custLoading" :disabled="!custResumeId" @click="doCustomize">
          生成定制版
        </el-button>
      </div>
      <div v-if="custResult" class="cust-result">
        <el-alert :closable="false" type="success" :title="`差异：${custResult.diffSummary}`" />
        <el-alert v-if="custResult.strippedRefs > 0" :closable="false" type="warning" class="mt8"
                  :title="`防幻觉校验剔除了 ${custResult.strippedRefs} 个不存在的事实引用`" />
        <pre class="pre">{{ custResult.content }}</pre>
      </div>
    </el-dialog>

    <el-dialog v-model="timelineDialog" title="流转时间线" width="560px">
      <el-timeline>
        <el-timeline-item
          v-for="e in timeline"
          :key="e.id"
          :timestamp="e.createdAt"
        >
          {{ labelOf(e.fromStatus) }} → {{ labelOf(e.toStatus) }}
          <span v-if="e.remark" class="remark">（{{ e.remark }}）</span>
        </el-timeline-item>
      </el-timeline>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { loadCatalog, type Catalog } from '../api/catalog'
import {
  listResumes, matchApplication, customizeApplication,
  type Resume, type MatchResult
} from '../api/resume'
import {
  fetchApplications,
  fetchStatuses,
  createApplication,
  transitionApplication,
  fetchTimeline,
  fetchCredentials,
  saveCredentials,
  type Application,
  type AppStatus
} from '../api/application'

const rows = ref<Application[]>([])
const statuses = ref<AppStatus[]>([])
const total = ref(0)
const pageNo = ref(1)
const pageSize = 20
const loading = ref(false)
const statusFilter = ref('')

const transitionDialog = ref(false)
const createDialog = ref(false)
const timelineDialog = ref(false)
const current = ref<Application | null>(null)
const toStatus = ref('')
const remark = ref('')
const deadline = ref('')
const timeline = ref<any[]>([])
const catalog = ref<Catalog | null>(null)
const newCompanyId = ref<number>()
const newPositionId = ref<number>()

const positionOptions = computed(() =>
  (catalog.value?.positions ?? []).filter((p) => p.companyId === newCompanyId.value)
)

const credDrawer = ref(false)
const credAppId = ref(0)
const credAppName = ref('')
const credRows = ref<{ key: string; value: string }[]>([])

async function openCredentials(row: Application) {
  credAppId.value = row.id
  credAppName.value = catalog.value?.positionLabel(row.positionId) ?? `投递 #${row.id}`
  const data = await fetchCredentials(row.id)
  credRows.value = Object.entries(data).map(([key, value]) => ({ key, value }))
  if (credRows.value.length === 0) credRows.value.push({ key: '', value: '' })
  credDrawer.value = true
}

async function saveCred() {
  const obj: Record<string, string> = {}
  for (const r of credRows.value) {
    if (r.key.trim() && r.value.trim()) obj[r.key.trim()] = r.value.trim()
  }
  await saveCredentials(credAppId.value, obj)
  ElMessage.success('凭证已保存')
  credDrawer.value = false
}

const nextOptions = computed(() => {
  const s = statuses.value.find((x) => x.name === current.value?.status)
  return s ? s.next : []
})

function labelOf(name: string | undefined) {
  return statuses.value.find((s) => s.name === name)?.label ?? name ?? '-'
}

async function load() {
  loading.value = true
  try {
    const data = await fetchApplications({
      pageNo: pageNo.value,
      pageSize,
      status: statusFilter.value || undefined
    })
    rows.value = data.records
    total.value = data.total
  } finally {
    loading.value = false
  }
}

function openTransition(row: Application) {
  current.value = row
  toStatus.value = ''
  remark.value = ''
  deadline.value = ''
  transitionDialog.value = true
}

async function doTransition() {
  if (!toStatus.value) {
    ElMessage.warning('请选择目标状态')
    return
  }
  await transitionApplication(current.value!.id, {
    toStatus: toStatus.value,
    remark: remark.value || undefined,
    nextActionDeadline: deadline.value || undefined
  })
  ElMessage.success('流转成功')
  transitionDialog.value = false
  load()
}

function openCreate() {
  newCompanyId.value = undefined
  newPositionId.value = undefined
  createDialog.value = true
}

async function doCreate() {
  await createApplication(newPositionId.value!)
  ElMessage.success('已创建（状态：已收藏）')
  createDialog.value = false
  load()
}

async function showTimeline(id: number) {
  timeline.value = await fetchTimeline(id)
  timelineDialog.value = true
}

// ---- LLM：匹配分析 / 定制简历 ----
const matchDialog = ref(false)
const matchLoading = ref(false)
const matchResult = ref<MatchResult | null>(null)
const custDialog = ref(false)
const custLoading = ref(false)
const custResumeId = ref<number>()
const custAppId = ref(0)
const custResult = ref<{ diffSummary: string; strippedRefs: number; content: string } | null>(null)
const resumes = ref<Resume[]>([])

const scoreColor = computed(() => {
  const s = matchResult.value?.score ?? 0
  return s >= 80 ? '#67c23a' : s >= 60 ? '#e6a23c' : '#f56c6c'
})

async function openMatch(row: Application) {
  matchResult.value = null
  matchDialog.value = true
  matchLoading.value = true
  try {
    matchResult.value = await matchApplication(row.id)
  } catch {
    matchDialog.value = false
  } finally {
    matchLoading.value = false
  }
}

async function openCustomize(row: Application) {
  custAppId.value = row.id
  custResult.value = null
  if (resumes.value.length === 0) resumes.value = await listResumes()
  custResumeId.value = resumes.value.find(r => r.isCurrent)?.id ?? resumes.value[0]?.id
  custDialog.value = true
}

async function doCustomize() {
  custLoading.value = true
  try {
    custResult.value = await customizeApplication(custAppId.value, custResumeId.value!)
    ElMessage.success('定制版已生成并存档')
  } finally {
    custLoading.value = false
  }
}

onMounted(async () => {
  const [data, cat] = await Promise.all([fetchStatuses(), loadCatalog()])
  statuses.value = data.statuses
  catalog.value = cat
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
.pager {
  margin-top: 16px;
  justify-content: flex-end;
}
.remark {
  color: #909399;
  font-size: 13px;
}
.hint {
  color: #e6a23c;
  font-size: 13px;
  margin: 0;
}
.match-body {
  min-height: 120px;
}
.score-line {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-bottom: 8px;
}
.match-body h4 {
  margin: 12px 0 4px;
  font-size: 13px;
}
.match-body ul {
  margin: 0;
  padding-left: 20px;
  font-size: 13px;
  color: #606266;
}
.match-body ul.gaps li {
  color: #e6a23c;
}
.cust-result {
  margin-top: 14px;
}
.mt8 {
  margin-top: 8px;
}
.pre {
  white-space: pre-wrap;
  word-break: break-all;
  font-size: 13px;
  max-height: 40vh;
  overflow: auto;
  background: #f5f7fa;
  padding: 12px;
  border-radius: 6px;
  margin-top: 10px;
}
.cred-tip {
  color: #909399;
  font-size: 13px;
  margin: 0 0 12px;
}
.cred-row {
  display: flex;
  gap: 8px;
  align-items: center;
  margin-bottom: 8px;
}
</style>
