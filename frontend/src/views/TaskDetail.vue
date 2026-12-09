<template>
  <div class="layout">
    <el-header class="header">
      <div class="left">
        <el-button link @click="router.push('/tasks')">← 返回</el-button>
        <span class="title">{{ task?.name }}</span>
      </div>
      <div class="right">
        <el-button v-if="userStore.isHQ" size="small" @click="downloadTemplate">
          下载模板
        </el-button>
      </div>
    </el-header>

    <el-main class="main" v-loading="loading">
      <template v-if="task">
        <el-descriptions :column="2" border style="margin-bottom: 20px">
          <el-descriptions-item label="任务说明">
            {{ task.description || '-' }}
          </el-descriptions-item>
          <el-descriptions-item label="填报时间">
            {{ fmt(task.startTime) }} ~ {{ fmt(task.deadline) }}
          </el-descriptions-item>
          <el-descriptions-item label="创建人">{{ task.creatorName }}</el-descriptions-item>
          <el-descriptions-item label="模板文件">{{ task.templateFileName || '未上传' }}</el-descriptions-item>
        </el-descriptions>

        <!-- 总公司：状态看板 + 合并下载 -->
        <template v-if="userStore.isHQ">
          <el-card>
            <template #header>
              <div class="card-header">
                <span>填报状态</span>
                <span class="stat">
                  已提报 <b class="green">{{ task.submittedCount }}</b> 人 ·
                  未提报 <b class="red">{{ task.unsubmittedCount }}</b> 人 ·
                  共 {{ task.totalCount }} 人
                </span>
              </div>
            </template>
            <el-table :data="task.assignees" border @selection-change="onSelectionChange">
              <el-table-column type="selection" width="50" :selectable="(row) => row.submitted" />
              <el-table-column prop="name" label="姓名" />
              <el-table-column prop="companyName" label="所属单位" />
              <el-table-column label="提交状态" width="100">
                <template #default="{ row }">
                  <el-tag v-if="row.submitted" type="success" size="small">已提报</el-tag>
                  <el-tag v-else type="danger" size="small">未提报</el-tag>
                </template>
              </el-table-column>
              <el-table-column label="提交时间" width="180">
                <template #default="{ row }">{{ fmt(row.submittedAt) }}</template>
              </el-table-column>
              <el-table-column label="操作" width="100" fixed="right">
                <template #default="{ row }">
                  <el-button
                    v-if="row.submitted"
                    link
                    type="primary"
                    size="small"
                    @click="openPreview(row)"
                  >
                    查看数据
                  </el-button>
                  <span v-else style="color: #c0c4cc">-</span>
                </template>
              </el-table-column>
            </el-table>
            <div style="margin-top: 16px; display: flex; gap: 12px">
              <el-button
                type="primary"
                :disabled="!selected.length"
                @click="handleMerge"
              >
                合并下载（已选 {{ selected.length }} 家单位）
              </el-button>
            </div>
          </el-card>
        </template>

        <!-- 分公司：填报入口 -->
        <template v-else>
          <el-card>
            <template #header>我的填报</template>
            <div v-if="myAssignee?.submitted" class="submitted-box">
              <el-result icon="success" title="已完成填报" :sub-title="`提交时间：${fmt(myAssignee.submittedAt)}`">
                <template #extra>
                  <el-button type="primary" @click="router.push(`/tasks/${task.id}/fill`)">
                    查看 / 重新编辑
                  </el-button>
                </template>
              </el-result>
            </div>
            <div v-else class="fill-box">
              <p style="margin-bottom: 16px; color: #606266">
                请在下方在线表格中直接填写，也可下载模板填写后导入。
              </p>
              <div style="display: flex; gap: 12px">
                <el-button @click="downloadTemplate">下载模板</el-button>
                <el-button type="primary" @click="router.push(`/tasks/${task.id}/fill`)">
                  在线填报
                </el-button>
              </div>
            </div>
          </el-card>
        </template>

        <!-- 预览填报数据对话框（总公司） -->
        <el-dialog
          v-model="previewVisible"
          :title="`${previewCompany} · 填报数据`"
          width="820px"
          top="6vh"
          destroy-on-close
        >
          <div v-loading="previewLoading">
            <el-empty v-if="!previewRows.length" description="暂无填报数据" />
            <el-table v-else :data="previewRows" border max-height="480" size="small">
              <el-table-column
                v-for="(h, i) in previewHeaders"
                :key="i"
                :prop="`col${i}`"
                :label="h"
                min-width="120"
                show-overflow-tooltip
              />
            </el-table>
          </div>
        </el-dialog>
      </template>
    </el-main>
  </div>
