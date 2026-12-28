export function Pagination({ page, size, total, onPage }: {
  page: number;
  size: number;
  total: number;
  onPage: (page: number) => void;
}) {
  const pages = Math.max(1, Math.ceil(total / size));
  return (
    <div className="pagination">
      <span className="muted">共 {total} 条，第 {page} / {pages} 页</span>
      <div className="pagination-actions">
        <button type="button" className="button secondary small" disabled={page <= 1} onClick={() => onPage(page - 1)}>上一页</button>
        <button type="button" className="button secondary small" disabled={page >= pages} onClick={() => onPage(page + 1)}>下一页</button>
      </div>
    </div>
  );
}
