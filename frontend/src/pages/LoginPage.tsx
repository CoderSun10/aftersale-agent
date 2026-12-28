import { FormEvent, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { useAuth } from '../auth/AuthContext';
import { errorMessage } from '../api/client';
import { ErrorNotice } from '../components/PageState';
import { LoginBarcode } from '../components/BarcodeStrip';
import loginPhoto from '../assets/login-parcels.jpg';

// 登录页：左 5/12 照片面板（墨罩压字），右 7/12 表单列（MASTER 摄影槽位）
export function LoginPage() {
  const { login } = useAuth();
  const navigate = useNavigate();
  const [username, setUsername] = useState('');
  const [password, setPassword] = useState('');
  const [error, setError] = useState('');
  const [submitting, setSubmitting] = useState(false);

  async function submit(event: FormEvent) {
    event.preventDefault();
    setError('');
    if (!username.trim() || !password) {
      setError('请输入账号和密码');
      return;
    }
    setSubmitting(true);
    try {
      await login(username.trim(), password);
      navigate('/orders', { replace: true });
    } catch (err) {
      setError(errorMessage(err, '账号或密码错误'));
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <div className="login-page">
      <section className="login-photo">
        <img src={loginPhoto} alt="货架上码放的纸箱包裹与货运标签" />
        <div className="login-photo-overlay" />
        <LoginBarcode />
        <div className="login-photo-copy">
          <h2>售后办理 Agent</h2>
          <p>先核对事实，再提交售后。</p>
          <div className="login-proof">退款超额阻止 · 工具调用可追溯 · 服务端金额重算</div>
        </div>
      </section>
      <section className="login-form-side">
        <div className="login-form-inner">
          <div className="login-eyebrow">售后办理工作台</div>
          <h1>登录</h1>
          <p>使用管理员或客服账号进入系统</p>
          <form onSubmit={submit} className="form-stack">
            <label className="field">
              <span>账号</span>
              <input value={username} onChange={(event) => setUsername(event.target.value)} autoComplete="username" placeholder="输入账号" />
            </label>
            <label className="field">
              <span>密码</span>
              <input type="password" value={password} onChange={(event) => setPassword(event.target.value)} autoComplete="current-password" placeholder="输入密码" />
            </label>
            <ErrorNotice>{error}</ErrorNotice>
            <button type="submit" className="button accent full" disabled={submitting}>{submitting ? '登录中…' : '登录'}</button>
          </form>
          <div className="login-footnote">登录即进入订单列表 · 忘记密码请联系管理员重置</div>
        </div>
      </section>
    </div>
  );
}
