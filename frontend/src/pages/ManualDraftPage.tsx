import { FormEvent, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { errorMessage } from '../api/client';
import { afterSaleApi } from '../api/resources';
import type { AfterSaleType } from '../api/types';
import { AppSelect } from '../components/AppSelect';
import { ErrorNotice } from '../components/PageState';

export function ManualDraftPage() {
  const navigate = useNavigate();
  const [orderNo, setOrderNo] = useState('');
  const [type, setType] = useState<AfterSaleType>('REFUND_ONLY');
  const [refundAmount, setRefundAmount] = useState('0');
  const [replyText, setReplyText] = useState('');
  const [error, setError] = useState('');
  const [saving, setSaving] = useState(false);

  async function submit(event: FormEvent) {
    event.preventDefault();
    setError('');
    const amount = Number(refundAmount || 0);
    if (!Number.isFinite(amount) || amount < 0) {
      setError('退款金额不能小于 0');
      return;
    }
    if (type === 'EXCHANGE' && amount !== 0) {
      setError('换货退款金额必须为 0');
      return;
    }
    if (!replyText.trim()) {
      setError('请输入回复正文');
      return;
    }
    setSaving(true);
    try {
      const draft = await afterSaleApi.createDraft({
        orderNo: orderNo.trim(),
        type,
        refundAmount: amount,
        replyText: replyText.trim()
      });
      navigate(`/after-sales/${draft.id}`);
    } catch (err) {
      setError(errorMessage(err));
    } finally {
      setSaving(false);
    }
  }

  return (
    <div className="page-stack narrow-page">
      <div className="page-heading">
        <div>
          <h1>新建售后草稿</h1>
          <p>人工路径不依赖 Agent，保存后仍可修改或提交。</p>
        </div>
      </div>
      <ErrorNotice>{error}</ErrorNotice>
      <form className="document" style={{ display: 'flex', flexDirection: 'column', gap: 16 }} onSubmit={submit}>
        <label className="field">
          <span>订单号</span>
          <input value={orderNo} onChange={(event) => setOrderNo(event.target.value)} placeholder="输入订单号" />
        </label>
        <label className="field">
          <span>售后类型</span>
          <AppSelect value={type} onChange={(value) => setType(value as AfterSaleType)} options={[
            { value: 'REFUND_ONLY', label: '仅退款' },
            { value: 'RETURN_REFUND', label: '退货退款' },
            { value: 'EXCHANGE', label: '换货' }
          ]} />
        </label>
        <label className="field">
          <span>退款金额</span>
          <input type="number" min="0" step="0.01" value={refundAmount} onChange={(event) => setRefundAmount(event.target.value)} />
        </label>
        <label className="field">
          <span>回复正文</span>
          <textarea rows={7} value={replyText} onChange={(event) => setReplyText(event.target.value)} placeholder="输入给客户的处理意见" />
        </label>
        <div className="bottom-actions inline">
          <button type="button" className="button secondary" onClick={() => navigate('/after-sales')}>取消</button>
          <button type="submit" className="button primary" disabled={saving}>{saving ? '保存中…' : '保存草稿'}</button>
        </div>
      </form>
    </div>
  );
}
