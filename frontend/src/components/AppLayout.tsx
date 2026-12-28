import { Icon } from '@iconify/react';
import { NavLink, Outlet, useNavigate } from 'react-router-dom';
import { useAuth } from '../auth/AuthContext';

// 导航骨架：92px 墨黑竖轨，顶部品牌刻印，中部图标加二字导航项，底部账号与退出（MASTER 布局原型）
export function AppLayout() {
  const { user, logout } = useAuth();
  const navigate = useNavigate();
  const admin = user?.role === 'ADMIN';

  async function handleLogout() {
    await logout();
    navigate('/login', { replace: true });
  }

  return (
    <div className="app-shell">
      <aside className="nav-rail">
        <div className="rail-brand">
          <div className="rail-brand-mark"><Icon icon="ph:barcode" /></div>
          <div className="rail-brand-name">售后</div>
        </div>
        <nav className="rail-nav">
          <NavLink to="/orders" className={({ isActive }) => `rail-item ${isActive ? 'active' : ''}`}>
            <Icon icon="ph:package" />
            <span>订单</span>
          </NavLink>
          <NavLink to="/after-sales" className={({ isActive }) => `rail-item ${isActive ? 'active' : ''}`}>
            <Icon icon="ph:clipboard-text" />
            <span>售后</span>
          </NavLink>
          {admin && (
            <NavLink to="/rules" className={({ isActive }) => `rail-item ${isActive ? 'active' : ''}`}>
              <Icon icon="ph:book-open" />
              <span>规则</span>
            </NavLink>
          )}
          {admin && (
            <NavLink to="/users" className={({ isActive }) => `rail-item ${isActive ? 'active' : ''}`}>
              <Icon icon="ph:users" />
              <span>用户</span>
            </NavLink>
          )}
        </nav>
        <div className="rail-bottom">
          <div className="rail-bottom-inner">
            <div className="rail-avatar">{(user?.username || ' ').slice(0, 1).toUpperCase()}</div>
            <div className="rail-username">{user?.username}</div>
            <button type="button" className="rail-signout" onClick={handleLogout} title="退出登录" aria-label="退出登录">
              <Icon icon="ph:sign-out" />
            </button>
          </div>
        </div>
      </aside>
      <div className="main-region">
        <main className="content-area">
          <Outlet />
        </main>
      </div>
    </div>
  );
}
