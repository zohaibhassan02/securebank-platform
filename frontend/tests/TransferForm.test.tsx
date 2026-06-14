import { describe, it, expect, vi, beforeEach } from 'vitest';
import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { TransferForm } from '../src/components/TransferForm';

const mutate = vi.fn();
vi.mock('../src/api/queries', () => ({
  useTransfer: () => ({ mutate, isPending: false, isError: false, isSuccess: false, data: undefined }),
}));

beforeEach(() => {
  mutate.mockClear();
});

describe('TransferForm', () => {
  it('shows validation errors and does not submit on invalid input', async () => {
    const user = userEvent.setup();
    render(<TransferForm />);

    await user.type(screen.getByLabelText('Recipient email'), 'not-an-email');
    await user.clear(screen.getByLabelText('Amount'));
    await user.type(screen.getByLabelText('Amount'), '-5');
    await user.click(screen.getByRole('button', { name: /send transfer/i }));

    expect(await screen.findByText('Enter a valid email')).toBeInTheDocument();
    expect(screen.getByText('Enter a positive amount')).toBeInTheDocument();
    expect(mutate).not.toHaveBeenCalled();
  });

  it('submits a normalized transfer request when valid', async () => {
    const user = userEvent.setup();
    render(<TransferForm />);

    await user.type(screen.getByLabelText('Recipient email'), 'bob@example.com');
    await user.type(screen.getByLabelText('Amount'), '42.50');
    await user.clear(screen.getByLabelText('Currency'));
    await user.type(screen.getByLabelText('Currency'), 'usd');
    await user.click(screen.getByRole('button', { name: /send transfer/i }));

    await vi.waitFor(() => expect(mutate).toHaveBeenCalledTimes(1));
    expect(mutate.mock.calls[0][0]).toEqual({ toUserEmail: 'bob@example.com', amount: 42.5, currency: 'USD' });
  });
});
