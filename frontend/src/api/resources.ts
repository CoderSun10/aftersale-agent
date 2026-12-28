import { api } from './client';
import type {
  AfterSaleType,
  AfterSaleView,
  AgentSession,
  AskResponse,
  EnabledStatus,
  LoginResponse,
  OrderInput,
  OrderStatus,
  OrderView,
  PageResult,
  PayStatus,
  Role,
  RuleView,
  SegmentSource,
  User
} from './types';

export const authApi = {
  login: (username: string, password: string) => api<LoginResponse>('/auth/login', {
    method: 'POST',
    body: { username, password }
  }),
  me: () => api<User>('/auth/me'),
  logout: () => api<{ success: boolean }>('/auth/logout', { method: 'POST', body: {} })
};

export const orderApi = {
  list: (params: { page: number; size: number; orderNo?: string; buyerName?: string; payStatus?: PayStatus | ''; orderStatus?: OrderStatus | '' }) =>
    api<PageResult<OrderView>>('/orders', { query: params }),
  detail: (id: number) => api<OrderView>(`/orders/${id}`),
  create: (input: OrderInput) => api<OrderView>('/orders', { method: 'POST', body: input }),
  update: (id: number, input: OrderInput) => api<OrderView>(`/orders/${id}`, { method: 'PUT', body: input })
};

export const ruleApi = {
  list: (params: { page: number; size: number; title?: string; status?: EnabledStatus | '' }) =>
    api<PageResult<RuleView>>('/rules', { query: params }),
  detail: (id: number) => api<RuleView>(`/rules/${id}`),
  create: (input: { title: string; content: string; status: EnabledStatus }) =>
    api<RuleView>('/rules', { method: 'POST', body: input }),
  update: (id: number, input: { title: string; content: string; status: EnabledStatus }) =>
    api<RuleView>(`/rules/${id}`, { method: 'PUT', body: input }),
  segmentSource: (id: number) => api<SegmentSource>(`/rule-segments/${id}`)
};

export const afterSaleApi = {
  list: (params: { page: number; size: number; orderNo?: string; type?: AfterSaleType | ''; status?: string }) =>
    api<PageResult<AfterSaleView>>('/after-sales', { query: params }),
  detail: (id: number) => api<AfterSaleView>(`/after-sales/${id}`),
  createDraft: (input: { orderNo: string; type: AfterSaleType; refundAmount: number; replyText: string }) =>
    api<AfterSaleView>('/after-sales/drafts', { method: 'POST', body: input }),
  updateDraft: (id: number, input: { type: AfterSaleType; refundAmount: number; replyText: string }) =>
    api<AfterSaleView>(`/after-sales/${id}/draft`, { method: 'PUT', body: input }),
  submit: (id: number) => api<AfterSaleView>(`/after-sales/${id}/submit`, { method: 'POST', body: {} }),
  close: (id: number) => api<AfterSaleView>(`/after-sales/${id}/close`, { method: 'POST', body: {} })
};

export const agentApi = {
  sessionByOrder: (orderId: number) => api<AgentSession>(`/agent/sessions/by-order/${orderId}`),
  detail: (id: number) => api<AgentSession>(`/agent/sessions/${id}`),
  ask: (id: number, input: { question: string; idempotencyKey?: string }) =>
    api<AskResponse>(`/agent/sessions/${id}/ask`, { method: 'POST', body: input })
};

export const userApi = {
  list: (params: { page: number; size: number; username?: string }) => api<PageResult<User>>('/users', { query: params }),
  create: (input: { username: string; password: string; role: Role }) => api<User>('/users', { method: 'POST', body: input }),
  update: (id: number, input: { role: Role; status: EnabledStatus }) => api<User>(`/users/${id}`, { method: 'PUT', body: input }),
  resetPassword: (id: number, password: string) => api<{ success: boolean }>(`/users/${id}/password`, { method: 'POST', body: { password } })
};
