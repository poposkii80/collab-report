<template>
  <div class="layout">
    <el-header class="header">
      <div class="logo">协同填报系统</div>
      <div class="right">
        <el-tag v-if="userStore.isHQ" type="warning" size="small">总公司</el-tag>
        <el-tag v-else type="success" size="small">
          {{ userStore.user?.company?.name || '分公司' }}
        </el-tag>
        <span class="username">{{ userStore.user?.name }}</span>
        <el-button link @click="handleLogout">退出</el-button>
      </div>
    </el-header>

    <el-main class="main">
      <div class="toolbar">
        <h2>填报任务</h2>
        <el-button v-if="userStore.isHQ" type="primary" @click="showCreate = true">
          + 发起填报任务
        </el-button>
      </div>

      <el-table :data="tasks" border stripe v-loading="loading">
        <el-table-column prop="name" label="任务名称" min-width="200" />
        <el-table-column label="状态" width="120">
          <template #default="{ row }">
            <el-tag v-if="row.status === 'PUBLISHED'" type="primary" size="small">进行中</el-tag>
            <el-tag v-else type="info" size="small">已结束</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="填报时间" width="260">
          <template #default="{ row }">
            <div>{{ fmt(row.startTime) }} ~ {{ fmt(row.deadline) }}</div>
          </template>
        </el-table-column>
        <template v-if="userStore.isHQ">
          <el-table-column label="提报进度" min-width="200">
            <template #default="{ row }">
              <div class="progress-cell">
                <span>已提报 {{ row.submittedCount }} 人 / 未提报 {{ row.unsubmittedCount }} 人</span>
                <el-progress
                  :percentage="row.totalCount ? Math.round(row.submittedCount / row.totalCount * 100) : 0"
                  :stroke-width="8"
                />
              </div>
            </template>
          </el-table-column>
        </template>
        <template v-else>
          <el-table-column label="我的状态" width="120">
            <template #default="{ row }">
              <el-tag v-if="row.assignees?.some(a => a.submitted)" type="success" size="small">已提交</el-tag>
              <el-tag v-else type="danger" size="small">待填报</el-tag>
            </template>
          </el-table-column>
        </template>
        <el-table-column label="操作" width="160" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="goDetail(row.id)">详情</el-button>
            <el-button
              v-if="userStore.isBranch && !row.assignees?.some(a => a.submitted)"
              link
              type="success"
              @click="goFill(row.id)"
            >填报</el-button>
          </template>
        </el-table-column>
      </el-table>
    </el-main>

    <!-- 创建任务对话框 -->
    <el-dialog v-model="showCreate" title="发起填报任务" width="640px" destroy-on-close>
      <el-form :model="createForm" label-width="90px">
        <el-form-item label="任务名称" required>
          <el-input v-model="createForm.name" placeholder="请输入任务名称" />
        </el-form-item>
        <el-form-item label="任务说明">
          <el-input v-model="createForm.description" type="textarea" :rows="2" />
        </el-form-item>
        <el-form-item label="填报时间" required>
          <el-date-picker
            v-model="createForm.timeRange"
            type="datetimerange"
            range-separator="至"
            start-placeholder="开始时间"
            end-placeholder="截止时间"
            style="width: 100%"
          />
        </el-form-item>
        <el-form-item label="待填表格">
          <el-upload
            :auto-upload="false"
            :limit="1"
            accept=".xlsx,.xls"
            :on-change="onFileChange"
            :on-remove="() => (createForm.file = null)"
          >
            <el-button>上传 Excel 模板</el-button>
            <template #tip>
              <div class="el-upload__tip">上传待填报的 Excel 表格模板</div>
            </template>
          </el-upload>
        </el-form-item>
        <el-form-item label="填报人员" required>
          <el-select
            v-model="createForm.assigneeUserIds"
            multiple
            filterable
            placeholder="从分公司人员中选取"
            style="width: 100%"
          >
            <el-option
              v-for="u in branchUsers"
              :key="u.id"
              :label="`${u.name}（${u.company?.name}）`"
              :value="u.id"
            />
          </el-select>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="showCreate = false">取消</el-button>
        <el-button type="primary" :loading="creating" @click="handleCreate">下发任务</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, reactive, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { listTasks, listBranchUsers, createTask } from '../api'
import { useUserStore } from '../stores/user'

const router = useRouter()
const userStore = useUserStore()

const tasks = ref([])
const loading = ref(false)
const showCreate = ref(false)
const creating = ref(false)
const branchUsers = ref([])

const createForm = reactive({
  name: '',
  description: '',
  timeRange: [],
  file: null,
  assigneeUserIds: []
})

function fmt(t) {
  if (!t) return '-'
  return t.replace('T', ' ')
}

function onFileChange(file) {
  createForm.file = file.raw
}

async function load() {
  loading.value = true
  try {
    const res = await listTasks()
    tasks.value = res.data
  } finally {
    loading.value = false
  }
}

async function loadBranchUsers() {
  const res = await listBranchUsers()
  branchUsers.value = res.data
}

async function handleCreate() {
  if (!createForm.name) {
    ElMessage.warning('请输入任务名称')
    return
  }
  if (!createForm.timeRange || createForm.timeRange.length !== 2) {
    ElMessage.warning('请选择填报时间')
    return
  }
  if (!createForm.assigneeUserIds.length) {
    ElMessage.warning('请选择填报人员')
    return
  }
  const fd = new FormData()
  fd.append('name', createForm.name)
  fd.append('description', createForm.description || '')
  fd.append('startTime', formatTime(createForm.timeRange[0]))
  fd.append('deadline', formatTime(createForm.timeRange[1]))
  fd.append('assigneeUserIds', createForm.assigneeUserIds.join(','))
  if (createForm.file) {
    fd.append('file', createForm.file)
  }
  creating.value = true
  try {
    await createTask(fd)
    ElMessage.success('任务已下发')
    showCreate.value = false
    Object.assign(createForm, {
      name: '', description: '', timeRange: [], file: null, assigneeUserIds: []
    })
    load()
  } finally {
    creating.value = false
  }
}

function formatTime(d) {
  const date = new Date(d)
  const pad = (n) => String(n).padStart(2, '0')
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())} ` +
    `${pad(date.getHours())}:${pad(date.getMinutes())}:${pad(date.getSeconds())}`
}

function goDetail(id) {
  router.push(`/tasks/${id}`)
}

function goFill(id) {
  router.push(`/tasks/${id}/fill`)
}

function handleLogout() {
  userStore.logout()
  router.push('/login')
}

onMounted(() => {
  load()
  if (userStore.isHQ) loadBranchUsers()
})
</script>

<style scoped>
.layout { height: 100%; display: flex; flex-direction: column; }
.header {
  background: #fff;
  display: flex;
  align-items: center;
  justify-content: space-between;
  border-bottom: 1px solid #e4e7ed;
  padding: 0 24px;
}
.logo { font-size: 18px; font-weight: 600; color: #1e3c72; }
.right { display: flex; align-items: center; gap: 12px; }
.username { color: #606266; }
.main { flex: 1; overflow: auto; }
.toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 16px;
}
.progress-cell { display: flex; flex-direction: column; gap: 4px; }
.progress-cell span { font-size: 12px; color: #606266; }
</style>
