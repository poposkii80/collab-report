<template>
  <div class="layout">
    <el-header class="header">
      <div class="left">
        <el-button link @click="router.push('/tasks')">← 返回</el-button>
        <span class="title">在线填报：{{ task?.name }}</span>
      </div>
      <div class="right">
        <span class="deadline" v-if="task?.deadline">截止：{{ fmt(task.deadline) }}</span>
      </div>
    </el-header>

    <el-main class="main" v-loading="loading">
      <template v-if="task">
        <!-- 操作栏 -->
        <el-card class="toolbar-card">
          <div class="toolbar">
            <div class="left-btns">
              <el-button size="small" @click="downloadTemplate">下载模板</el-button>
              <el-upload
                :auto-upload="false"
                :show-file-list="false"
                accept=".xlsx,.xls"
                :on-change="onImport"
              >
                <el-button size="small" type="warning">导入本地已填写文件</el-button>
              </el-upload>
              <el-button size="small" @click="addRows">+ 加行</el-button>
              <el-button size="small" @click="clearTable">清空</el-button>
            </div>
            <el-button type="primary" :loading="submitting" @click="handleSubmit">
              确认提交
            </el-button>
          </div>
        </el-card>

        <!-- 在线表格 -->
        <div class="sheet-wrap">
          <div ref="container" class="sheet-container"></div>
        </div>
      </template>
    </el-main>
  </div>
</template>

<script setup>
import { ref, onMounted, onBeforeUnmount, nextTick } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { createUniver, LocaleType, mergeLocales } from '@univerjs/presets'
import { UniverSheetsCorePreset } from '@univerjs/preset-sheets-core'
import UniverPresetSheetsCoreZhCN from '@univerjs/preset-sheets-core/locales/zh-CN'
import '@univerjs/preset-sheets-core/lib/index.css'
import * as XLSX from 'xlsx'
import { getTask, getMySubmission, submitTask, downloadTemplate as downloadTemplateApi } from '../api'

const route = useRoute()
const router = useRouter()

const task = ref(null)
const loading = ref(false)
const submitting = ref(false)
const container = ref(null)

let univer = null
let univerAPI = null
let headers = []

function fmt(t) {
  if (!t) return '-'
  return t.replace('T', ' ')
}

// 列号转 A1 格式
function colLetter(index) {
  let s = ''
  let n = index
  while (n >= 0) {
    s = String.fromCharCode((n % 26) + 65) + s
    n = Math.floor(n / 26) - 1
  }
  return s
}

function rangeString(startRow, startCol, rowCount, colCount) {
  const start = `${colLetter(startCol)}${startRow + 1}`
  const end = `${colLetter(startCol + colCount - 1)}${startRow + rowCount}`
  return `${start}:${end}`
}

function initUniver() {
  if (!container.value) return
  const { univer: u, univerAPI: api } = createUniver({
    locale: LocaleType.ZH_CN,
    locales: {
      [LocaleType.ZH_CN]: mergeLocales(UniverPresetSheetsCoreZhCN)
    },
    presets: [
      UniverSheetsCorePreset({
        container: container.value,
        header: false,
        toolbar: false,
        contextMenu: false,
        formulaBar: false
      })
    ]
  })
  univer = u
  univerAPI = api
  api.createWorkbook({})
}

function getActiveSheet() {
  const workbook = univerAPI?.getActiveWorkbook()
  return workbook?.getActiveSheet()
}

// 等待 sheet 就绪（Univer 工作表初始化是异步的）
async function waitForSheet(maxRetries = 20) {
  for (let i = 0; i < maxRetries; i++) {
    const sheet = getActiveSheet()
    if (sheet) return sheet
    await new Promise((r) => setTimeout(r, 50))
  }
  return null
}

async function writeHeaders(h) {
  if (!h || h.length === 0) return
  const sheet = await waitForSheet()
  if (!sheet) return
  const range = rangeString(0, 0, 1, h.length)
  sheet.getRange(range).setValues([h])
}

async function writeData(rows) {
  if (!rows || rows.length === 0) return
  const sheet = await waitForSheet()
  if (!sheet) return
  const colCount = Math.max(headers.length, rows[0]?.length || 1)
  const range = rangeString(1, 0, rows.length, colCount)
  sheet.getRange(range).setValues(rows)
}

function readData() {
  const sheet = getActiveSheet()
  if (!sheet) return []
  const snapshot = sheet.getSheet().getSnapshot()
  const cellData = snapshot.cellData || {}
  const rows = []
  let maxRow = 0
  Object.keys(cellData).forEach((r) => {
    maxRow = Math.max(maxRow, parseInt(r, 10))
  })
  for (let r = 1; r <= maxRow; r++) {
    const rowCells = cellData[r] || {}
    const row = []
    for (let c = 0; c < headers.length; c++) {
      const cell = rowCells[c]
      row.push(cell ? String(cell.v ?? '') : '')
    }
    if (row.some((v) => v !== '')) {
      rows.push(row)
    }
  }
  return rows
}

