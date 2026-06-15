import { Link } from 'react-router-dom';
import { useTransactions, useUserInfo, useWallet } from '../api/queries';
import { useAuth } from '../auth/useAuth';
import { WalletCard } from '../components/WalletCard';
import { TransactionList } from '../components/TransactionList';
import { DepositForm } from '../components/DepositForm';
import { TransferForm } from '../components/TransferForm';

export function Dashboard() {
  const { isAdmin } = useAuth();
  const userInfo = useUserInfo();
  const wallet = useWallet();
  const transactions = useTransactions();

  return (
    <main className="mx-auto max-w-3xl space-y-6 p-6">
      <header className="flex items-center justify-between">
        <div>
          <h1 className="text-2xl font-bold">Dashboard</h1>
          <p className="text-sm text-slate-500">
            {userInfo.isLoading ? 'Loading account…' : `Signed in as ${userInfo.data?.email ?? userInfo.data?.sub ?? 'user'}`}
          </p>
        </div>
        <div className="flex items-center gap-2">
          {isAdmin && (
            <Link to="/admin" className="rounded border border-slate-300 px-3 py-1.5 text-sm">Admin</Link>
          )}
          <Link to="/logout" className="rounded border border-slate-300 px-3 py-1.5 text-sm">Sign out</Link>
        </div>
      </header>

      <section aria-label="Wallet">
        {wallet.isLoading && <p className="text-slate-500">Loading wallet…</p>}
        {wallet.isError && <p role="alert" className="text-red-600">Couldn’t load your wallet.</p>}
        {!wallet.isLoading && !wallet.isError && <WalletCard wallet={wallet.data ?? null} />}
      </section>

      <div className="grid gap-4 md:grid-cols-2">
        <section className="rounded-lg border border-slate-200 bg-white p-5">
          <DepositForm />
        </section>
        <section className="rounded-lg border border-slate-200 bg-white p-5">
          <TransferForm />
        </section>
      </div>

      <section className="rounded-lg border border-slate-200 bg-white p-5" aria-label="Transactions">
        <h2 className="mb-3 text-lg font-semibold">Recent transactions</h2>
        {transactions.isLoading && <p className="text-slate-500">Loading transactions…</p>}
        {transactions.isError && <p role="alert" className="text-red-600">Couldn’t load transactions.</p>}
        {transactions.data && <TransactionList transactions={transactions.data.content} />}
      </section>
    </main>
  );
}
