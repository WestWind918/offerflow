<template>
  <div class="login-wrap">
    <el-card class="login-card">
      <el-tabs v-model="tab">
        <el-tab-pane label="登录" name="login">
          <el-form :model="form" @submit.prevent>
            <el-form-item>
              <el-input v-model="form.username" placeholder="用户名" />
            </el-form-item>
            <el-form-item>
              <el-input v-model="form.password" type="password" placeholder="密码" show-password />
            </el-form-item>
            <el-button type="primary" class="submit" :loading="loading" @click="onLogin">
              登录
            </el-button>
          </el-form>
        </el-tab-pane>
        <el-tab-pane label="注册" name="register">
          <el-form :model="form" @submit.prevent>
            <el-form-item>
              <el-input v-model="form.username" placeholder="用户名（3-32位）" />
            </el-form-item>
            <el-form-item>
              <el-input v-model="form.password" type="password" placeholder="密码（至少6位）" show-password />
            </el-form-item>
            <el-form-item>
              <el-input v-model="form.email" placeholder="提醒邮箱（可选）" />
            </el-form-item>
            <el-button type="success" class="submit" :loading="loading" @click="onRegister">
              注册
            </el-button>
          </el-form>
        </el-tab-pane>
      </el-tabs>
    </el-card>
  </div>
</template>

<script setup lang="ts">
import { reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { useUserStore } from '../stores/user'

const router = useRouter()
const user = useUserStore()
const tab = ref('login')
const loading = ref(false)
const form = reactive({ username: '', password: '', email: '' })

async function onLogin() {
  loading.value = true
  try {
    await user.login({ username: form.username, password: form.password })
    router.push('/board')
  } finally {
    loading.value = false
  }
}

async function onRegister() {
  loading.value = true
  try {
    await user.register({ ...form })
    router.push('/board')
  } finally {
    loading.value = false
  }
}
</script>

<style scoped>
.login-wrap {
  min-height: 100vh;
  display: flex;
  align-items: center;
  justify-content: center;
}
.login-card {
  width: 380px;
}
.submit {
  width: 100%;
}
</style>
