import { FormEvent, useEffect, useMemo, useState } from 'react';
import { useNavigate, useParams } from 'react-router-dom';
import { errorMessage } from '../api/client';
import { orderApi } from '../api/resources';
import type { OrderInput, OrderStatus, PayStatus } from '../api/types';
import { AppSelect } from '../components/AppSelect';
import { ErrorNotice, PageFailure } from '../components/PageState';
import { money } from '../utils/format';

interface ItemForm {
  productName: string;
  quantity: string;
  unitPrice: string;
}

const blankItem: ItemForm = { productName: '', quantity: '1', unitPrice: '0' };

// 订单编辑：单据全宽，抬头字段网格、商品明细行、模切虚线分段、合计与底栏操作
export function OrderEditPage() {
  const { id } = useParams();
  const editing = Boolean(id);
  const navigate = useNavigate();
  const [loading, setLoading] = useState(editing);
  const [orderNo, setOrderNo] = useState('');
  const [buyerName, setBuyerName] = useState('');
  const [buyerPhone, setBuyerPhone] = useState('');
  const [payStatus, setPayStatus] = useState<PayStatus>('UNPAID');
  const [orderStatus, setOrderStatus] = useState<OrderStatus>('PENDING_SHIPMENT');
  const [logisticsNo, setLogisticsNo] = useState('');
  const [logisticsStatus, setLogisticsStatus] = useState('');
  const [remark, setRemark] = useState('');
  const [items, setItems] = useState<ItemForm[]>([{ ...blankItem }]);
  const [error, setError] = useState('');
  const [saving, setSaving] = useState(false);
  const [loadFailed, setLoadFailed] = useState(false);
  const [reloadTick, setReloadTick] = useState(0);

  useEffect(() => {
    if (!id) return;
    let cancelled = false;
    orderApi.detail(Number(id)).then((order) => {
      if (cancelled) return;
      setOrderNo(order.orderNo);
      setBuyerName(order.buyerName);
      setBuyerPhone(order.buyerPhone);
      setPayStatus(order.payStatus);
      setOrderStatus(order.orderStatus);
      setLogisticsNo(order.logisticsNo || '');
      setLogisticsStatus(order.logisticsStatus || '');
      setRemark(order.remark || '');
      setItems(order.items.map((item) => ({
        productName: item.productName,
        quantity: String(item.quantity),
        unitPrice: String(item.unitPrice)
      })));
    }).catch((err) => {
      if (!cancelled) {
        setError(errorMessage(err, '订单不存在'));
        setLoadFailed(true);
      }
    }).finally(() => {
      if (!cancelled) setLoading(false);
    });
    return () => {
      cancelled = true;
    };
  }, [id, reloadTick]);

  const total = useMemo(() => items.reduce((sum, item) => {
    const quantity = Number(item.quantity || 0);
    const price = Number(item.unitPrice || 0);
    if (!Number.isFinite(quantity) || !Number.isFinite(price) || quantity < 0 || price < 0) return sum;
    return sum + quantity * price;
  }, 0), [items]);

  function updateItem(index: number, patch: Partial<ItemForm>) {
    setItems((current) => current.map((item, i) => i === index ? { ...item, ...patch } : item));
  }

  function removeItem(index: number) {
    if (items.length <= 1) {
      setError('订单至少需要一行商品');
      return;
    }
    setError('');
    setItems((current) => current.filter((_, i) => i !== index));
  }

  async function submit(event: FormEvent) {
    event.preventDefault();
    setError('');
    if (!orderNo.trim() || !buyerName.trim() || !buyerPhone.trim()) {
      setError('请完整填写订单信息');
      return;
    }
    if (items.length === 0) {
      setError('订单至少需要一行商品');
      return;
    }
    const payload: OrderInput = {
      orderNo: orderNo.trim(),
      buyerName: buyerName.trim(),
      buyerPhone: buyerPhone.trim(),
      payStatus,
      orderStatus,
      logisticsNo: logisticsNo.trim(),
      logisticsStatus: logisticsStatus.trim(),
      remark: remark.trim(),
      items: items.map((item) => ({
        productName: item.productName.trim(),
        quantity: Number(item.quantity),
        unitPrice: Number(item.unitPrice)
      }))
    };
    setSaving(true);
    try {
      const saved = editing ? await orderApi.update(Number(id), payload) : await orderApi.create(payload);
      navigate(`/orders/${saved.id}`);
    } catch (err) {
      setError(errorMessage(err));
    } finally {
      setSaving(false);
    }
  }

  if (loading) return <div className="panel empty-state">正在加载…</div>;
  if (loadFailed) {
    return (
      <PageFailure
        title={error || '订单不存在'}
        hint="订单可能已被删除，或链接中的编号有误。你可以返回列表重新选择。"
        onRetry={() => { setError(''); setLoadFailed(false); setLoading(true); setReloadTick((tick) => tick + 1); }}
        onBack={() => navigate('/orders')}
      />
    );
  }

  return (
    <div className="page-stack">
      <div className="page-heading">
        <div>
          <h1>{editing ? '编辑订单' : '新建订单'}</h1>
          <p>填写抬头与商品明细，金额保存后由服务端重算。</p>
        </div>
      </div>
      <ErrorNotice>{error}</ErrorNotice>
      <form onSubmit={submit}>
        <div className="edit-layout">
          <section className="document">
            <div className="doc-section">
              <div className="section-label">订单抬头</div>
              <div className="doc-grid">
                <label className="field">
                  <span>订单号</span>
                  <input value={orderNo} disabled={editing} placeholder="WP20261227000001" onChange={(event) => setOrderNo(event.target.value)} />
                </label>
                <label className="field">
                  <span>买家姓名</span>
                  <input value={buyerName} onChange={(event) => setBuyerName(event.target.value)} />
                </label>
                <label className="field">
                  <span>买家电话</span>
                  <input value={buyerPhone} onChange={(event) => setBuyerPhone(event.target.value)} />
                </label>
                <label className="field">
                  <span>支付状态</span>
                  <AppSelect value={payStatus} onChange={(value) => setPayStatus(value as PayStatus)} options={[
                    { value: 'UNPAID', label: '未支付' },
                    { value: 'PAID', label: '已支付' }
                  ]} />
                </label>
                <label className="field">
                  <span>订单状态</span>
                  <AppSelect value={orderStatus} onChange={(value) => setOrderStatus(value as OrderStatus)} options={[
                    { value: 'PENDING_SHIPMENT', label: '待发货' },
                    { value: 'SHIPPED', label: '已发货' },
                    { value: 'COMPLETED', label: '已完成' },
                    { value: 'CLOSED', label: '已关闭' }
                  ]} />
                </label>
                <label className="field">
                  <span>物流单号</span>
                  <input value={logisticsNo} placeholder="发货后填写" onChange={(event) => setLogisticsNo(event.target.value)} />
                </label>
                <label className="field">
                  <span>物流状态</span>
                  <input value={logisticsStatus} onChange={(event) => setLogisticsStatus(event.target.value)} />
                </label>
                <label className="field" style={{ gridColumn: 'span 2' }}>
                  <span>备注</span>
                  <input value={remark} onChange={(event) => setRemark(event.target.value)} />
                </label>
              </div>
            </div>

            <hr className="cut-line" style={{ margin: '20px 0 0' }} />

            <div className="doc-section">
              <div className="section-label">商品明细</div>
              <div className="item-row-head edit" style={{ marginTop: 14 }}>
                <span>商品名称</span><span className="r">单价</span><span className="r">数量</span><span className="r">小计</span><span />
              </div>
              <div className="item-rows">
                {items.map((item, index) => (
                  <div className="item-row edit" key={index}>
                    <input value={item.productName} onChange={(event) => updateItem(index, { productName: event.target.value })} placeholder="商品名称" />
                    <input type="number" min="0" step="0.01" value={item.unitPrice} onChange={(event) => updateItem(index, { unitPrice: event.target.value })} />
                    <input type="number" min="1" value={item.quantity} onChange={(event) => updateItem(index, { quantity: event.target.value })} />
                    <span className="row-sub">{(Number(item.quantity || 0) * Number(item.unitPrice || 0)).toFixed(2)}</span>
                    <button type="button" className="item-delete" onClick={() => removeItem(index)}>删除</button>
                  </div>
                ))}
              </div>
              <div style={{ marginTop: 10 }}>
                <button type="button" className="button secondary small" onClick={() => setItems((current) => [...current, { ...blankItem }])}>+ 添加商品行</button>
              </div>
            </div>

            <hr className="cut-line" style={{ margin: '20px 0 0' }} />

            <div className="doc-total">
              <span>合计</span>
              <strong>{money(total)}</strong>
            </div>

            <hr className="cut-line" style={{ margin: '6px 0 0' }} />

            <div className="doc-actions">
              <button type="button" className="button secondary" onClick={() => navigate(-1)}>取消</button>
              <button type="submit" className="button primary" disabled={saving}>{saving ? '保存中…' : '保存订单'}</button>
            </div>
          </section>

          <aside className="side-notes">
            <div className="section-label" style={{ marginBottom: 14 }}>填写规则</div>
            <div className="note-item">订单号保存后不能修改</div>
            <div className="note-item">未支付订单不能改为已发货或已完成</div>
            <div className="note-item">订单至少需要一行商品</div>
            <div className="note-item">商品单价不能小于 0，数量必须大于 0</div>
            <div className="note-item">存在未关闭售后时，金额与状态被锁定</div>
          </aside>
        </div>
      </form>
    </div>
  );
}
