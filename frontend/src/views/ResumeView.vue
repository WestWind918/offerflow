<template>
  <div class="page">
    <div class="toolbar">
      <h2>简历管理</h2>
      <div>
        <el-button @click="$router.push('/board')">看板</el-button>
        <el-button @click="$router.push('/applications')">投递列表</el-button>
      </div>
    </div>

    <div class="cols">
      <!-- 左：母版 + 定制版本 -->
      <div class="col">
        <el-card shadow="never">
          <template #header>
            <div class="col-head">
              <span>简历母版</span>
              <el-button size="small" type="primary" @click="openResumeDialog()">新建母版</el-button>
            </div>
          </template>
          <el-table :data="resumes" size="small" border highlight-current-row @current-change="onPickResume">
            <el-table-column prop="title" label="名称" min-width="120">
              <template #default="{ row }">
                {{ row.title }}
                <el-tag v-if="row.isCurrent" size="small" type="success">主投</el-tag>
              </template>
            </el-table-column>
            <el-table-column label="操作" width="150">
              <template #default="{ row }">
                <el-button link size="small" @click.stop="openResumeDialog(row)">编辑</el-button>
                <el-button link size="small" @click.stop="makeCurrent(row)" :disabled="!!row.isCurrent">设主投</el-button>
              </template>
            </el-table-column>
          </el-table>
        </el-card>

        <el-card shadow="never" class="mt">
          <template #header><span>{{ picked ? `定制版本 — ${picked.title}` : '定制版本（选中母版查看）' }}</span></template>
          <el-table :data="versions" size="small" border>
            <el-table-column prop="diffSummary" label="差异摘要" min-width="180" show-overflow-tooltip />
            <el-table-column prop="model" label="模型" width="90" />
            <el-table-column prop="promptVersion" label="Prompt" width="70" />
            <el-table-column label="操作" width="70">
              <template #default="{ row }">
                <el-button link size="small" @click="showVersion(row)">查看</el-button>
              </template>
            </el-table-column>
          </el-table>
        </el-card>
      </div>

      <!-- 右：事实库 -->
      <el-card shadow="never" class="col">
        <template #header>
          <div class="col-head">
            <span>经历事实库（LLM 只能引用这里的内容）</span>
            <el-button size="small" type="primary" @click="openFactDialog()">新增条目</el-button>
          </div>
        </template>
        <el-table :data="facts" size="small" border>
          <el-table-column prop="category" label="类别" width="90" />
          <el-table-column prop="title" label="条目" min-width="120" show-overflow-tooltip />
          <el-table-column prop="content" label="事实描述" min-width="200" show-overflow-tooltip />
          <el-table-column label="操作" width="110">
            <template #default="{ row }">
              <el-button link size="small" @click="openFactDialog(row)">编辑</el-button>
              <el-button link size="small" type="danger" @click="removeFact(row)">删除</el-button>
            </template>
          </el-table-column>
        </el-table>
      </el-card>
    </div>

    <!-- 母版编辑 -->
    <el-dialog v-model="resumeDialog" :title="resumeForm.id ? '编辑母版' : '新建母版'" width="640px" top="6vh">
      <el-form label-width="60px">
        <el-form-item label="名称">
          <el-input v-model="resumeForm.title" placeholder="如：后端通用版" />
        </el-form-item>
        <el-form-item label="正文">
          <el-input v-model="resumeForm.content" type="textarea" :rows="14" placeholder="Markdown 格式" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button type="primary" @click="saveResume">保存</el-button>
      </template>
    </el-dialog>

    <!-- 事实条目编辑 -->
    <el-dialog v-model="factDialog" :title="factForm.id ? '编辑事实' : '新增事实'" width="520px">
      <el-form label-width="70px">
        <el-form-item label="类别">
          <el-select v-model="factForm.category">
            <el-option v-for="c in ['project', 'internship', 'skill', 'award', 'education']" :key="c" :label="c" :value="c" />
          </el-select>
        </el-form-item>
        <el-form-item label="标题">
          <el-input v-model="factForm.title" />
        </el-form-item>
        <el-form-item label="事实描述">
          <el-input v-model="factForm.content" type="textarea" :rows="5" placeholder="只写真实发生过的内容与数字" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button type="primary" @click="saveFact">保存</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="versionDialog" title="定制版正文" width="680px" top="6vh">
      <el-alert v-if="versionDetail" :closable="false" type="success" class="mb"
                :title="`差异：${versionDetail.diffSummary}`" />
      <template v-if="versionEditing">
        <el-input v-model="versionEditContent" type="textarea" :rows="16" />
        <div class="ver-actions">
          <el-button type="primary" size="small" @click="saveVersionEdit">保存修改</el-button>
          <el-button size="small" @click="versionEditing = false">取消</el-button>
        </div>
      </template>
      <pre v-else-if="versionDetail" class="pre">{{ versionDetail.content }}</pre>
      <template #footer>
        <el-button v-if="!versionEditing" size="small" @click="startVersionEdit">编辑</el-button>
        <el-button v-if="!versionEditing" size="small" type="danger" plain @click="removeVersion">删除</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  listResumes, createResume, updateResume, setCurrentResume,
  listFacts, createFact, updateFact, deleteFact,
  listVersions, updateVersion, deleteVersion,
  type Resume, type ResumeFact, type ResumeVersion
} from '../api/resume'

