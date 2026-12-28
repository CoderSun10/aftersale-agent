import { useEffect, useState } from 'react';
import { errorMessage } from '../api/client';
import { ruleApi } from '../api/resources';
import type { EnabledStatus, PageResult, RuleView } from '../api/types';
import { useAuth } from '../auth/AuthContext';
import { AppSelect } from '../components/AppSelect';
import { Pagination } from '../components/Pagination';
import { EmptyState, ErrorNotice, SuccessNotice } from '../components/PageState';
import { enabledStatusLabel } from '../utils/format';

const ALL = 'ALL';

// 规则维护：左列表右详情，段落索引表显示向量状态（MASTER 布局原型）
export function RulesPage() {
  const { user } = useAuth();
  const [titleFilter, setTitleFilter] = useState('');
  const [statusFilter, setStatusFilter] = useState(ALL);
  const [applied, setApplied] = useState({ title: '', status: ALL });
  const [page, setPage] = useState(1);
  const [result, setResult] = useState<PageResult<RuleView>>({ records: [], total: 0, page: 1, size: 8 });
  const [selectedId, setSelectedId] = useState<number | null>(null);
  const [title, setTitle] = useState('');
  const [content, setContent] = useState('');
  const [status, setStatus] = useState<EnabledStatus>('ENABLED');
  const [segments, setSegments] = useState<RuleView['segments']>([]);
  const [vectorWarning, setVectorWarning] = useState(false);
  const [error, setError] = useState('');
  const [notice, setNotice] = useState('');
  const [saving, setSaving] = useState(false);

  useEffect(() => {
    if (user?.role !== 'ADMIN') return;
    let cancelled = false;
    ruleApi.list({
      page,
      size: 8,
      title: applied.title,
      status: applied.status === ALL ? '' : applied.status as EnabledStatus
    }).then((data) => {
      if (!cancelled) setResult(data);
    }).catch((err) => {
      if (!cancelled) setError(errorMessage(err));
    });
    return () => {
      cancelled = true;
    };
  }, [page, applied, user?.role]);

  function fillForm(rule: RuleView) {
    setSelectedId(rule.id);
    setTitle(rule.title);
    setContent(rule.content);
    setStatus(rule.status);
    setSegments(rule.segments);
    setVectorWarning(rule.vectorWarning);
    setError('');
    setNotice('');
  }

  function newRule() {
    setSelectedId(null);
    setTitle('');
    setContent('');
    setStatus('ENABLED');
    setSegments([]);
    setVectorWarning(false);
    setError('');
    setNotice('');
  }

  function search() {
    setPage(1);
    setApplied({ title: titleFilter.trim(), status: statusFilter });
  }

  async function save() {
    setError('');
    setNotice('');
    if (!title.trim()) {
      setError('请输入规则标题');
      return;
    }
    if (!content.trim()) {
      setError('请输入规则正文');
      return;
    }
    setSaving(true);
    try {
      const input = { title: title.trim(), content: content.trim(), status };
      const saved = selectedId ? await ruleApi.update(selectedId, input) : await ruleApi.create(input);
      fillForm(saved);
      setNotice('规则已保存');
      const fresh = await ruleApi.list({ page, size: 8, title: applied.title, status: applied.status === ALL ? '' : applied.status as EnabledStatus });
      setResult(fresh);
    } catch (err) {
      setError(errorMessage(err));
    } finally {
      setSaving(false);
    }
  }

  if (user?.role !== 'ADMIN') {
    return <ErrorNotice>没有权限执行此操作</ErrorNotice>;
  }

  return (
    <div className="page-stack">
      <div className="page-heading">
        <div>
          <h1>规则维护</h1>
          <p>规则按行分隔为段落，段落保存后生成向量。</p>
        </div>
        <button type="button" className="button primary" onClick={newRule}>新建规则</button>
      </div>
      <ErrorNotice>{error}</ErrorNotice>
      <SuccessNotice>{notice}</SuccessNotice>
      <div className="rules-layout">
        <aside className="wb-panel">
          <div className="wb-panel-head">
            <span className="section-label">规则列表</span>
          </div>
          <div className="filter-strip" style={{ gap: 8 }}>
            <div style={{ flex: 1, minWidth: 120 }}>
              <input value={titleFilter} onChange={(event) => setTitleFilter(event.target.value)} placeholder="输入标题" aria-label="规则标题" />
            </div>
            <div style={{ width: 110 }}>
              <AppSelect value={statusFilter} onChange={setStatusFilter} ariaLabel="状态" options={[
                { value: ALL, label: '全部' },
                { value: 'ENABLED', label: '启用' },
                { value: 'DISABLED', label: '停用' }
              ]} />
            </div>
            <button type="button" className="button primary small" onClick={search}>查询</button>
            <button type="button" className="button secondary small" onClick={() => { setTitleFilter(''); setStatusFilter(ALL); setPage(1); setApplied({ title: '', status: ALL }); }}>重置</button>
          </div>
          <div className="rule-items">
            {result.records.map((rule) => (
              <button type="button" key={rule.id} className={`rule-item ${selectedId === rule.id ? 'active' : ''}`} onClick={() => fillForm(rule)}>
                <span>{rule.title}</span>
                <span className={`st ${rule.status === 'ENABLED' ? 'on' : 'off'}`}>{enabledStatusLabel[rule.status]}</span>
              </button>
            ))}
            {result.records.length === 0 && <EmptyState>暂无规则</EmptyState>}
          </div>
          <Pagination page={page} size={8} total={result.total} onPage={setPage} />
        </aside>

        <section className="document">
          <div className="doc-section" style={{ paddingTop: 0 }}>
            <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'baseline' }}>
              <span className="section-label">规则内容</span>
              {vectorWarning && <span className="warning-text">规则已保存，但向量暂不可用，检索可能找不到依据</span>}
            </div>
            <div className="doc-grid" style={{ gridTemplateColumns: '1fr 160px' }}>
              <label className="field">
                <span>规则名称</span>
                <input value={title} onChange={(event) => setTitle(event.target.value)} />
              </label>
              <label className="field">
                <span>状态</span>
                <AppSelect value={status} onChange={(value) => setStatus(value as EnabledStatus)} options={[
                  { value: 'ENABLED', label: '启用' },
                  { value: 'DISABLED', label: '停用' }
                ]} />
              </label>
            </div>
            <label className="field" style={{ marginTop: 16 }}>
              <span>规则正文（空行切分段落）</span>
              <textarea rows={9} value={content} onChange={(event) => setContent(event.target.value)} placeholder="用空行分隔自然段" />
            </label>
            <div style={{ display: 'flex', alignItems: 'center', gap: 14, marginTop: 12 }}>
              <button type="button" className="button primary small" disabled={saving} onClick={save}>{saving ? '保存中…' : '保存规则'}</button>
              <span style={{ fontSize: 11, color: 'var(--color-faint)' }}>修改内容后，对应段落会重新生成向量并重建索引。</span>
            </div>
          </div>

          <hr className="cut-line" style={{ margin: '18px 0 0' }} />

          <div className="doc-section">
            <div className="section-label">段落索引</div>
            {segments.length === 0 && <EmptyState>暂无分段</EmptyState>}
            {segments.length > 0 && (
              <>
                <table className="segment-table">
                  <thead>
                    <tr><th style={{ width: 110 }}>段号</th><th>内容摘要</th><th style={{ width: 120 }}>向量状态</th></tr>
                  </thead>
                  <tbody>
                    {segments.map((segment) => (
                      <tr key={segment.id}>
                        <td className="seg-no">[{segment.id}] 第{segment.segmentNo}段</td>
                        <td className="seg-content">{segment.content.length > 46 ? `${segment.content.slice(0, 46)}…` : segment.content}</td>
                        <td>
                          <span className={`vector-state ${segment.status === 'DISABLED' ? 'missing' : segment.hasVector ? 'ok' : 'pending'}`}>
                            {segment.status === 'DISABLED' ? '已停用' : segment.hasVector ? '已生成' : '生成中'}
                          </span>
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
                <p style={{ fontSize: 11, color: 'var(--color-faint)', marginTop: 10 }}>停用后的旧段落不再参与检索，仅保留在原始文本中。</p>
              </>
            )}
          </div>
        </section>
      </div>
    </div>
  );
}
