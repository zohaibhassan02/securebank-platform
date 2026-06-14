import type { Transaction } from '../api/types';

export function TransactionList({ transactions }: { transactions: Transaction[] }) {
  if (transactions.length === 0) {
    return <p className="text-sm text-slate-500">No transactions yet.</p>;
  }

  return (
    <ul className="divide-y divide-slate-200" aria-label="recent transactions">
      {transactions.map((txn) => (
        <li key={txn.id} className="flex items-center justify-between py-2">
          <div>
            <p className="font-medium">{txn.description}</p>
            <p className="text-xs text-slate-400">{new Date(txn.createdAt).toLocaleString()}</p>
          </div>
          <span className={txn.type === 'CREDIT' ? 'text-green-700' : 'text-red-600'}>
            {txn.type === 'CREDIT' ? '+' : '−'}
            {txn.amount}
          </span>
        </li>
      ))}
    </ul>
  );
}
