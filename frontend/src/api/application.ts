import http from './request'

export interface AppStatus {
  name: string
  label: string
  next: string[]
}

export interface Application {
  id: number
  positionId: number
  status: string
  nextActionDeadline: string | null
  version: number
  updatedAt: string
}

export function fetchApplications(params: { pageNo?: number; pageSize?: number; status?: string }) {
  return http.get<any, { records: Application[]; total: number }>('/applications', { params })
}

export function fetchStatuses() {
  return http.get<any, { statuses: AppStatus[] }>('/applications/statuses')
}

export function createApplication(positionId: number) {
  return http.post<any, number>('/applications', null, { params: { positionId } })
}

export function transitionApplication(
  id: number,
  body: { toStatus: string; remark?: string; nextActionDeadline?: string }
) {
  return http.put(`/applications/${id}/transition`, body)
}

export function fetchTimeline(id: number) {
  return http.get<any, any[]>(`/applications/${id}/timeline`)
}

export function fetchCredentials(id: number) {
  return http.get<any, Record<string, string>>(`/applications/${id}/credentials`)
}

export function saveCredentials(id: number, credentials: Record<string, string>) {
  return http.put(`/applications/${id}/credentials`, credentials)
}
