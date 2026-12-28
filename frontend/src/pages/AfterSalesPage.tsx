import { useEffect, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { afterSaleApi } from '../api/resources';
import type { AfterSaleType, AfterSaleView, PageResult } from '../api/types';
import { AppSelect } from '../components/AppSelect';
import { Pagination } from '../components/Pagination';
import { EmptyBlock, FailBlock } from '../components/PageState';
import { StatusBadge } from '../components/StatusBadge';
import { afterSaleStatusLabel, afterSaleTypeLabel, dateTime, money } from '../utils/format';

const ALL = 'ALL';

export function AfterSalesPage() {
  const navigate = useNavigate();
  const [orderNo, setOrderNo] = useState('');
  const [type, setType] = useState(ALL);
  const [status, setStatus] = useState(ALL);
  const [applied, setApplied] = useState({ orderNo: '', type: ALL, status: ALL });
  const [page, setPage] = useState(1);
  const [result, setResult] = useState<PageResult<AfterSaleView>>({ records: [], total: 0, page: 1, size: 10 });
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [reloadTick, setReloadTick] = useState(0);

  useEffect(() => {
    let cancelled = false;
    setLoading(true);
    setError('');
    afterSaleApi.list({
      page,
      size: 10,
      orderNo: applied.orderNo,
      type: applied.type === ALL ? '' : applied.type as AfterSaleType,
      status: applied.status === ALL ? '' : applied.status
    }).then((data) => {
      if (!cancelled) setResult(data);
    }).catch(() => {
      if (!cancelled) setError('售后列表加载失败，请重试');
    }).finally(() => {
      if (!cancelled) setLoading(false);
    });
    return () => {
      cancelled = true;
    };
  }, [page, applied, reloadTick]);

  function search() {
    setPage(1);
    setApplied({ orderNo: orderNo.trim(), type, status });
  }

  function reset() {
    setOrderNo('');
    setType(ALL);
    setStatus(ALL);
    setPage(1);
    setApplied({ orderNo: '', type: ALL, status: ALL });
  }

  return (
    <div className="page-stack">
      <div className="page-heading">
        <div>
          <h1>售后</h1>
          <p>草稿由人核对后提交；提交与关闭始终由人确认。</p>
        </div>
        <button type="button" className="button primary" onClick={() => navigate('/after-sales/new')}>新建草稿</button>
      </div>

      <div className="filter-strip">
        <div className="filter-input">
          <input value={orderNo} onChange={(event) => setOrderNo(event.target.value)} placeholder="输入订单号" aria-label="订单号" />
        </div>
        <div className="filter-select">
          <AppSelect value={type} onChange={setType} ariaLabel="类型" options={[
            { value: ALL, label: '类型：全部' },
            { value: 'REFUND_ONLY', label: '仅退款' },
            { value: 'RETURN_REFUND', label: '退货退款' },
            { value: 'EXCHANGE', label: '换货' }
          ]} />
        </div>
        <div className="filter-select">
          <AppSelect value={status} onChange={setStatus} ariaLabel="状态" options={[
            { value: ALL, label: '状态：全部' },
            { value: 'DRAFT', label: '草稿' },
            { value: 'SUBMITTED', label: '已提交' },
            { value: 'CLOSED', label: '已关闭' }
          ]} />
        </div>
        <button type="button" className="button primary" onClick={search}>查询</button>
        <button type="button" className="button secondary" onClick={reset}>重置</button>
      </div>

      <section className="panel table-surface">
        {error ? (
          <FailBlock title="售后列表加载失败，请重试" hint="网络或服务暂时不可用，数据未丢失。" onRetry={() => setReloadTick((tick) => tick + 1)} />
        ) : (
          <>
            <table className="data-table">
              <thead>
                <tr>
                  <th>售后单号</th>
                  <th>订单号</th>
                  <th>类型</th>
                  <th>状态</th>
                  <th className="numeric">退款金额</th>
                  <th>创建人</th>
                  <th className="numeric">更新时间</th>
                </tr>
              </thead>
              <tbody>
                {result.records.map((item) => (
                  <tr key={item.id}>
                    <td><Link className="table-link cell-mono" to={`/after-sales/${item.id}`}>{item.afterSaleNo}</Link></td>
                    <td className="cell-mono" style={{ color: 'var(--color-muted)' }}>{item.orderNo}</td>
                    <td>{afterSaleTypeLabel[item.type]}</td>
                    <td><StatusBadge kind={item.status} label={afterSaleStatusLabel[item.status]} /></td>
                    <td className="numeric">{money(item.refundAmount)}</td>
                    <td className="cell-mono" style={{ color: 'var(--color-muted)' }}>{item.createdByName || '—'}</td>
                    <td className="numeric col-time">{dateTime(item.updatedAt)}</td>
                  </tr>
                ))}
              </tbody>
            </table>
            {!loading && result.records.length === 0 && (
              <EmptyBlock title="暂无售后数据" hint="从订单详情进入办理页，或点击右上角「新建草稿」。" />
            )}
            {loading && <div className="empty-state">正在加载…</div>}
            {!loading && result.records.length > 0 && (
              <Pagination page={page} size={10} total={result.total} onPage={setPage} />
            )}
          </>
        )}
      </section>
    </div>
  );
}
