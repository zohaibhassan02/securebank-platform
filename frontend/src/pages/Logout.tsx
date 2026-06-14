import { useEffect } from 'react';
import { useNavigate } from 'react-router-dom';
import { useAuth } from '../auth/useAuth';

export function Logout() {
  const navigate = useNavigate();
  const { logout } = useAuth();

  useEffect(() => {
    void logout().finally(() => navigate('/', { replace: true }));
  }, [logout, navigate]);

  return <p className="p-8 text-slate-500">Signing out…</p>;
}
