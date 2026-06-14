import { useEffect } from 'react';
import { useNavigate } from 'react-router-dom';
import { userManager } from '../auth/userManager';

export function Callback() {
  const navigate = useNavigate();

  useEffect(() => {
    userManager
      .signinRedirectCallback()
      .then(() => navigate('/dashboard', { replace: true }))
      .catch(() => navigate('/', { replace: true }));
  }, [navigate]);

  return <p className="p-8 text-slate-500">Completing sign-in…</p>;
}