const resumes = ref<Resume[]>([])
const facts = ref<ResumeFact[]>([])
const versions = ref<ResumeVersion[]>([])
const picked = ref<Resume | null>(null)

const resumeDialog = ref(false)
const resumeForm = ref<Partial<Resume>>({})
const factDialog = ref(false)
const factForm = ref<Partial<ResumeFact>>({})
const versionDialog = ref(false)
const versionDetail = ref<ResumeVersion | null>(null)

async function loadAll() {
  const [r, f] = await Promise.all([listResumes(), listFacts()])
  resumes.value = r
  facts.value = f
}

async function onPickResume(row: Resume | null) {
  picked.value = row
  versions.value = row ? await listVersions(row.id) : []
}

function openResumeDialog(row?: Resume) {
  resumeForm.value = row ? { ...row } : {}
  resumeDialog.value = true
}

async function saveResume() {
  const f = resumeForm.value
  if (!f.title?.trim()) {
    ElMessage.warning('名称不能为空')
    return
  }
  if (f.id) await updateResume(f.id, f)
  else await createResume(f)
  ElMessage.success('已保存')
  resumeDialog.value = false
  await loadAll()
}

async function makeCurrent(row: Resume) {
  await setCurrentResume(row.id)
  ElMessage.success('已设为主投版本')
  loadAll()
}

function openFactDialog(row?: ResumeFact) {
  factForm.value = row ? { ...row } : { category: 'project' }
  factDialog.value = true
}

async function saveFact() {
  const f = factForm.value
  if (!f.title?.trim() || !f.content?.trim()) {
    ElMessage.warning('标题与事实描述不能为空')
    return
  }
  if (f.id) await updateFact(f.id, f)
  else await createFact(f)
  ElMessage.success('已保存')
  factDialog.value = false
  loadAll()
}

async function removeFact(row: ResumeFact) {
  await ElMessageBox.confirm(`删除事实「${row.title}」？已生成的定制版本不受影响。`, '确认', { type: 'warning' })
  await deleteFact(row.id)
  loadAll()
}

function showVersion(row: ResumeVersion) {
  versionDetail.value = row
  versionEditing.value = false
  versionDialog.value = true
}

const versionEditing = ref(false)
const versionEditContent = ref('')

function startVersionEdit() {
  versionEditContent.value = versionDetail.value?.content ?? ''
  versionEditing.value = true
}

async function saveVersionEdit() {
  await updateVersion(versionDetail.value!.id, versionEditContent.value)
  versionDetail.value!.content = versionEditContent.value
  versionEditing.value = false
  ElMessage.success('已保存修改')
}

async function removeVersion() {
  await ElMessageBox.confirm('删除该定制版本？不可恢复。', '确认', { type: 'warning' })
  await deleteVersion(versionDetail.value!.id)
  ElMessage.success('已删除')
  versionDialog.value = false
  if (picked.value) versions.value = await listVersions(picked.value.id)
}

onMounted(loadAll)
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
.mt {
  margin-top: 16px;
}
.col-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
}
.mb {
  margin-bottom: 12px;
}
.ver-actions {
  margin-top: 12px;
}
.pre {
  white-space: pre-wrap;
  word-break: break-all;
  font-size: 13px;
  max-height: 60vh;
  overflow: auto;
  background: #f5f7fa;
  padding: 12px;
  border-radius: 6px;
}
</style>
