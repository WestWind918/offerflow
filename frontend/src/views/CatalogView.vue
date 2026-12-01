<template>
  <div class="page">
    <div class="toolbar">
      <h2>公司 / 岗位管理</h2>
      <div>
        <el-button type="primary" plain @click="jdDialog = true">JD 建档</el-button>
        <el-button @click="$router.push('/applications')">投递列表</el-button>
        <el-button @click="$router.push('/board')">看板视图</el-button>
      </div>
    </div>

    <div class="cols">
      <!-- 左：公司 -->
      <el-card shadow="never" class="col">
        <template #header>
          <div class="col-head">
            <span>公司（{{ companies.length }}）</span>
            <el-button size="small" type="primary" @click="openCompanyDialog()">新增公司</el-button>
          </div>
        </template>
        <el-input v-model="companyKeyword" placeholder="搜索公司名" clearable class="search"
                  @input="onCompanySearch" />
        <el-table :data="companies" v-loading="companyLoading" border size="small"
                  highlight-current-row
                  @current-change="(row: Company | null) => { selected = row; loadPositions() }">
          <el-table-column prop="name" label="名称" min-width="120" />
          <el-table-column prop="industry" label="行业" width="100" />
          <el-table-column label="操作" width="120">
            <template #default="{ row }">
              <el-button link size="small" @click.stop="openCompanyDialog(row)">编辑</el-button>
              <el-button link size="small" type="danger" @click.stop="removeCompany(row)">删除</el-button>
            </template>
          </el-table-column>
        </el-table>
      </el-card>

      <!-- 右：所选公司的岗位 -->
      <el-card shadow="never" class="col">
        <template #header>
          <div class="col-head">
            <span>
              岗位
              <template v-if="selected">— {{ selected.name }}</template>
              <template v-else>（先选中左侧公司）</template>
            </span>
            <el-button size="small" type="primary" :disabled="!selected" @click="openPositionDialog()">
              新增岗位
            </el-button>
          </div>
        </template>
        <el-table v-if="selected" :data="positions" v-loading="positionLoading" border size="small">
          <el-table-column prop="title" label="岗位名称" min-width="140" />
          <el-table-column prop="tags" label="标签" width="140" />
          <el-table-column label="JD 链接" width="90">
            <template #default="{ row }">
              <el-link v-if="row.jdUrl" :href="row.jdUrl" target="_blank" type="primary">查看</el-link>
              <span v-else>-</span>
            </template>
          </el-table-column>
          <el-table-column label="操作" width="170">
            <template #default="{ row }">
              <el-button link size="small" @click="openPositionDialog(row)">编辑</el-button>
              <el-button link size="small" @click="openAttachments(row)">附件</el-button>
              <el-button link size="small" type="danger" @click="removePosition(row)">删除</el-button>
            </template>
          </el-table-column>
        </el-table>
      </el-card>
    </div>

    <!-- 公司编辑弹窗 -->
    <el-dialog v-model="companyDialog" :title="companyForm.id ? '编辑公司' : '新增公司'" width="400px">
      <el-form label-width="60px">
        <el-form-item label="名称">
          <el-input v-model="companyForm.name" placeholder="如：字节跳动" />
        </el-form-item>
        <el-form-item label="行业">
          <el-input v-model="companyForm.industry" placeholder="如：互联网" />
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model="companyForm.note" type="textarea" :rows="2" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button type="primary" @click="saveCompany">保存</el-button>
      </template>
    </el-dialog>

    <!-- 岗位编辑弹窗 -->
    <el-dialog v-model="positionDialog" :title="positionForm.id ? '编辑岗位' : '新增岗位'" width="440px">
      <el-form label-width="80px">
        <el-form-item label="公司">
          <el-input :model-value="selected?.name" disabled />
        </el-form-item>
        <el-form-item label="岗位名称">
          <el-input v-model="positionForm.title" placeholder="如：后端开发实习生" />
        </el-form-item>
        <el-form-item label="JD 链接">
          <el-input v-model="positionForm.jdUrl" placeholder="招聘页面 URL" />
        </el-form-item>
        <el-form-item label="标签">
          <el-input v-model="positionForm.tags" placeholder="逗号分隔：后端/内推/提前批" />
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model="positionForm.note" type="textarea" :rows="2" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button type="primary" @click="savePosition">保存</el-button>
      </template>
    </el-dialog>

    <!-- 岗位附件：招聘简章 PDF/DOCX -->
    <el-drawer v-model="attDrawer" :title="`岗位附件 — ${attPosition?.title ?? ''}`" size="520px">
      <el-upload drag :show-file-list="false" accept=".pdf,.docx"
                 :http-request="onUpload" :disabled="uploading">
        <div class="up-hint">
          拖拽或点击上传 招聘简章（pdf / docx，≤10MB）
        </div>
      </el-upload>
      <el-table :data="attList" size="small" border class="att-table">
        <el-table-column prop="fileName" label="文件名" min-width="150" show-overflow-tooltip />
        <el-table-column label="大小" width="80">
          <template #default="{ row }">{{ (row.size / 1024).toFixed(1) }} KB</template>
        </el-table-column>
        <el-table-column label="文本" width="70">
          <template #default="{ row }">
            <el-tag :type="row.hasText ? 'success' : 'info'" size="small">
              {{ row.hasText ? row.textLength : '无' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="150">
          <template #default="{ row }">
            <el-button v-if="row.mime === 'application/pdf'" link size="small" @click="previewAtt(row)">预览</el-button>
            <el-button v-if="row.hasText" link size="small" @click="showText(row)">正文</el-button>
            <el-button link size="small" @click="downloadAtt(row)">下载</el-button>
            <el-button link size="small" type="danger" @click="removeAtt(row)">删</el-button>
          </template>
        </el-table-column>
      </el-table>
    </el-drawer>

    <el-dialog v-model="previewDialog" :title="previewName" width="760px" top="5vh">
      <iframe v-if="previewUrl" :src="previewUrl" class="pdf-frame" title="PDF 预览" />
    </el-dialog>

    <el-dialog v-model="textDialog" title="抽取正文" width="640px">
      <pre class="extract-pre">{{ extracted }}</pre>
    </el-dialog>

    <!-- JD 一键建档：粘贴原文 → LLM 抽取公司/岗位 → 自动入库 -->
    <el-dialog v-model="jdDialog" title="JD 一键建档" width="560px">
      <el-input v-model="jdText" type="textarea" :rows="8"
                placeholder="粘贴招聘 JD 原文（招聘链接或附件抽取正文均可，至少 30 字）" />
      <p class="jd-tip">实习僧/BOSS 复制的正文常不含公司名，识别不到时在下面补填即可</p>
      <el-input v-model="jdCompany" placeholder="公司名（LLM 识别不到时手动补，可留空）" class="mt8" />
      <el-input v-model="jdUrl" placeholder="招聘链接（选填）" class="mt8" />
      <template #footer>
        <el-button type="primary" :loading="jdLoading" :disabled="jdText.trim().length < 30" @click="doFromJd">
          AI 建档
        </el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import type { UploadRequestOptions } from 'element-plus'
import {
  fetchCompanies, createCompany, updateCompany, deleteCompany,
  fetchPositions, createPosition, updatePosition, deletePosition,
  invalidateCatalog,
  type Company, type Position
} from '../api/catalog'
import {
  fetchAttachments, uploadAttachment, deleteAttachment,
  fetchAttachmentText, fetchAttachmentBlob,
  type AttachmentMeta
} from '../api/attachment'
import { fromJd } from '../api/resume'

const companies = ref<Company[]>([])
const positions = ref<Position[]>([])
const selected = ref<Company | null>(null)
const companyKeyword = ref('')
const companyLoading = ref(false)
const positionLoading = ref(false)

const companyDialog = ref(false)
const companyForm = ref<Partial<Company>>({})
const positionDialog = ref(false)
const positionForm = ref<Partial<Position>>({})

let searchTimer: ReturnType<typeof setTimeout> | undefined

async function loadCompanies() {
  companyLoading.value = true
  try {
    const data = await fetchCompanies({ pageNo: 1, pageSize: 200, keyword: companyKeyword.value || undefined })
    companies.value = data.records
  } finally {
    companyLoading.value = false
  }
}

function onCompanySearch() {
  clearTimeout(searchTimer)
  searchTimer = setTimeout(loadCompanies, 300)
}

async function loadPositions() {
  if (!selected.value) {
    positions.value = []
    return
  }
  positionLoading.value = true
  try {
    const data = await fetchPositions({ pageNo: 1, pageSize: 200, companyId: selected.value.id })
    positions.value = data.records
  } finally {
    positionLoading.value = false
  }
}

function openCompanyDialog(row?: Company) {
  companyForm.value = row ? { ...row } : {}
  companyDialog.value = true
}

async function saveCompany() {
  const f = companyForm.value
  if (!f.name?.trim()) {
    ElMessage.warning('公司名称不能为空')
    return
  }
  if (f.id) {
    await updateCompany(f.id, f)
  } else {
    await createCompany(f)
  }
  ElMessage.success('已保存')
  companyDialog.value = false
  invalidateCatalog()
  await loadCompanies()
  if (f.id && selected.value?.id === f.id) {
    selected.value = { id: f.id, name: f.name!.trim(), industry: f.industry, note: f.note }
    loadPositions()
  }
}

async function removeCompany(row: Company) {
  await ElMessageBox.confirm(`删除公司「${row.name}」？其下岗位不会级联删除。`, '确认', { type: 'warning' })
  await deleteCompany(row.id)
  ElMessage.success('已删除')
  if (selected.value?.id === row.id) selected.value = null
  invalidateCatalog()
  await loadCompanies()
  loadPositions()
}

function openPositionDialog(row?: Position) {
  positionForm.value = row ? { ...row } : {}
  positionDialog.value = true
}

async function savePosition() {
  const f = positionForm.value
  if (!f.title?.trim()) {
    ElMessage.warning('岗位名称不能为空')
    return
  }
  if (f.id) {
    await updatePosition(f.id, f)
  } else {
    await createPosition({ ...f, companyId: selected.value!.id })
  }
  ElMessage.success('已保存')
  positionDialog.value = false
  invalidateCatalog()
  loadPositions()
}

async function removePosition(row: Position) {
  await ElMessageBox.confirm(`删除岗位「${row.title}」？已产生的投递记录不受影响。`, '确认', { type: 'warning' })
  await deletePosition(row.id)
  ElMessage.success('已删除')
  invalidateCatalog()
  loadPositions()
}

// ---- 岗位附件 ----
const attDrawer = ref(false)
const attPosition = ref<Position | null>(null)
const attList = ref<AttachmentMeta[]>([])
const uploading = ref(false)
const previewDialog = ref(false)
const previewUrl = ref('')
const previewName = ref('')
const textDialog = ref(false)
const extracted = ref('')

async function openAttachments(row: Position) {
  attPosition.value = row
  attList.value = await fetchAttachments(row.id)
  attDrawer.value = true
}

async function onUpload(opt: UploadRequestOptions) {
  uploading.value = true
  try {
    const res = await uploadAttachment(attPosition.value!.id, opt.file as File)
    ElMessage.success(res.hasText ? `已上传并抽取正文（${res.fileName}）` : `已上传（${res.fileName}）`)
    attList.value = await fetchAttachments(attPosition.value!.id)
  } finally {
    uploading.value = false
  }
}

async function previewAtt(row: AttachmentMeta) {
  const blob = await fetchAttachmentBlob(row.id, true)
  previewUrl.value = URL.createObjectURL(blob)
  previewName.value = row.fileName
  previewDialog.value = true
}

async function downloadAtt(row: AttachmentMeta) {
  const blob = await fetchAttachmentBlob(row.id, false)
  const url = URL.createObjectURL(blob)
  const a = document.createElement('a')
  a.href = url
  a.download = row.fileName
  a.click()
  URL.revokeObjectURL(url)
}

async function showText(row: AttachmentMeta) {
  extracted.value = await fetchAttachmentText(row.id)
  textDialog.value = true
}

async function removeAtt(row: AttachmentMeta) {
  await ElMessageBox.confirm(`删除附件「${row.fileName}」？`, '确认', { type: 'warning' })
  await deleteAttachment(row.id)
  ElMessage.success('已删除')
  attList.value = await fetchAttachments(attPosition.value!.id)
}

// ---- JD 一键建档 ----
const jdDialog = ref(false)
const jdText = ref('')
const jdUrl = ref('')
const jdCompany = ref('')
const jdLoading = ref(false)

async function doFromJd() {
  jdLoading.value = true
  try {
    const res = await fromJd(jdText.value.trim(), jdUrl.value.trim() || undefined,
      jdCompany.value.trim() || undefined)
    ElMessage.success(`已建档：${res.company} · ${res.title}（岗位 #${res.positionId}）`)
    jdDialog.value = false
    jdText.value = ''
    jdUrl.value = ''
    jdCompany.value = ''
    invalidateCatalog()
    await loadCompanies()
    loadPositions()
  } finally {
    jdLoading.value = false
  }
}

onMounted(loadCompanies)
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
.cols {
  display: flex;
  gap: 16px;
  align-items: flex-start;
}
.col {
  flex: 1;
  min-width: 0;
}
.col-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
}
.search {
  margin-bottom: 12px;
}
.up-hint {
  font-size: 13px;
  color: #909399;
  padding: 18px 0;
}
.mt8 {
  margin-top: 8px;
}
.jd-tip {
  color: #909399;
  font-size: 12px;
  margin: 8px 0 0;
}
.att-table {
  margin-top: 14px;
}
.pdf-frame {
  width: 100%;
  height: 70vh;
  border: none;
}
.extract-pre {
  white-space: pre-wrap;
  word-break: break-all;
  font-size: 13px;
  max-height: 50vh;
  overflow: auto;
  background: #f5f7fa;
  padding: 12px;
  border-radius: 6px;
}
</style>
