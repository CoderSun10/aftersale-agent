import { useEffect, useState } from 'react';
import { errorMessage } from '../api/client';
import { userApi } from '../api/resources';
import type { EnabledStatus, PageResult, Role, User } from '../api/types';
import { useAuth } from '../auth/AuthContext';
import { AppSelect } from '../components/AppSelect';
import { Pagination } from '../components/Pagination';
import { EmptyBlock, ErrorNotice, SuccessNotice } from '../components/PageState';
import { dateTime } from '../utils/format';

// 用户管理：窄导航宽表，新建与重置密码用内联表单面板
export function UsersPage() {
  const { user: currentUser } = useAuth();
  const [usernameFilter, setUsernameFilter] = useState('');
  const [appliedUsername, setAppliedUsername] = useState('');
  const [page, setPage] = useState(1);
  const [result, setResult] = useState<PageResult<User>>({ records: [], total: 0, page: 1, size: 10 });
  const [creating, setCreating] = useState(false);
  const [newUsername, setNewUsername] = useState('');
  const [newPassword, setNewPassword] = useState('');
  const [newRole, setNewRole] = useState<Role>('CUSTOMER_SERVICE');
  const [resetUser, setResetUser] = useState<User | null>(null);
  const [resetPassword, setResetPassword] = useState('');
  const [error, setError] = useState('');
  const [notice, setNotice] = useState('');

  async function load(pageNumber = page, username = appliedUsername) {
    const data = await userApi.list({ page: pageNumber, size: 10, username });
    setResult(data);
  }

  useEffect(() => {
    if (currentUser?.role !== 'ADMIN') return;
    let cancelled = false;
    setError('');
    userApi.list({ page, size: 10, username: appliedUsername }).then((data) => {
      if (!cancelled) setResult(data);
    }).catch((err) => {
      if (!cancelled) setError(errorMessage(err));
    });
    return () => {
      cancelled = true;
    };
  }, [page, appliedUsername, currentUser?.role]);

  function updateLocal(id: number, patch: Partial<User>) {
    setResult((current) => ({
      ...current,
      records: current.records.map((item) => item.id === id ? { ...item, ...patch } : item)
    }));
  }

  async function createUser() {
    setError('');
    setNotice('');
    try {
      await userApi.create({ username: newUsername.trim(), password: newPassword, role: newRole });
      setNotice('用户已保存');
      setCreating(false);
      setNewUsername('');
      setNewPassword('');
      await load();
    } catch (err) {
      setError(errorMessage(err));
    }
  }

  async function saveUser(user: User) {
    setError('');
    setNotice('');
    try {
      await userApi.update(user.id, { role: user.role, status: user.status });
      setNotice('用户已保存');
      await load();
    } catch (err) {
      setError(errorMessage(err));
      await load();
    }
  }

  async function submitResetPassword() {
    if (!resetUser) return;
    setError('');
    setNotice('');
    try {
      await userApi.resetPassword(resetUser.id, resetPassword);
      setNotice('密码已重置');
      setResetUser(null);
      setResetPassword('');
    } catch (err) {
      setError(errorMessage(err));
    }
  }

  if (currentUser?.role !== 'ADMIN') {
    return <ErrorNotice>没有权限执行此操作</ErrorNotice>;
  }

  return (
    <div className="page-stack">
      <div className="page-heading">
        <div>
          <h1>用户</h1>
          <p>客服与管理员账号。密码使用 BCrypt 存储，无法找回只能重置。</p>
        </div>
        <button type="button" className="button primary" onClick={() => setCreating(true)}>新建用户</button>
      </div>
      <ErrorNotice>{error}</ErrorNotice>
      <SuccessNotice>{notice}</SuccessNotice>

      <div className="filter-strip">
        <div className="filter-input">
          <input value={usernameFilter} onChange={(event) => setUsernameFilter(event.target.value)} placeholder="输入账号" aria-label="账号" />
        </div>
        <button type="button" className="button primary" onClick={() => { setPage(1); setAppliedUsername(usernameFilter.trim()); }}>查询</button>
        <button type="button" className="button secondary" onClick={() => { setUsernameFilter(''); setAppliedUsername(''); setPage(1); }}>重置</button>
      </div>

      {creating && (
        <section className="document" style={{ padding: '16px 20px' }}>
          <div className="section-label" style={{ marginBottom: 12 }}>新建用户</div>
          <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr 180px auto', gap: 16, alignItems: 'end' }}>
            <label className="field"><span>账号</span><input value={newUsername} onChange={(event) => setNewUsername(event.target.value)} /></label>
            <label className="field"><span>密码</span><input type="password" value={newPassword} onChange={(event) => setNewPassword(event.target.value)} /></label>
            <label className="field"><span>角色</span><AppSelect value={newRole} onChange={(value) => setNewRole(value as Role)} options={[
              { value: 'ADMIN', label: '系统管理员' },
              { value: 'CUSTOMER_SERVICE', label: '客服' }
            ]} /></label>
            <div style={{ display: 'flex', gap: 8 }}>
              <button type="button" className="button secondary" onClick={() => setCreating(false)}>取消</button>
              <button type="button" className="button primary" onClick={createUser}>保存用户</button>
            </div>
          </div>
        </section>
      )}

      {resetUser && (
        <section className="document" style={{ padding: '16px 20px' }}>
          <div className="section-label" style={{ marginBottom: 12 }}>重置密码：{resetUser.username}</div>
          <div style={{ display: 'grid', gridTemplateColumns: '1fr auto', gap: 16, alignItems: 'end' }}>
            <label className="field"><span>新密码</span><input type="password" value={resetPassword} onChange={(event) => setResetPassword(event.target.value)} /></label>
            <div style={{ display: 'flex', gap: 8 }}>
              <button type="button" className="button secondary" onClick={() => setResetUser(null)}>取消</button>
              <button type="button" className="button primary" onClick={submitResetPassword}>确认重置</button>
            </div>
          </div>
        </section>
      )}

      <section className="panel table-surface">
        <table className="data-table">
          <thead>
            <tr><th>用户名</th><th>角色</th><th>状态</th><th className="numeric">创建时间</th><th className="numeric">操作</th></tr>
          </thead>
          <tbody>
            {result.records.map((user) => (
              <tr key={user.id}>
                <td>
                  <div className="user-cell">
                    <span className="user-avatar">{user.username.slice(0, 1).toUpperCase()}</span>
                    <span className="cell-mono">{user.username}</span>
                    {user.id === currentUser?.id ? <span className="small-text">（当前）</span> : null}
                  </div>
                </td>
                <td>
                  <span style={{ width: 150, display: 'inline-block' }}>
                    <AppSelect value={user.role} onChange={(value) => updateLocal(user.id, { role: value as Role })} ariaLabel="角色" options={[
                      { value: 'ADMIN', label: '系统管理员' },
                      { value: 'CUSTOMER_SERVICE', label: '客服' }
                    ]} />
                  </span>
                </td>
                <td>
                  <span style={{ width: 110, display: 'inline-block' }}>
                    <AppSelect value={user.status} onChange={(value) => updateLocal(user.id, { status: value as EnabledStatus })} ariaLabel="状态" options={[
                      { value: 'ENABLED', label: '启用' },
                      { value: 'DISABLED', label: '停用' }
                    ]} />
                  </span>
                </td>
                <td className="numeric col-time">{dateTime(user.createdAt)}</td>
                <td className="numeric">
                  <div className="row-actions" style={{ justifyContent: 'flex-end' }}>
                    <button type="button" className="button secondary small" onClick={() => saveUser(user)}>保存用户</button>
                    <button type="button" className="text-action" onClick={() => { setResetUser(user); setResetPassword(''); }}>重置密码</button>
                  </div>
                </td>
              </tr>
            ))}
          </tbody>
        </table>
        {result.records.length === 0 && <EmptyBlock title="暂无用户数据" hint="点击右上角「新建用户」创建第一个账号。" />}
        {result.records.length > 0 && (
          <Pagination page={page} size={10} total={result.total} onPage={setPage} />
        )}
      </section>
    </div>
  );
}
