<template>
  <div class="login-page">
    <div class="login-card">
      <h1 class="title">协同填报系统</h1>
      <p class="subtitle">总分公司协同数据填报平台</p>
      <el-form :model="form" @submit.prevent="handleLogin">
        <el-form-item>
          <el-input v-model="form.username" placeholder="用户名" size="large" />
        </el-form-item>
        <el-form-item>
          <el-input
            v-model="form.password"
            type="password"
            placeholder="密码"
            size="large"
            show-password
          />
        </el-form-item>
        <el-button type="primary" size="large" style="width: 100%" @click="handleLogin">
          登 录
        </el-button>
      </el-form>
      <div class="tips">
        <p>默认账号：</p>
        <p>总公司管理员：admin / admin123</p>
        <p>分公司人员：bj01 / 123456</p>
      </div>
    </div>
  </div>
</template>

<script setup>
import { reactive } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { login } from '../api'
import { useUserStore } from '../stores/user'

const router = useRouter()
const userStore = useUserStore()
const form = reactive({ username: '', password: '' })

async function handleLogin() {
  if (!form.username || !form.password) {
    ElMessage.warning('请输入用户名和密码')
    return
  }
  try {
    const res = await login(form)
    userStore.setLogin(res.data)
    ElMessage.success('登录成功')
    router.push('/tasks')
  } catch (e) {
    // 拦截器已提示
  }
}
</script>

<style scoped>
.login-page {
  height: 100%;
  display: flex;
  align-items: center;
  justify-content: center;
  background: linear-gradient(135deg, #1e3c72 0%, #2a5298 100%);
}
.login-card {
  width: 400px;
  background: #fff;
  border-radius: 12px;
  padding: 40px;
  box-shadow: 0 10px 40px rgba(0, 0, 0, 0.2);
}
.title {
  text-align: center;
  font-size: 26px;
  color: #1e3c72;
}
.subtitle {
  text-align: center;
  color: #909399;
  margin: 8px 0 30px;
}
.tips {
  margin-top: 20px;
  font-size: 12px;
  color: #909399;
  line-height: 1.8;
}
</style>
