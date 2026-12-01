import http from './request'

export interface FunnelStage {
  stage: string
  stageRank: number
  reached: number
  prevReached: number | null
  convPct: number | null
  overallPct: number | null
}

export function fetchFunnel() {
  return http.get<any, FunnelStage[]>('/stats/funnel')
}

export interface WeeklySummary {
  since: string
  newApplications: {
    applicationId: number
    company: string
    position: string
    status: string
    createdAt: string
  }[]
  /** 按投递聚合：周初状态 → 当前状态 */
  changes: {
    applicationId: number
    company: string
    position: string
    fromStatus: string
    toStatus: string
    transitionCount: number
    remark: string | null
    at: string
  }[]
}

export function fetchWeekly() {
  return http.get<any, WeeklySummary>('/stats/weekly')
}
