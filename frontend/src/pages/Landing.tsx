import { Link } from 'react-router-dom';
import { useAuth } from '../auth/useAuth';

export function Landing() {
  const { isAuthenticated, login } = useAuth();

  return (
    <main className="mx-auto mt-24 max-w-md rounded-lg border border-slate-200 bg-white p-8 text-center">
      <h1 className="text-3xl font-bold">SecureBank</h1>
      <p className="mt-2 text-slate-500">Sign in to view your wallet and send transfers.</p>

      <div className="mt-6 flex justify-center gap-3">
        {isAuthenticated ? (
          <Link to="/dashboard" className="rounded bg-slate-900 px-4 py-2 text-white">
            Go to dashboard
          </Link>
        ) : (
          <>
            <button onClick={() => void login()} className="rounded bg-slate-900 px-4 py-2 text-white">
              Sign in
            </button>
            <Link to="/register" className="rounded border border-slate-300 px-4 py-2">
              Register
            </Link>
          </>
        )}
      </div>
    </main>
  );
}
