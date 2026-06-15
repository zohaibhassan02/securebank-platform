import { useForm } from 'react-hook-form';
import { zodResolver } from '@hookform/resolvers/zod';
import { z } from 'zod';
import axios from 'axios';
import { useTransfer } from '../api/queries';

/** Surface the real reason (recipient missing, insufficient funds, …) instead of a generic message. */
function transferErrorMessage(error: unknown): string {
  if (axios.isAxiosError(error)) {
    const status = error.response?.status;
    const data = error.response?.data as { detail?: string; title?: string } | undefined;
    if (status === 404) return 'Recipient not found — they need a registered SecureBank account.';
    if (data?.detail) return data.detail;
    if (data?.title) return data.title;
  }
  return 'Transfer failed. Please check the details and try again.';
}

const transferSchema = z.object({
  toUserEmail: z.string().email('Enter a valid email'),
  amount: z
    .string()
    .refine((value) => {
      const parsed = Number(value);
      return Number.isFinite(parsed) && parsed > 0;
    }, 'Enter a positive amount'),
  currency: z.string().trim().length(3, 'Use a 3-letter currency code'),
});

type TransferFormValues = z.infer<typeof transferSchema>;

export function TransferForm() {
  const transfer = useTransfer();
  const { register, handleSubmit, reset, formState } = useForm<TransferFormValues>({
    resolver: zodResolver(transferSchema),
    mode: 'onSubmit',
    defaultValues: { toUserEmail: '', amount: '', currency: 'USD' },
  });
  const { errors } = formState;

  const onSubmit = handleSubmit((values) => {
    transfer.mutate(
      {
        toUserEmail: values.toUserEmail,
        amount: Number(values.amount),
        currency: values.currency.toUpperCase(),
      },
      { onSuccess: () => reset({ toUserEmail: '', amount: '', currency: values.currency.toUpperCase() }) },
    );
  });

  return (
    <form onSubmit={onSubmit} noValidate className="space-y-3" aria-label="Transfer funds">
      <h3 className="text-lg font-semibold">Transfer funds</h3>

      <div>
        <label htmlFor="toUserEmail" className="block text-sm font-medium">Recipient email</label>
        <input
          id="toUserEmail"
          type="email"
          className="mt-1 w-full rounded border border-slate-300 px-3 py-2"
          {...register('toUserEmail')}
        />
        {errors.toUserEmail && <p role="alert" className="mt-1 text-sm text-red-600">{errors.toUserEmail.message}</p>}
      </div>

      <div className="flex gap-3">
        <div className="flex-1">
          <label htmlFor="amount" className="block text-sm font-medium">Amount</label>
          <input
            id="amount"
            inputMode="decimal"
            className="mt-1 w-full rounded border border-slate-300 px-3 py-2"
            {...register('amount')}
          />
          {errors.amount && <p role="alert" className="mt-1 text-sm text-red-600">{errors.amount.message}</p>}
        </div>
        <div className="w-24">
          <label htmlFor="currency" className="block text-sm font-medium">Currency</label>
          <input
            id="currency"
            className="mt-1 w-full rounded border border-slate-300 px-3 py-2 uppercase"
            {...register('currency')}
          />
          {errors.currency && <p role="alert" className="mt-1 text-sm text-red-600">{errors.currency.message}</p>}
        </div>
      </div>

      <button
        type="submit"
        disabled={transfer.isPending}
        className="rounded bg-slate-900 px-4 py-2 text-white disabled:opacity-50"
      >
        {transfer.isPending ? 'Sending…' : 'Send transfer'}
      </button>

      {transfer.isSuccess && (
        <p role="status" className="text-sm text-green-700">
          Transfer {transfer.data.status.toLowerCase()} (id {transfer.data.id}).
        </p>
      )}
      {transfer.isError && (
        <p role="alert" className="text-sm text-red-600">{transferErrorMessage(transfer.error)}</p>
      )}
    </form>
  );
}
