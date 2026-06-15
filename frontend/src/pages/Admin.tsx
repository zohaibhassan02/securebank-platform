import { Link, Navigate } from 'react-router-dom';
import { useUsers } from '../api/queries';
import { useAuth } from '../auth/useAuth';

export function Admin() {
  const { isAdmin } = useAuth();
  const users = useUsers();

  // Admin-only: a signed-in non-admin is sent back to their dashboard.
  if (!isAdmin) {
    return <Navigate to="/dashboard" replace />;
  }

  return (
    <main className="mx-auto max-w-4xl space-y-6 p-6">
      <header className="flex items-center justify-between">
        <div>
          <h1 className="text-2xl font-bold">Admin · Users</h1>
          <p className="text-sm text-slate-500">
            {users.data ? `${users.data.totalElements} user(s)` : 'All registered users'} — requires the ADMIN role.
          </p>
        </div>
        <Link to="/dashboard" className="rounded border border-slate-300 px-3 py-1.5 text-sm">← Dashboard</Link>
      </header>

      <section className="rounded-lg border border-slate-200 bg-white p-5" aria-label="Users">
        {users.isLoading && <p className="text-slate-500">Loading users…</p>}
        {users.isError && <p role="alert" className="text-red-600">Couldn’t load users.</p>}
        {users.data && (
          <table className="w-full text-left text-sm">
            <thead>
              <tr className="border-b border-slate-200 text-slate-500">
                <th className="py-2 pr-4 font-medium">Email</th>
                <th className="py-2 pr-4 font-medium">Roles</th>
                <th className="py-2 pr-4 font-medium">Status</th>
                <th className="py-2 pr-4 font-medium">Created</th>
                <th className="py-2 font-medium">Last login</th>
              </tr>
            </thead>
            <tbody>
              {users.data.content.map((u) => (
                <tr key={u.id} className="border-b border-slate-100">
                  <td className="py-2 pr-4">{u.email}</td>
                  <td className="py-2 pr-4">
                    {u.roles.map((r) => (
                      <span
                        key={r}
                        className={`mr-1 rounded px-1.5 py-0.5 text-xs ${
                          r === 'ADMIN' ? 'bg-slate-900 text-white' : 'bg-slate-100 text-slate-700'
                        }`}
                      >
                        {r}
                      </span>
                    ))}
                  </td>
                  <td className="py-2 pr-4">{u.status}</td>
                  <td className="py-2 pr-4">{new Date(u.createdAt).toLocaleDateString()}</td>
                  <td className="py-2">{u.lastLoginAt ? new Date(u.lastLoginAt).toLocaleString() : '—'}</td>
                </tr>
              ))}
            </tbody>
          </table>
        )}
      </section>
    </main>
  );
}
