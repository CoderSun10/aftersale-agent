// 空墨盒图形：虚线方盒加条码短线，对应空态画板
function EmptyBoxIcon() {
  const widths = [3, 1, 2, 1, 4, 1, 1, 2];
  return (
    <div className="empty-box-icon" aria-hidden="true">
      <span className="empty-barcode">
        {widths.map((width, index) => (
          <i key={index} style={{ width }} />
        ))}
      </span>
    </div>
  );
}

export function EmptyBlock({ title, hint }: { title: string; hint?: string }) {
  return (
    <div className="empty-block">
      <EmptyBoxIcon />
      <div className="empty-title">{title}</div>
      {hint ? <div className="empty-hint">{hint}</div> : null}
    </div>
  );
}

export function FailBlock({ title, hint, onRetry }: { title: string; hint?: string; onRetry?: () => void }) {
  return (
    <div className="empty-block">
      <div className="empty-title fail">{title}</div>
      {hint ? <div className="empty-hint">{hint}</div> : null}
      {onRetry ? (
        <button type="button" className="button primary small" style={{ marginTop: 12 }} onClick={onRetry}>重新加载</button>
      ) : null}
    </div>
  );
}

// 整页失败态：对应失败画板，虚线墨盒 + 朱橙标题 + 重试/返回双动作，居中占据内容区
export function PageFailure({ title, hint, onRetry, onBack }: {
  title: string;
  hint?: string;
  onRetry?: () => void;
  onBack?: () => void;
}) {
  return (
    <div className="page-failure">
      <EmptyBoxIcon />
      <div className="empty-title fail">{title}</div>
      {hint ? <div className="empty-hint">{hint}</div> : null}
      <div className="page-failure-actions">
        {onBack ? (
          <button type="button" className="button secondary small" onClick={onBack}>返回列表</button>
        ) : null}
        {onRetry ? (
          <button type="button" className="button primary small" onClick={onRetry}>重新加载</button>
        ) : null}
      </div>
    </div>
  );
}

export function EmptyState({ children }: { children: React.ReactNode }) {
  return <div className="empty-state">{children}</div>;
}

export function ErrorNotice({ children }: { children: React.ReactNode }) {
  if (!children) return null;
  return <div className="error-notice" role="alert">{children}</div>;
}

export function SuccessNotice({ children }: { children: React.ReactNode }) {
  if (!children) return null;
  return <div className="success-notice" role="status">{children}</div>;
}
