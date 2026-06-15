import { useEffect } from 'react';
import { useNavigate } from 'react-router-dom';
import { useAuth } from '../auth/useAuth';

export function Logout() {
  const navigate = useNavigate();
  const { logout } = useAuth();

  useEffect(() => {
    // On success, logout() redirects to the IdP end-session endpoint and back, so we don't navigate
    // here. Only fall back to the landing page if the redirect couldn't be initiated.
    logout().catch(() => navigate('/', { replace: true }));
  }, [logout, navigate]);

  return <p className="p-8 text-slate-500">Signing out…</p>;
}
