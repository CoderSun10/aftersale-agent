import { badgeTone } from '../utils/format';

// 状态呈现：8px 圆点加着色文字，不用彩虹底（MASTER 数据边框一节）
export function StatusBadge({ kind, label }: { kind: string; label: string }) {
  return <span className={`status-dot-label ${badgeTone(kind)}`}>{label}</span>;
}
