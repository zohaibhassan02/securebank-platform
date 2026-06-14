import type { Wallet } from '../api/types';

export function WalletCard({ wallet }: { wallet: Wallet }) {
  const formatted = new Intl.NumberFormat(undefined, {
    style: 'currency',
    currency: wallet.currency,
  }).format(wallet.balance);

  return (
    <div className="rounded-lg border border-slate-200 bg-white p-5">
      <p className="text-sm text-slate-500">Balance</p>
      <p className="text-3xl font-semibold" aria-label="wallet balance">{formatted}</p>
      <p className="mt-1 text-xs text-slate-400">Status: {wallet.status}</p>
    </div>
  );
}
