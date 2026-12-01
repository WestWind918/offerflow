import http from './request'

export interface Resume {
  id: number
  title: string
  content: string | null
  isCurrent: number
  createdAt: string
}

export interface ResumeFact {
  id: number
  category: string
  title: string
  content: string
}

export interface ResumeVersion {
  id: number
  resumeId: number
  applicationId: number | null
  model: string
  promptVersion: string
  diffSummary: string
  content: string
  createdAt: string
}

export interface MatchResult {
  score: number
  matched: string[]
  gaps: string[]
  advice: string[]
  model: string
}

// ---- 母版 ----
export const listResumes = () => http.get<any, Resume[]>('/resumes')
export const createResume = (b: Partial<Resume>) => http.post<any, number>('/resumes', b)
export const updateResume = (id: number, b: Partial<Resume>) => http.put(`/resumes/${id}`, b)
export const setCurrentResume = (id: number) => http.post(`/resumes/${id}/current`)
export const deleteResume = (id: number) => http.delete(`/resumes/${id}`)

// ---- 事实库 ----
export const listFacts = () => http.get<any, ResumeFact[]>('/resume-facts')
export const createFact = (b: Partial<ResumeFact>) => http.post<any, number>('/resume-facts', b)
export const updateFact = (id: number, b: Partial<ResumeFact>) => http.put(`/resume-facts/${id}`, b)
export const deleteFact = (id: number) => http.delete(`/resume-facts/${id}`)

// ---- LLM ----
export const fromJd = (jdText: string, jdUrl?: string, company?: string) =>
  http.post<any, { positionId: number; company: string; title: string }>(
    '/positions/from-jd', { jdText, jdUrl, company })

export const matchApplication = (id: number) =>
  http.post<any, MatchResult>(`/applications/${id}/match`)

export const customizeApplication = (id: number, resumeId: number) =>
  http.post<any, { versionId: number; diffSummary: string; strippedRefs: number; content: string }>(
    `/applications/${id}/resume-versions`, { resumeId })

export const listVersions = (resumeId: number) =>
  http.get<any, ResumeVersion[]>(`/resumes/${resumeId}/versions`)

export const updateVersion = (id: number, content: string) =>
  http.put(`/resume-versions/${id}`, { content })

export const deleteVersion = (id: number) =>
  http.delete(`/resume-versions/${id}`)