// 判断某行是否为「标题行」：只有一个非空单元格
function isTitleRow(row) {
  const nonEmpty = row.filter((v) => String(v ?? '').trim() !== '').length
  return nonEmpty <= 1
}

// 判断某行是否为「表头行」：与模板表头高度匹配
function isHeaderRow(row) {
  if (!headers.length || !row) return false
  const r = row.map((v) => String(v ?? '').trim())
  const h = headers.map((v) => String(v ?? '').trim())
  let match = 0
  h.forEach((col, i) => {
    if (r[i] && r[i] === col) match++
  })
  // 至少匹配一半以上列，视为表头行
  return match >= h.length / 2
}

function onImport(uploadFile) {
  const file = uploadFile.raw
  const reader = new FileReader()
  reader.onload = (e) => {
    try {
      const data = new Uint8Array(e.target.result)
      const workbook = XLSX.read(data, { type: 'array' })
      const firstSheet = workbook.Sheets[workbook.SheetNames[0]]
      const matrix = XLSX.utils.sheet_to_json(firstSheet, { header: 1, defval: '' })
      if (matrix.length === 0) {
        ElMessage.warning('文件为空')
        return
      }
      // 智能提取数据行：跳过标题行和表头行
      const dataRows = matrix.filter((row) => {
        if (isTitleRow(row)) return false
        if (isHeaderRow(row)) return false
        return true
      })
      if (dataRows.length === 0) {
        ElMessage.warning('未识别到有效数据行')
        return
      }
      // 追加到现有数据后面
      const existing = readData()
      const normalized = dataRows.map((r) => {
        const row = Array(headers.length).fill('')
        for (let i = 0; i < headers.length; i++) {
          row[i] = r[i] != null ? String(r[i]) : ''
        }
        return row
      })
      const merged = existing.concat(normalized)
      writeData(merged)
      ElMessage.success(`已追加导入 ${dataRows.length} 行数据，请确认后提交`)
    } catch (err) {
      ElMessage.error('解析 Excel 失败：' + err.message)
    }
  }
  reader.readAsArrayBuffer(file)
}

function addRows() {
  const rows = readData()
  rows.push(Array(headers.length).fill(''))
  writeData(rows)
}

function clearTable() {
  const sheet = getActiveSheet()
  if (!sheet) return
  const snapshot = sheet.getSheet().getSnapshot()
  const cellData = snapshot.cellData || {}
  let maxRow = 0
  Object.keys(cellData).forEach((r) => { maxRow = Math.max(maxRow, parseInt(r, 10)) })
  if (maxRow >= 1) {
    const range = rangeString(1, 0, maxRow, Math.max(headers.length, 1))
    sheet.getRange(range).clear()
  }
}

async function handleSubmit() {
  const rows = readData()
  if (rows.length === 0) {
    ElMessage.warning('请先填写数据')
    return
  }
  const dataJson = JSON.stringify(rows)
  const fd = new FormData()
  fd.append('dataJson', dataJson)
  submitting.value = true
  try {
    await submitTask(task.value.id, fd)
    ElMessage.success('提交成功')
    router.push(`/tasks/${task.value.id}`)
  } finally {
    submitting.value = false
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

onMounted(async () => {
  loading.value = true
  try {
    const res = await getTask(route.params.id)
    task.value = res.data
    headers = JSON.parse(res.data.templateHeaders || '[]')
    if (headers.length === 0) {
      headers = ['列1', '列2', '列3']
    }
    // 等待 DOM 渲染完成，确保 container 存在
    await nextTick()
    initUniver()
    writeHeaders(headers)
    try {
      const subRes = await getMySubmission(route.params.id)
      if (subRes.data) {
        const rows = JSON.parse(subRes.data)
        writeData(rows)
        ElMessage.info('已加载上次填写的数据，可继续编辑')
      }
    } catch (e) {
      // 无历史数据，忽略
    }
  } catch (err) {
    ElMessage.error('加载失败：' + err.message)
  } finally {
    loading.value = false
  }
})

onBeforeUnmount(() => {
  try {
    univer?.dispose()
  } catch (e) {}
  univer = null
  univerAPI = null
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
.left { display: flex; align-items: center; gap: 12px; }
.title { font-size: 16px; font-weight: 600; }
.deadline { color: #f56c6c; font-size: 13px; }
.main { flex: 1; overflow: auto; max-width: 1200px; width: 100%; margin: 0 auto; }
.toolbar-card { margin-bottom: 16px; }
.toolbar { display: flex; justify-content: space-between; align-items: center; }
.left-btns { display: flex; align-items: center; gap: 8px; }
.sheet-wrap {
  border: 1px solid #e4e7ed;
  border-radius: 4px;
  overflow: hidden;
}
.sheet-container {
  width: 100%;
  height: 620px;
  background: #fff;
}
</style>
