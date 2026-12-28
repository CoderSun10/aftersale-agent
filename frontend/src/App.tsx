import { Navigate, Route, Routes } from 'react-router-dom';
import { useAuth } from './auth/AuthContext';
import { AppLayout } from './components/AppLayout';
import { AfterSalesPage } from './pages/AfterSalesPage';
import { AfterSaleWorkbenchPage } from './pages/AfterSaleWorkbenchPage';
import { LoginPage } from './pages/LoginPage';
import { ManualDraftPage } from './pages/ManualDraftPage';
import { OrderDetailPage } from './pages/OrderDetailPage';
import { OrderEditPage } from './pages/OrderEditPage';
import { OrdersPage } from './pages/OrdersPage';
import { RulesPage } from './pages/RulesPage';
import { UsersPage } from './pages/UsersPage';

function RequireAuth({ children }: { children: React.ReactNode }) {
  const { user, loading } = useAuth();
  if (loading) return <div className="boot-loading">正在加载…</div>;
  if (!user) return <Navigate to="/login" replace />;
  return children;
}

export function App() {
  return (
    <Routes>
      <Route path="/login" element={<LoginPage />} />
      <Route path="/" element={<RequireAuth><AppLayout /></RequireAuth>}>
        <Route index element={<Navigate to="/orders" replace />} />
        <Route path="orders" element={<OrdersPage />} />
        <Route path="orders/new" element={<OrderEditPage />} />
        <Route path="orders/:id" element={<OrderDetailPage />} />
        <Route path="orders/:id/edit" element={<OrderEditPage />} />
        <Route path="orders/:orderId/agent" element={<AfterSaleWorkbenchPage />} />
        <Route path="after-sales" element={<AfterSalesPage />} />
        <Route path="after-sales/new" element={<ManualDraftPage />} />
        <Route path="after-sales/:id" element={<AfterSaleWorkbenchPage />} />
        <Route path="rules" element={<RulesPage />} />
        <Route path="users" element={<UsersPage />} />
      </Route>
      <Route path="*" element={<Navigate to="/orders" replace />} />
    </Routes>
  );
}
