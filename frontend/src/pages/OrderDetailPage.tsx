import { useEffect, useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router-dom';
import { errorMessage } from '../api/client';
import { afterSaleApi, orderApi } from '../api/resources';
import type { AfterSaleView, OrderView } from '../api/types';
import { EmptyState, ErrorNotice, PageFailure } from '../components/PageState';
import { StatusBadge } from '../components/StatusBadge';
import { afterSaleStatusLabel, afterSaleTypeLabel, dateTime, money, orderStatusLabel, payStatusLabel, textOrDash } from '../utils/format';

// 订单详情：单据全宽，实付金额为主角的事实抬头，商品行与合计居中，操作在抬头右侧
export function OrderDetailPage() {
  const { id } = useParams();
  const navigate = useNavigate();
  const [order, setOrder] = useState<OrderView | null>(null);
  const [afterSales, setAfterSales] = useState<AfterSaleView[]>([]);
  const [error, setError] = useState('');
  const [loading, setLoading] = useState(true);
  const [reloadTick, setReloadTick] = useState(0);

  useEffect(() => {
    let cancelled = false;
    setLoading(true);
    orderApi.detail(Number(id)).then(async (data) => {
      if (cancelled) return;
      setOrder(data);
      try {
        const list = await afterSaleApi.list({ page: 1, size: 20, orderNo: data.orderNo });
        if (!cancelled) setAfterSales(list.records);
      } catch {
        if (!cancelled) setAfterSales([]);
      }
    }).catch((err) => {
      if (!cancelled) setError(errorMessage(err, '订单不存在'));
    }).finally(() => {
      if (!cancelled) setLoading(false);
    });
    return () => {
      cancelled = true;
    };
  }, [id, reloadTick]);

  function editOrder() {
    if (order?.orderStatus === 'CLOSED') {
      setError('已关闭的订单不能再修改');
      return;
    }
    navigate(`/orders/${id}/edit`);
  }

  function openAfterSale() {
    if (order?.orderStatus === 'CLOSED') {
      setError('已关闭订单不能新建售后');
      return;
    }
    navigate(`/orders/${id}/agent`);
  }

  if (loading) return <div className="panel empty-state">正在加载…</div>;
  if (!order) {
    return (
      <PageFailure
        title={error || '订单不存在'}
        hint="订单可能已被删除，或链接中的编号有误。你可以返回列表重新选择。"
        onRetry={() => { setError(''); setLoading(true); setReloadTick((tick) => tick + 1); }}
        onBack={() => navigate('/orders')}
      />
    );
  }

  return (
    <div className="page-stack">
      <div className="page-heading">
        <div>
          <h1>订单</h1>
          <p className="mono" style={{ fontSize: 15 }}>{order.orderNo}</p>
        </div>
        <div className="heading-actions">
          <button type="button" className="button secondary" onClick={() => navigate('/orders')}>返回列表</button>
          <button type="button" className="button primary" onClick={editOrder}>编辑</button>
          <button type="button" className="button accent" onClick={openAfterSale}>办理售后</button>
        </div>
      </div>
      <ErrorNotice>{error}</ErrorNotice>

      <section className="document">
        <div className="doc-section">
          <div className="doc-amount-lead">
            <div className="amount-block">
              <span>实付金额</span>
              <strong>{money(order.paidAmount)}</strong>
            </div>
            <div className="doc-statuses">
              <StatusBadge kind={order.payStatus} label={payStatusLabel[order.payStatus]} />
              <StatusBadge kind={order.orderStatus} label={orderStatusLabel[order.orderStatus]} />
            </div>
          </div>
          <div className="doc-facts" style={{ marginTop: 22 }}>
            <div className="doc-fact"><span>买家</span><strong>{order.buyerName}</strong></div>
            <div className="doc-fact"><span>买家电话</span><strong className="mono">{order.buyerPhone}</strong></div>
            <div className="doc-fact"><span>物流单号</span><strong className="mono">{textOrDash(order.logisticsNo)}</strong></div>
            <div className="doc-fact"><span>物流状态</span><strong>{textOrDash(order.logisticsStatus)}</strong></div>
            <div className="doc-fact"><span>创建时间</span><strong className="mono">{dateTime(order.createdAt)}</strong></div>
            <div className="doc-fact"><span>更新时间</span><strong className="mono">{dateTime(order.updatedAt)}</strong></div>
          </div>
          {order.remark ? (
            <div className="doc-facts" style={{ marginTop: 16, gridTemplateColumns: '1fr' }}>
              <div className="doc-fact"><span>备注</span><strong>{order.remark}</strong></div>
            </div>
          ) : null}
        </div>

        <hr className="cut-line" style={{ margin: '20px 0 0' }} />

        <div className="doc-section">
          <div className="section-label">商品明细</div>
          <div className="item-row-head view" style={{ marginTop: 14 }}>
            <span>商品名称</span><span className="r">单价</span><span className="r">数量</span><span className="r">小计</span>
          </div>
          <div className="item-rows" style={{ marginTop: 0, gap: 0 }}>
            {order.items.map((item) => (
              <div className="item-row view" key={item.id}>
                <span>{item.productName}</span>
                <span className="row-sub">{money(item.unitPrice)}</span>
                <span className="row-sub">{item.quantity}</span>
                <span className="row-sub">{money(item.amount)}</span>
              </div>
            ))}
          </div>
          <div className="doc-total">
            <span>合计</span>
            <strong>{money(order.paidAmount)}</strong>
          </div>
        </div>

        <hr className="cut-line" style={{ margin: '6px 0 0' }} />

        <div className="doc-section">
          <div className="section-label">该订单的售后</div>
          {afterSales.length === 0 ? (
            <EmptyState>暂无售后</EmptyState>
          ) : (
            <div className="item-rows" style={{ marginTop: 14 }}>
              {afterSales.map((item) => (
                <div className="item-row" key={item.id} style={{ gridTemplateColumns: '200px 110px 110px 120px 1fr auto', display: 'grid' }}>
                  <Link className="table-link cell-mono" to={`/after-sales/${item.id}`}>{item.afterSaleNo}</Link>
                  <span style={{ fontSize: 12 }}>{afterSaleTypeLabel[item.type]}</span>
                  <StatusBadge kind={item.status} label={afterSaleStatusLabel[item.status]} />
                  <span className="cell-mono">{money(item.refundAmount)}</span>
                  <span className="cell-mono" style={{ color: 'var(--color-muted)' }}>{dateTime(item.updatedAt)}</span>
                  <Link className="text-action" to={`/after-sales/${item.id}`}>前往办理 →</Link>
                </div>
              ))}
            </div>
          )}
        </div>
      </section>
    </div>
  );
}
