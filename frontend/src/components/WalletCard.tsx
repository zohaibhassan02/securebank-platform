import type { Wallet } from '../api/types';

export function WalletCard({ wallet }: { wallet: Wallet | null }) {
  const currency = wallet?.currency ?? 'USD';
  const formatted = new Intl.NumberFormat(undefined, {
    style: 'currency',
    currency,
  }).format(wallet?.balance ?? 0);

  return (
    <div className="rounded-lg border border-slate-200 bg-white p-5">
      <p className="text-sm text-slate-500">Balance</p>
      <p className="text-3xl font-semibold" aria-label="wallet balance">{formatted}</p>
      {wallet ? (
        <p className="mt-1 text-xs text-slate-400">Status: {wallet.status}</p>
      ) : (
        <p className="mt-1 text-xs text-slate-400">
          No wallet yet — make a deposit or receive a transfer to get started.
        </p>
      )}
    </div>
  );
}