</template>

<script setup>
import { ref, computed, onMounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { getTask, mergeDownload, downloadTemplate as downloadTemplateApi, getAssigneeSubmission } from '../api'
import { useUserStore } from '../stores/user'

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()

const task = ref(null)
const loading = ref(false)
const selected = ref([])

// 预览相关
const previewVisible = ref(false)
const previewLoading = ref(false)
const previewHeaders = ref([])
const previewRows = ref([])
const previewCompany = ref('')

const myAssignee = computed(() => {
  if (!task.value) return null
  return task.value.assignees?.find(a => a.userId === userStore.user?.id) || null
})

function fmt(t) {
  if (!t) return '-'
  return t.replace('T', ' ')
}

async function load() {
  loading.value = true
  try {
    const res = await getTask(route.params.id)
    task.value = res.data
  } finally {
    loading.value = false
  }
}

function onSelectionChange(rows) {
  selected.value = rows
}

async function openPreview(row) {
  previewVisible.value = true
  previewLoading.value = true
  previewCompany.value = row.companyName || row.name
  previewHeaders.value = []
  previewRows.value = []
  try {
    const res = await getAssigneeSubmission(task.value.id, row.id)
    const d = res.data
    const headers = d.headers || []
    const rows = d.rows || []
    previewHeaders.value = headers
    // 转为对象数组，便于 el-table 用 col0/col1... 展示
    previewRows.value = rows.map(r => {
      const obj = {}
      headers.forEach((h, i) => { obj[`col${i}`] = r[i] ?? '' })
      return obj
    })
  } catch (e) {
    ElMessage.error('加载填报数据失败')
  } finally {
    previewLoading.value = false
  }
}

async function handleMerge() {
  const ids = selected.value.map(a => a.id)
  try {
    const res = await mergeDownload(task.value.id, ids)
    const blob = new Blob([res.data], {
      type: 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet'
    })
    const url = URL.createObjectURL(blob)
    const a = document.createElement('a')
    a.href = url
    a.download = `合并填报结果_${task.value.name}.xlsx`
    a.click()
    URL.revokeObjectURL(url)
    ElMessage.success('合并下载成功')
  } catch (e) {
    // 拦截器已提示
  }
}

async function downloadTemplate() {
  try {
    const res = await downloadTemplateApi(task.value.id)
    const blob = new Blob([res.data])
    const url = URL.createObjectURL(blob)
    const a = document.createElement('a')
    a.href = url
    a.download = task.value.templateFileName || 'template.xlsx'
    a.click()
    URL.revokeObjectURL(url)
  } catch (e) {
    // 拦截器已提示
  }
}

onMounted(load)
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
.left { display: flex; align-items: center; gap: 12px; }
.title { font-size: 16px; font-weight: 600; }
.main { flex: 1; overflow: auto; max-width: 1100px; width: 100%; margin: 0 auto; }
.card-header { display: flex; justify-content: space-between; align-items: center; }
.stat { font-size: 14px; }
.green { color: #67c23a; }
.red { color: #f56c6c; }
.submitted-box { padding: 20px 0; }
.fill-box { padding: 20px 0; }
</style>
