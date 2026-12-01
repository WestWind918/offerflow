import http from './request'

export interface ParsedNotification {
  company: string | null
  position: string | null
  eventTime: string | null
  deadline: string | null
  url: string | null
}

export interface NotificationMessage {
  id: number
  rawText: string
  parsedResult: string
  scheduleTime: string | null
  processed: number
  createdAt: string
}

/** 粘贴原文 → 后端规则解析，返回 {id, parsed(JSON字符串)} */
export function parseNotification(rawText: string) {
  return http.post<any, { id: number; parsed: string }>('/notifications/parse', { rawText })
}

export function fetchNotifications(limit = 20) {
  return http.get<any, NotificationMessage[]>('/notifications', { params: { limit } })
}

/** 确认解析结果 → 生成投递（公司/岗位不存在会自动创建）；archiveJd 把原文存为岗位 JD 正文 */
export function confirmNotification(
  id: number,
  body: { companyName: string; positionTitle: string; deadline?: string; archiveJd?: boolean }
) {
  return http.post<any, number>(`/notifications/${id}/confirm`, body)
}
