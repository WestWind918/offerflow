<template>
  <div class="page">
    <div class="toolbar">
      <h2>校招通知解析</h2>
      <div>
        <el-button @click="$router.push('/board')">看板</el-button>
        <el-button @click="$router.push('/applications')">投递列表</el-button>
      </div>
    </div>

    <el-card shadow="never" class="parse-card">
      <template #header><span class="hd">粘贴群通知原文，自动抽取关键信息</span></template>
      <el-input v-model="rawText" type="textarea" :rows="5"
                placeholder="例：【字节跳动】后端开发实习生招聘，12月3日 14:00 线上笔试，截止12月10日前报名，详见 https://jobs.bytedance.com/campus/xxx" />
      <div class="actions">
        <el-button type="primary" :disabled="!rawText.trim()" :loading="parsing" @click="doParse">解析</el-button>
      </div>

      <!-- 解析结果确认表单 -->
      <el-form v-if="parsed" label-width="80px" class="confirm-form">
        <el-form-item label="公司">
          <el-autocomplete v-model="form.companyName" :fetch-suggestions="queryCompanies"
                           placeholder="已有公司自动匹配，直接输入新公司名也可" clearable />
        </el-form-item>
        <el-form-item label="岗位">
          <el-input v-model="form.positionTitle" placeholder="解析不出可手填" />
        </el-form-item>
        <el-form-item label="截止时间">
          <el-date-picker v-model="form.deadline" type="datetime"
                          value-format="YYYY-MM-DDTHH:mm:ss" placeholder="选填，用于截止提醒" />
        </el-form-item>
        <el-form-item v-if="parsed.url" label="链接">
          <el-link :href="parsed.url" target="_blank" type="primary">{{ parsed.url }}</el-link>
        </el-form-item>
        <el-form-item v-if="parsed.eventTime" label="行动时间">
          <span class="static">{{ parsed.eventTime }}</span>
        </el-form-item>
        <el-form-item>
          <el-checkbox v-model="archiveJd">同时存档 JD 原文（之后可用于匹配分析 / 定制简历）</el-checkbox>
        </el-form-item>
        <el-form-item>
          <el-button type="success" :disabled="!form.companyName || !form.positionTitle" @click="doConfirm">
            确认并生成投递
          </el-button>
        </el-form-item>
      </el-form>
    </el-card>

    <el-card shadow="never" class="hist">
      <template #header><span class="hd">最近通知</span></template>
      <el-table :data="history" size="small" border>
        <el-table-column label="原文摘要" min-width="240">
          <template #default="{ row }">
            <span class="digest">{{ row.rawText.slice(0, 60) }}{{ row.rawText.length > 60 ? '…' : '' }}</span>
          </template>
        </el-table-column>
        <el-table-column label="行动时间" width="170">
          <template #default="{ row }">{{ row.scheduleTime ?? '-' }}</template>
        </el-table-column>
        <el-table-column label="状态" width="90">
          <template #default="{ row }">
            <el-tag :type="row.processed ? 'success' : 'info'" size="small">
              {{ row.processed ? '已生成' : '未处理' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="createdAt" label="粘贴时间" width="170" />
      </el-table>
    </el-card>
  </div>
</template>

<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import {
  parseNotification, fetchNotifications, confirmNotification,
  type ParsedNotification, type NotificationMessage
} from '../api/notification'
import { loadCatalog, invalidateCatalog, type Catalog } from '../api/catalog'

const rawText = ref('')
const parsing = ref(false)
const parsed = ref<ParsedNotification | null>(null)
const parsedId = ref(0)
const form = ref<{ companyName: string; positionTitle: string; deadline: string }>({
  companyName: '', positionTitle: '', deadline: ''
})
const history = ref<NotificationMessage[]>([])
const catalog = ref<Catalog | null>(null)
const archiveJd = ref(true)

function queryCompanies(q: string, cb: (v: { value: string }[]) => void) {
  const list = (catalog.value?.companies ?? []).map((c) => ({ value: c.name }))
  cb(q ? list.filter((x) => x.value.includes(q)) : list)
}

async function doParse() {
  parsing.value = true
  try {
    const res = await parseNotification(rawText.value)
    parsedId.value = res.id
    const p = JSON.parse(res.parsed) as ParsedNotification
    parsed.value = p
    form.value = {
      companyName: p.company ?? '',
      positionTitle: p.position ?? '',
      // 后端 LocalDateTime.toString() 秒为 0 时会省略，补齐以匹配 date-picker 的 value-format
      deadline: p.deadline && /T\d{2}:\d{2}$/.test(p.deadline) ? p.deadline + ':00' : p.deadline ?? ''
    }
  } finally {
    parsing.value = false
  }
}

async function doConfirm() {
  const appId = await confirmNotification(parsedId.value, {
    companyName: form.value.companyName,
    positionTitle: form.value.positionTitle,
    deadline: form.value.deadline || undefined,
    archiveJd: archiveJd.value
  })
  ElMessage.success(archiveJd.value
    ? `已生成投递 #${appId}（SAVED），JD 原文已存档`
    : `已生成投递 #${appId}（SAVED），可在列表中流转`)
  parsed.value = null
  rawText.value = ''
  invalidateCatalog()
  catalog.value = await loadCatalog()
  loadHistory()
}

async function loadHistory() {
  history.value = await fetchNotifications()
}

onMounted(async () => {
  const [cat] = await Promise.all([loadCatalog(), loadHistory()])
  catalog.value = cat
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
.hd {
  font-weight: 600;
  font-size: 14px;
}
.actions {
  margin-top: 12px;
}
.confirm-form {
  margin-top: 16px;
  border-top: 1px dashed #dcdfe6;
  padding-top: 16px;
}
.static {
  color: #606266;
  font-size: 13px;
}
.hist {
  margin-top: 16px;
}
.digest {
  color: #606266;
  font-size: 13px;
}
</style>
