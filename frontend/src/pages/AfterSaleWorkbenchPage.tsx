import { useEffect, useMemo, useRef, useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router-dom';
import { errorMessage } from '../api/client';
import { afterSaleApi, agentApi, orderApi, ruleApi } from '../api/resources';
import type {
  AfterSaleType,
  AfterSaleView,
  AgentSession,
  AgentToolCall,
  AskResponse,
  OrderFacts,
  OrderView,
  SegmentSource
} from '../api/types';
import { useAuth } from '../auth/AuthContext';
import { AppSelect } from '../components/AppSelect';
import { BarcodeStrip } from '../components/BarcodeStrip';
import { ConfirmDialog } from '../components/ConfirmDialog';
import { EmptyState, ErrorNotice, PageFailure, SuccessNotice } from '../components/PageState';
import { afterSaleStatusLabel, afterSaleTypeLabel, dateTime, money, orderStatusLabel, payStatusLabel, textOrDash } from '../utils/format';

function parseJson(value: string): unknown {
  try {
    return JSON.parse(value);
  } catch {
    return null;
  }
}

function orderFactsFromCalls(calls: AgentToolCall[]): OrderFacts | null {
  const ordered = [...calls].sort((a, b) => b.seq - a.seq);
  for (const call of ordered) {
    if (call.toolName !== 'query_order') continue;
    const output = parseJson(call.outputJson) as Partial<OrderFacts> & { error?: string };
    if (output && !output.error && output.orderNo && output.paidAmount !== undefined) {
      return output as OrderFacts;
    }
  }
  return null;
}

function toolError(call: AgentToolCall) {
  const output = parseJson(call.outputJson) as { message?: string; error?: string } | null;
  return output?.error ? output.message || '工具参数不正确' : '';
}

// 办理页：左 288px 订单事实与会话摘要，中自适应对话加售后草稿单，右 368px 规则与调用链
export function AfterSaleWorkbenchPage() {
  const navigate = useNavigate();
  const { orderId, id } = useParams();
  const { user } = useAuth();
  const [order, setOrder] = useState<OrderView | null>(null);
  const [session, setSession] = useState<AgentSession | null>(null);
  const [draft, setDraft] = useState<AfterSaleView | null>(null);
  const [type, setType] = useState<AfterSaleType>('REFUND_ONLY');
  const [refundAmount, setRefundAmount] = useState('0');
  const [replyText, setReplyText] = useState('');
  const [question, setQuestion] = useState('');
  const [roundResult, setRoundResult] = useState<AskResponse | null>(null);
  const [lastIntent, setLastIntent] = useState<'ask' | 'draft'>('ask');
  const [orderFacts, setOrderFacts] = useState<OrderFacts | null>(null);
  const [segmentSource, setSegmentSource] = useState<SegmentSource | null>(null);
  const [error, setError] = useState('');
  const [notice, setNotice] = useState('');
  const [loading, setLoading] = useState(true);
  const [asking, setAsking] = useState(false);
  const [saving, setSaving] = useState(false);
  const [confirmAction, setConfirmAction] = useState<'submit' | 'close' | null>(null);
  const idempotencyKeyRef = useRef('');

  useEffect(() => {
    let cancelled = false;
    setLoading(true);
    setError('');
    setNotice('');
    setRoundResult(null);
    setLastIntent('ask');
    setSegmentSource(null);
    idempotencyKeyRef.current = '';

    async function load() {
      try {
        let currentDraft: AfterSaleView | null = null;
        let currentOrder: OrderView;
        if (id) {
          currentDraft = await afterSaleApi.detail(Number(id));
          currentOrder = await orderApi.detail(currentDraft.orderId);
        } else {
          currentOrder = await orderApi.detail(Number(orderId));
          const drafts = await afterSaleApi.list({ page: 1, size: 1, orderNo: currentOrder.orderNo, status: 'DRAFT' });
          if (drafts.records.length) {
            currentDraft = await afterSaleApi.detail(drafts.records[0].id);
          }
        }
        if (cancelled) return;
        setOrder(currentOrder);
        setDraft(currentDraft);
        setType(currentDraft?.type || 'REFUND_ONLY');
        setRefundAmount(String(currentDraft?.refundAmount ?? 0));
        setReplyText(currentDraft?.replyText || '');
        try {
          const currentSession = await agentApi.sessionByOrder(currentOrder.id);
          if (cancelled) return;
          setSession(currentSession);
          setOrderFacts(orderFactsFromCalls(currentSession.toolCalls));
        } catch {
          if (!cancelled) {
            setSession(null);
            setOrderFacts(null);
            setNotice('Agent 暂时不可用，仍可手工填写草稿');
          }
        }
      } catch (err) {
        if (!cancelled) setError(errorMessage(err, id ? '售后单不存在' : '订单不存在'));
      } finally {
        if (!cancelled) setLoading(false);
      }
    }
    load();
    return () => {
      cancelled = true;
    };
  }, [orderId, id]);

  const toolCalls = useMemo(() => [...(session?.toolCalls || [])].sort((a, b) => a.seq - b.seq), [session]);
  const canEditDraft = Boolean(user && (!draft || draft.status === 'DRAFT') && (!draft || draft.createdBy === user.id || user.role === 'ADMIN'));
  const canSubmit = Boolean(draft && draft.status === 'DRAFT' && canEditDraft);
  const canClose = Boolean(draft && draft.status !== 'CLOSED' && user && (
    draft.status === 'SUBMITTED' ? user.role === 'ADMIN' : draft.createdBy === user.id || user.role === 'ADMIN'
  ));

  async function refreshSession(sessionId: number) {
    const fresh = await agentApi.detail(sessionId);
    setSession(fresh);
    setOrderFacts(orderFactsFromCalls(fresh.toolCalls));
  }

  function applyRoundResult(result: AskResponse) {
    setRoundResult(result);
    if (result.orderFacts) setOrderFacts(result.orderFacts);
    if (result.draft) {
      setDraft(result.draft);
      setType(result.draft.type);
      setRefundAmount(String(result.draft.refundAmount));
      setReplyText(result.draft.replyText);
    }
  }

  async function askQuestion(useDraftIntent: boolean) {
    if (!session) {
      setError('Agent 暂时不可用，仍可手工填写草稿');
      return;
    }
    let outgoing = question.trim();
    if (!outgoing && useDraftIntent) {
      const label = afterSaleTypeLabel[type];
      const amount = type === 'EXCHANGE' ? '0' : refundAmount || '0';
      outgoing = `请根据规则生成${amount}元${label}草稿`;
    }
    if (!outgoing) {
      setError('请输入要咨询的问题');
      return;
    }
    if (useDraftIntent && !outgoing.includes('草稿')) {
      outgoing = `${outgoing}\n请根据上述问题生成售后草稿`;
    }
    setError('');
    setNotice('');
    setLastIntent(useDraftIntent ? 'draft' : 'ask');
    setAsking(true);
    try {
      let key = '';
      if (useDraftIntent) {
        if (!idempotencyKeyRef.current) {
          idempotencyKeyRef.current = `ui-${crypto.randomUUID()}`;
        }
        key = idempotencyKeyRef.current;
      }
      const result = await agentApi.ask(session.id, { question: outgoing, idempotencyKey: key });
      applyRoundResult(result);
      await refreshSession(session.id);
      setQuestion('');
    } catch (err) {
      setError(errorMessage(err, 'Agent 暂时不可用，仍可手工填写草稿'));
    } finally {
      setAsking(false);
    }
  }

  function fillGenerateQuestion() {
    const label = afterSaleTypeLabel[type];
    const amount = type === 'EXCHANGE' ? '0' : refundAmount || '0';
    setQuestion(`请根据规则生成${amount}元${label}草稿`);
  }

  async function saveDraft() {
    if (!order) return;
    setError('');
    setNotice('');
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
      const saved = draft
        ? await afterSaleApi.updateDraft(draft.id, { type, refundAmount: amount, replyText: replyText.trim() })
        : await afterSaleApi.createDraft({ orderNo: order.orderNo, type, refundAmount: amount, replyText: replyText.trim() });
      setDraft(saved);
      setNotice(`草稿已保存：${saved.afterSaleNo}`);
    } catch (err) {
      setError(errorMessage(err));
    } finally {
      setSaving(false);
    }
  }

  async function confirmCurrentAction() {
    if (!draft || !confirmAction) return;
    setError('');
    setNotice('');
    try {
      const updated = confirmAction === 'submit' ? await afterSaleApi.submit(draft.id) : await afterSaleApi.close(draft.id);
      setDraft(updated);
      setNotice(confirmAction === 'submit' ? '售后已提交' : '售后已关闭');
      idempotencyKeyRef.current = '';
    } catch (err) {
      setError(errorMessage(err));
    } finally {
      setConfirmAction(null);
    }
  }

  async function openSegment(segmentId: number) {
    setError('');
    try {
      const source = await ruleApi.segmentSource(segmentId);
      setSegmentSource(source);
    } catch (err) {
      setError(errorMessage(err, '规则片段不存在'));
    }
  }

  if (loading) return <div className="panel empty-state">正在加载…</div>;
  if (!order) {
    return (
      <PageFailure
        title={error || (id ? '售后单不存在' : '订单不存在')}
        hint="单据可能已被删除，或链接中的编号有误。你可以返回列表重新选择。"
        onRetry={() => window.location.reload()}
        onBack={() => navigate(id ? '/after-sales' : '/orders')}
      />
    );
  }

  const chipClass = draft?.status === 'SUBMITTED' ? 'submitted' : draft?.status === 'CLOSED' ? 'closed' : '';

  return (
    <div className="page-stack">
      <div className="page-heading">
        <div>
          <h1>办理售后</h1>
          <p>订单 <span className="mono">{order.orderNo}</span> · Agent 只能保存草稿，提交和关闭由人操作。</p>
        </div>
        <div className="heading-actions">
          <Link className="button secondary small" to={`/orders/${order.id}`}>订单详情</Link>
          <Link className="button secondary small" to="/after-sales">售后列表</Link>
        </div>
      </div>
      <ErrorNotice>{error}</ErrorNotice>
      <SuccessNotice>{notice}</SuccessNotice>

      <div className="workbench-grid">
        {/* 左栏：订单事实与会话摘要 */}
        <aside className="wb-panel">
          <div className="wb-panel-head">
            <span className="section-label">订单事实</span>
          </div>
          {!orderFacts ? (
            <EmptyState>尚未查询订单事实</EmptyState>
          ) : (
            <>
              <div className="fact-amount">
                <span>实付金额</span>
                <strong>{money(orderFacts.paidAmount)}</strong>
              </div>
              <div className="fact-rows">
                <div className="fact-line"><span>订单号</span><strong className="mono">{orderFacts.orderNo}</strong></div>
                <div className="fact-line"><span>支付状态</span><strong>{payStatusLabel[orderFacts.payStatus]}</strong></div>
                <div className="fact-line"><span>订单状态</span><strong>{orderStatusLabel[orderFacts.orderStatus]}</strong></div>
                <div className="fact-line"><span>物流单号</span><strong className="mono">{textOrDash(orderFacts.logisticsNo)}</strong></div>
                <div className="fact-line"><span>物流状态</span><strong>{textOrDash(orderFacts.logisticsStatus)}</strong></div>
              </div>
              <hr className="cut-line" style={{ margin: '14px 0 10px' }} />
              <div className="fact-line" style={{ fontSize: 11, color: 'var(--color-faint)', marginBottom: 6 }}><span>商品行</span></div>
              <div className="fact-items-lines">
                {orderFacts.items.map((item, index) => (
                  <div className="fi" key={index}>
                    <span>{item.productName} ×{item.quantity}</span>
                  </div>
                ))}
              </div>
            </>
          )}
          <hr className="cut-line" style={{ margin: '14px 0 12px' }} />
          <div className="wb-panel-head" style={{ marginBottom: 10 }}>
            <span className="section-label">会话摘要</span>
          </div>
          <div className="summary-rows">
            <div className="fact-line"><span>订单号</span><strong>{textOrDash(session?.summaryOrderNo)}</strong></div>
            <div className="fact-line"><span>售后类型</span><strong>{textOrDash(session?.summaryAfterSaleTypes)}</strong></div>
            <div className="fact-line"><span>未决问题</span><strong>{textOrDash(session?.summaryOpenQuestions)}</strong></div>
          </div>
        </aside>

        {/* 中栏：对话 + 售后草稿单 */}
        <main style={{ display: 'flex', flexDirection: 'column', gap: 16, minWidth: 0 }}>
          <section className="wb-panel">
            <div className="wb-panel-head">
              <span className="section-label">对话</span>
              <span className="side-note">最近原文保存在服务端</span>
            </div>
            <div className="chat-scroll">
              {(session?.messages || []).length === 0 && <EmptyState>暂无对话</EmptyState>}
              {(session?.messages || []).map((message) => (
                <div key={message.id} className={`msg ${message.role === 'USER' ? 'user' : 'assistant'}`}>
                  <div className="msg-meta">{message.role === 'USER' ? '客服' : 'Agent'} · {dateTime(message.createdAt).slice(11)}</div>
                  {message.content}
                </div>
              ))}
            </div>
            <div className="chat-input-row">
              <textarea rows={2} value={question} onChange={(event) => setQuestion(event.target.value)} placeholder="输入要咨询的问题" />
              <div className="chat-actions">
                <button type="button" className="button primary" disabled={asking} onClick={() => askQuestion(false)}>{asking ? '生成中…' : '提问'}</button>
                <button type="button" className="button primary" disabled={asking} onClick={() => askQuestion(true)}>生成草稿</button>
                <button type="button" className="button secondary" onClick={fillGenerateQuestion}>填入草稿意图</button>
              </div>
            </div>
          </section>

          <section className="draft-doc">
            <div className="draft-doc-head">
              <span className="section-label">售后草稿单</span>
              {draft && <span className={`draft-status-chip ${chipClass}`}>{afterSaleStatusLabel[draft.status]}</span>}
              <BarcodeStrip variant="head" />
            </div>
            <div className="draft-meta-line">
              {draft ? `${draft.afterSaleNo} · 幂等键 ${draft.idempotencyKey}` : '保存后生成售后单号'}
              {draft?.submittedAt ? ` · 提交 ${dateTime(draft.submittedAt)}` : ''}
              {draft?.closedAt ? ` · 关闭 ${dateTime(draft.closedAt)}` : ''}
            </div>
            <div className="draft-fields">
              <label className="field">
                <span>售后类型</span>
                <AppSelect value={type} onChange={(value) => setType(value as AfterSaleType)} disabled={!canEditDraft} options={[
                  { value: 'REFUND_ONLY', label: '仅退款' },
                  { value: 'RETURN_REFUND', label: '退货退款' },
                  { value: 'EXCHANGE', label: '换货' }
                ]} />
              </label>
              <label className="field">
                <span>退款金额</span>
                <input type="number" min="0" step="0.01" value={refundAmount} disabled={!canEditDraft} onChange={(event) => setRefundAmount(event.target.value)} />
              </label>
              <div className="remaining">剩余可退 {money(orderFacts?.paidAmount ?? order.paidAmount)}</div>
            </div>
            <label className="field">
              <span>回复正文</span>
              <textarea rows={5} value={replyText} disabled={!canEditDraft} onChange={(event) => setReplyText(event.target.value)} placeholder="输入给客户的处理意见" />
            </label>
            {draft?.citations?.length ? (
              <div className="citation-strip">
                <span>草稿引用</span>
                {draft.citations.map((citation) => (
                  <button type="button" className="citation-chip" key={citation.segmentId} onClick={() => openSegment(citation.segmentId)}>
                    [{citation.segmentId}] {citation.ruleTitle} 第{citation.segmentNo}段
                  </button>
                ))}
              </div>
            ) : null}
            <hr className="cut-line" style={{ margin: '14px 0 0' }} />
            <div className="draft-actions">
              <div>
                {draft && !(draft.status === 'SUBMITTED' && user?.role !== 'ADMIN') && (
                  <button type="button" className="button danger small" disabled={!canClose} onClick={() => setConfirmAction('close')}>{draft.status === 'SUBMITTED' ? '关闭已提交' : '关闭草稿'}</button>
                )}
              </div>
              <div className="right">
                <button type="button" className="button primary small" disabled={!canEditDraft || saving} onClick={saveDraft}>{saving ? '保存中…' : '保存草稿'}</button>
                <button type="button" className="button accent small" disabled={!canSubmit} onClick={() => setConfirmAction('submit')}>提交草稿</button>
              </div>
            </div>
            <div className="draft-footer">
              <BarcodeStrip variant="foot" />
              <span className="ftext">DRAFT · 由人确认后生效</span>
            </div>
          </section>
        </main>

        {/* 右栏：规则与调用链 */}
        <aside className="wb-panel">
          <div className="wb-panel-head">
            <span className="section-label">规则与调用链</span>
          </div>
          <div style={{ fontSize: 11, color: 'var(--color-muted)', marginBottom: 8 }}>本轮回答引用</div>
          {!roundResult && <EmptyState>尚未提问</EmptyState>}
          {roundResult?.ruleNotFound && <div className="no-rule">{lastIntent === 'draft' ? '本轮未找到规则依据，不能保存退款类草稿' : '未在退换货规则中找到依据'}</div>}
          {roundResult && !roundResult.ruleNotFound && roundResult.errorMessage && <div className="no-rule">{roundResult.errorMessage}</div>}
          {roundResult?.answer && <p className="answer-block" style={{ marginBottom: 12 }}>{roundResult.answer}</p>}
          {roundResult?.citations?.length ? (
            <div className="citation-cards">
              {roundResult.citations.map((citation) => (
                <button type="button" className="citation-card" key={citation.segmentId} onClick={() => openSegment(citation.segmentId)}>
                  <div className="cc-title">[{citation.segmentId}] {citation.ruleTitle} · 第{citation.segmentNo}段</div>
                  <div className="cc-quote">{citation.content}</div>
                </button>
              ))}
            </div>
          ) : null}
          {segmentSource && (
            <div className="source-box">
              <div className="src-title">[{segmentSource.segmentId}] {segmentSource.ruleTitle} 第{segmentSource.segmentNo}段 · 片段原文</div>
              <p>{segmentSource.content}</p>
            </div>
          )}
          <hr className="cut-line" style={{ margin: '6px 0 12px' }} />
          <div style={{ fontSize: 11, color: 'var(--color-muted)', marginBottom: 8 }}>工具调用</div>
          <div className="tool-rows">
            {toolCalls.length === 0 && <EmptyState>暂无调用</EmptyState>}
            {toolCalls.map((call) => {
              const callError = toolError(call);
              return (
                <details key={call.id} className="tool-row">
                  <summary>
                    <span className="seq">#{call.seq}</span>
                    <span className="tname">{call.toolName}</span>
                    <span className="tmeta">本轮第 {call.roundSeq} 次 · {dateTime(call.createdAt).slice(11)}</span>
                  </summary>
                  {callError && <div className="tool-error">{callError}</div>}
                  <div className="tool-json-label">入参</div>
                  <pre>{JSON.stringify(parseJson(call.inputJson), null, 2)}</pre>
                  <div className="tool-json-label">返回</div>
                  <pre>{JSON.stringify(parseJson(call.outputJson), null, 2)}</pre>
                </details>
              );
            })}
          </div>
        </aside>
      </div>

      <ConfirmDialog
        open={confirmAction === 'submit'}
        title="提交售后草稿"
        description="提交后将占用订单剩余可退金额；如果金额超限，草稿会保留。确认提交吗？"
        confirmText="提交草稿"
        onConfirm={confirmCurrentAction}
        onCancel={() => setConfirmAction(null)}
      />
      <ConfirmDialog
        open={confirmAction === 'close'}
        title="关闭售后单"
        description="关闭后不能再操作；已提交的售后关闭后会释放可退占用。确认关闭吗？"
        confirmText="关闭"
        danger
        onConfirm={confirmCurrentAction}
        onCancel={() => setConfirmAction(null)}
      />
    </div>
  );
}
