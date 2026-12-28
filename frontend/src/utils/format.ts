import type { AfterSaleStatus, AfterSaleType, EnabledStatus, OrderStatus, PayStatus, Role } from '../api/types';

export function money(value: number | null | undefined) {
  if (value === null || value === undefined) return '—';
  return `¥${Number(value).toFixed(2)}`;
}

export function textOrDash(value: string | null | undefined) {
  return value && value.trim() ? value : '—';
}

export function dateTime(value: string | null | undefined) {
  if (!value || !value.trim()) return '—';
  return value.replace('T', ' ').slice(0, 19);
}

export const payStatusLabel: Record<PayStatus, string> = {
  UNPAID: '未支付',
  PAID: '已支付'
};

export const orderStatusLabel: Record<OrderStatus, string> = {
  PENDING_SHIPMENT: '待发货',
  SHIPPED: '已发货',
  COMPLETED: '已完成',
  CLOSED: '已关闭'
};

export const afterSaleTypeLabel: Record<AfterSaleType, string> = {
  REFUND_ONLY: '仅退款',
  RETURN_REFUND: '退货退款',
  EXCHANGE: '换货'
};

export const afterSaleStatusLabel: Record<AfterSaleStatus, string> = {
  DRAFT: '草稿',
  SUBMITTED: '已提交',
  CLOSED: '已关闭'
};

export const roleLabel: Record<Role, string> = {
  ADMIN: '系统管理员',
  CUSTOMER_SERVICE: '客服'
};

export const enabledStatusLabel: Record<EnabledStatus, string> = {
  ENABLED: '启用',
  DISABLED: '停用'
};

// 状态点着色（MASTER：状态色只给 8px 圆点与文字色）
export function badgeTone(kind: string) {
  if (['PAID', 'SUBMITTED', 'ENABLED', 'COMPLETED'].includes(kind)) return 'success';
  if (['UNPAID', 'PENDING_SHIPMENT', 'DRAFT'].includes(kind)) return 'warning';
  if (['SHIPPED'].includes(kind)) return 'ink';
  if (['CLOSED', 'DISABLED'].includes(kind)) return 'neutral';
  return 'neutral';
}
