import axios from 'axios'
import { ElMessage } from 'element-plus'

const http = axios.create({
  baseURL: '/api',
  timeout: 15000
})

// 请求拦截：统一注入 Bearer 令牌（对应后端 JWT 认证）
http.interceptors.request.use((config) => {
  const token = localStorage.getItem('lab_token')
  if (token) {
    config.headers.Authorization = `Bearer ${token}`
  }
  return config
})

/**
 * 响应拦截：后端统一返回 { code, message, data, traceId }。
 * code = 0 视为成功；其余按错误码给出可读提示，并把 401 统一踢回登录页。
 */
http.interceptors.response.use(
  (resp) => {
    const body = resp.data
    if (body && typeof body === 'object' && 'code' in body) {
      if (body.code === 0) {
        return body.data
      }
      ElMessage.error(body.message || '操作失败')
      return Promise.reject(Object.assign(new Error(body.message), { code: body.code }))
    }
    return body
  },
  (error) => {
    const status = error.response?.status
    const body = error.response?.data
    const msg = body?.message || error.message || '网络异常'

    if (status === 401) {
      localStorage.removeItem('lab_token')
      localStorage.removeItem('lab_user')
      if (!location.hash.includes('/login')) {
        ElMessage.warning('登录已失效，请重新登录')
        location.hash = '#/login'
      }
    } else if (body?.code === 40901) {
      ElMessage.warning(msg)
    } else {
      ElMessage.error(msg)
    }
    return Promise.reject(Object.assign(new Error(msg), { code: body?.code, status }))
  }
)

export default http

/** 后端字段与前端展示的枚举映射，集中一处便于维护口径。 */
export const LABELS = {
  labType: {
    TEACHING: '教学实验室',
    RESEARCH: '科研实验室',
    INNOVATION: '创新实验室',
    OPEN: '开放空间'
  },
  deviceStatus: {
    NORMAL: '完好',
    MAINTENANCE: '维修中',
    SCRAPPED: '已报废'
  },
  reservationStatus: {
    PENDING: '待审批',
    APPROVED: '已通过',
    REJECTED: '已拒绝',
    CANCELLED: '已取消',
    FINISHED: '已完成'
  },
  maintenanceStatus: {
    REPORTED: '待处理',
    PROCESSING: '维修中',
    DONE: '已结单',
    CLOSED: '已关闭'
  },
  faultType: {
    HARDWARE: '硬件故障',
    SOFTWARE: '软件故障',
    NETWORK: '网络故障',
    OTHER: '其他'
  },
  violationType: {
    NO_SHOW: '爽约未到',
    LATE_CANCEL: '临期取消',
    OVERDUE_RETURN: '设备逾期未还',
    DAMAGE: '设备损坏',
    OTHER: '其他违规'
  },
  roles: {
    STUDENT: '学生',
    TEACHER: '教师',
    LAB_ADMIN: '实验室管理员',
    SYS_ADMIN: '系统管理员'
  }
}

export const SLOT_LABELS = {
  1: '08:00-10:00',
  2: '10:00-12:00',
  3: '13:00-15:00',
  4: '15:00-17:00',
  5: '17:00-19:00',
  6: '19:00-21:00'
}

export function tagType(status) {
  return {
    PENDING: 'warning',
    APPROVED: 'success',
    REJECTED: 'danger',
    CANCELLED: 'info',
    FINISHED: 'primary',
    REPORTED: 'warning',
    PROCESSING: 'primary',
    DONE: 'success',
    CLOSED: 'info',
    NORMAL: 'success',
    MAINTENANCE: 'warning',
    SCRAPPED: 'danger'
  }[status] || 'info'
}
