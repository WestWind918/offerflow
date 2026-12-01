import http from './request'

export interface AttachmentMeta {
  id: number
  fileName: string
  mime: string
  size: number
  hasText: boolean
  textLength: number
  createdAt: string
}

export function fetchAttachments(positionId: number) {
  return http.get<any, AttachmentMeta[]>(`/positions/${positionId}/attachments`)
}

export function uploadAttachment(positionId: number, file: File) {
  const form = new FormData()
  form.append('file', file)
  return http.post<any, { id: number; fileName: string; hasText: boolean }>(
    `/positions/${positionId}/attachments`, form,
    { headers: { 'Content-Type': 'multipart/form-data' } }
  )
}

export function deleteAttachment(id: number) {
  return http.delete(`/attachments/${id}`)
}

export function fetchAttachmentText(id: number) {
  return http.get<any, string>(`/attachments/${id}/text`)
}

/** 原始文件走 blob（接口需要 Authorization 头，iframe/href 带不了） */
export function fetchAttachmentBlob(id: number, inline: boolean) {
  return http.get<any, Blob>(`/attachments/${id}/raw`, { params: { inline }, responseType: 'blob' })
}
