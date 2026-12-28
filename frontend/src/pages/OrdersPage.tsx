import { useEffect, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { orderApi } from '../api/resources';
import type { OrderStatus, OrderView, PageResult, PayStatus } from '../api/types';
import { AppSelect } from '../components/AppSelect';
import { Pagination } from '../components/Pagination';
import { EmptyBlock, FailBlock } from '../components/PageState';
import { StatusBadge } from '../components/StatusBadge';
import { dateTime, money, orderStatusLabel, payStatusLabel, textOrDash } from '../utils/format';

const ALL = 'ALL';

export function OrdersPage() {
  const navigate = useNavigate();
  const [orderNo, setOrderNo] = useState('');
  const [buyerName, setBuyerName] = useState('');
  const [payStatus, setPayStatus] = useState(ALL);
  const [orderStatus, setOrderStatus] = useState(ALL);
  const [applied, setApplied] = useState({ orderNo: '', buyerName: '', payStatus: ALL, orderStatus: ALL });
  const [page, setPage] = useState(1);
  const [result, setResult] = useState<PageResult<OrderView>>({ records: [], total: 0, page: 1, size: 10 });
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [reloadTick, setReloadTick] = useState(0);

  useEffect(() => {
    let cancelled = false;
    setLoading(true);
    setError('');
    orderApi.list({
      page,
      size: 10,
      orderNo: applied.orderNo,
      buyerName: applied.buyerName,
      payStatus: applied.payStatus === ALL ? '' : applied.payStatus as PayStatus,
      orderStatus: applied.orderStatus === ALL ? '' : applied.orderStatus as OrderStatus
    }).then((data) => {
      if (!cancelled) setResult(data);
    }).catch(() => {
      if (!cancelled) setError('订单列表加载失败，请重试');
    }).finally(() => {
      if (!cancelled) setLoading(false);
    });
    return () => {
      cancelled = true;
    };
  }, [page, applied, reloadTick]);

  function search() {
    setPage(1);
    setApplied({ orderNo: orderNo.trim(), buyerName: buyerName.trim(), payStatus, orderStatus });
  }

  function reset() {
    setOrderNo('');
    setBuyerName('');
    setPayStatus(ALL);
    setOrderStatus(ALL);
    setPage(1);
    setApplied({ orderNo: '', buyerName: '', payStatus: ALL, orderStatus: ALL });
  }

  return (
    <div className="page-stack">
      <div className="page-heading">
        <div>
          <h1>订单</h1>
          <p>先核对订单事实，再进入售后办理。</p>
        </div>
        <button type="button" className="button primary" onClick={() => navigate('/orders/new')}>新建订单</button>
      </div>

      <div className="filter-strip">
        <div className="filter-input">
          <input value={orderNo} onChange={(event) => setOrderNo(event.target.value)} placeholder="输入订单号" aria-label="订单号" />
        </div>
        <div className="filter-input" style={{ width: 160 }}>
          <input value={buyerName} onChange={(event) => setBuyerName(event.target.value)} placeholder="输入买家姓名" aria-label="买家姓名" />
        </div>
        <div className="filter-select">
          <AppSelect value={payStatus} onChange={setPayStatus} ariaLabel="支付状态" options={[
            { value: ALL, label: '支付状态：全部' },
            { value: 'UNPAID', label: '未支付' },
            { value: 'PAID', label: '已支付' }
          ]} />
        </div>
        <div className="filter-select">
          <AppSelect value={orderStatus} onChange={setOrderStatus} ariaLabel="订单状态" options={[
            { value: ALL, label: '订单状态：全部' },
            { value: 'PENDING_SHIPMENT', label: '待发货' },
            { value: 'SHIPPED', label: '已发货' },
            { value: 'COMPLETED', label: '已完成' },
            { value: 'CLOSED', label: '已关闭' }
          ]} />
        </div>
        <button type="button" className="button primary" onClick={search}>查询</button>
        <button type="button" className="button secondary" onClick={reset}>重置</button>
      </div>

      <section className="panel table-surface">
        {error ? (
          <FailBlock title="订单列表加载失败，请重试" hint="网络或服务暂时不可用，数据未丢失。" onRetry={() => setReloadTick((tick) => tick + 1)} />
        ) : (
          <>
            <table className="data-table">
              <thead>
                <tr>
                  <th>订单号</th>
                  <th>买家</th>
                  <th>支付状态</th>
                  <th>订单状态</th>
                  <th className="numeric">实付金额</th>
                  <th>物流单号</th>
                  <th className="numeric">更新时间</th>
                </tr>
              </thead>
              <tbody>
                {result.records.map((order) => (
                  <tr key={order.id}>
                    <td><Link className="table-link cell-mono" to={`/orders/${order.id}`}>{order.orderNo}</Link></td>
                    <td>{order.buyerName}</td>
                    <td><StatusBadge kind={order.payStatus} label={payStatusLabel[order.payStatus]} /></td>
                    <td><StatusBadge kind={order.orderStatus} label={orderStatusLabel[order.orderStatus]} /></td>
                    <td className="numeric">{money(order.paidAmount)}</td>
                    <td className="cell-mono" style={{ color: order.logisticsNo ? undefined : 'var(--color-faint)' }}>{textOrDash(order.logisticsNo)}</td>
                    <td className="numeric col-time">{dateTime(order.updatedAt)}</td>
                  </tr>
                ))}
              </tbody>
            </table>
            {!loading && result.records.length === 0 && (
              <EmptyBlock title="暂无订单数据" hint="点击右上角「新建订单」录入第一笔，或调整筛选后重新查询。" />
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
