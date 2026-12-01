import http from './request'

export interface Company {
  id: number
  name: string
  industry?: string
  note?: string
}

export interface Position {
  id: number
  companyId: number
  title: string
  jdUrl?: string
  tags?: string
  note?: string
}

export function fetchCompanies(params: { pageNo?: number; pageSize?: number; keyword?: string }) {
  return http.get<any, { records: Company[]; total: number }>('/companies', { params })
}

export function createCompany(body: Partial<Company>) {
  return http.post<any, number>('/companies', body)
}

export function updateCompany(id: number, body: Partial<Company>) {
  return http.put(`/companies/${id}`, body)
}

export function deleteCompany(id: number) {
  return http.delete(`/companies/${id}`)
}

export function fetchPositions(params: { pageNo?: number; pageSize?: number; companyId?: number }) {
  return http.get<any, { records: Position[]; total: number }>('/positions', { params })
}

export function createPosition(body: Partial<Position>) {
  return http.post<any, number>('/positions', body)
}

export function updatePosition(id: number, body: Partial<Position>) {
  return http.put(`/positions/${id}`, body)
}

export function deletePosition(id: number) {
  return http.delete(`/positions/${id}`)
}

// ---- 共享目录缓存：列表/看板用 positionId 反查"公司 · 岗位"展示名 ----
let cache: Promise<Catalog> | null = null

export interface Catalog {
  companies: Company[]
  positions: Position[]
  positionLabel: (id: number) => string
}

async function build(): Promise<Catalog> {
  const [c, p] = await Promise.all([
    fetchCompanies({ pageNo: 1, pageSize: 500 }),
    fetchPositions({ pageNo: 1, pageSize: 500 })
  ])
  const companyMap = new Map(c.records.map((x) => [x.id, x.name]))
  const posMap = new Map(p.records.map((x) => [x.id, x]))
  return {
    companies: c.records,
    positions: p.records,
    positionLabel: (id: number) => {
      const pos = posMap.get(id)
      if (!pos) return `岗位 #${id}`
      const comp = companyMap.get(pos.companyId)
      return comp ? `${comp} · ${pos.title}` : pos.title
    }
  }
}

/** 缓存一份目录数据；管理页增删改后调用 invalidateCatalog() 失效 */
export function loadCatalog(): Promise<Catalog> {
  if (!cache) cache = build()
  return cache
}

export function invalidateCatalog() {
  cache = null
}
