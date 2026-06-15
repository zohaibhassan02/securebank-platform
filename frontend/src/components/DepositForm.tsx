import { useForm } from 'react-hook-form';
import { zodResolver } from '@hookform/resolvers/zod';
import { z } from 'zod';
import { useDeposit } from '../api/queries';

const depositSchema = z.object({
  amount: z
    .string()
    .refine((value) => {
      const parsed = Number(value);
      return Number.isFinite(parsed) && parsed > 0;
    }, 'Enter a positive amount'),
  currency: z.string().trim().length(3, 'Use a 3-letter currency code'),
});

type DepositFormValues = z.infer<typeof depositSchema>;

export function DepositForm() {
  const deposit = useDeposit();
  const { register, handleSubmit, reset, formState } = useForm<DepositFormValues>({
    resolver: zodResolver(depositSchema),
    mode: 'onSubmit',
    defaultValues: { amount: '', currency: 'USD' },
  });
  const { errors } = formState;

  const onSubmit = handleSubmit((values) => {
    deposit.mutate(
      { amount: Number(values.amount), currency: values.currency.toUpperCase() },
      { onSuccess: () => reset({ amount: '', currency: values.currency.toUpperCase() }) },
    );
  });

  return (
    <form onSubmit={onSubmit} noValidate className="space-y-3" aria-label="Deposit funds">
      <h3 className="text-lg font-semibold">Add funds</h3>

      <div className="flex gap-3">
        <div className="flex-1">
          <label htmlFor="deposit-amount" className="block text-sm font-medium">Amount</label>
          <input
            id="deposit-amount"
            inputMode="decimal"
            className="mt-1 w-full rounded border border-slate-300 px-3 py-2"
            {...register('amount')}
          />
          {errors.amount && <p role="alert" className="mt-1 text-sm text-red-600">{errors.amount.message}</p>}
        </div>
        <div className="w-24">
          <label htmlFor="deposit-currency" className="block text-sm font-medium">Currency</label>
          <input
            id="deposit-currency"
            className="mt-1 w-full rounded border border-slate-300 px-3 py-2 uppercase"
            {...register('currency')}
          />
          {errors.currency && <p role="alert" className="mt-1 text-sm text-red-600">{errors.currency.message}</p>}
        </div>
      </div>

      <button
        type="submit"
        disabled={deposit.isPending}
        className="rounded bg-slate-900 px-4 py-2 text-white disabled:opacity-50"
      >
        {deposit.isPending ? 'Depositing…' : 'Deposit'}
      </button>

      {deposit.isSuccess && (
        <p role="status" className="text-sm text-green-700">Deposit complete — your balance is updated.</p>
      )}
      {deposit.isError && (
        <p role="alert" className="text-sm text-red-600">Deposit failed. Please try again.</p>
      )}
    </form>
  );
}
