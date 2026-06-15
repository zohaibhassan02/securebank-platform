import { describe, it, expect, vi, beforeEach } from 'vitest';
import { render, screen } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import type { Mock } from 'vitest';
import { Dashboard } from '../src/pages/Dashboard';
import { useDeposit, useTransactions, useTransfer, useUserInfo, useWallet } from '../src/api/queries';

vi.mock('../src/api/queries', () => ({
  useUserInfo: vi.fn(),
  useWallet: vi.fn(),
  useTransactions: vi.fn(),
  useDeposit: vi.fn(),
  useTransfer: vi.fn(),
}));

vi.mock('../src/auth/useAuth', () => ({
  useAuth: () => ({ isAdmin: false }),
}));

const renderDashboard = () => render(<Dashboard />, { wrapper: MemoryRouter });

beforeEach(() => {
  (useUserInfo as Mock).mockReturnValue({ isLoading: false, data: { sub: 'alice@example.com', email: 'alice@example.com' } });
  (useDeposit as Mock).mockReturnValue({ mutate: vi.fn(), isPending: false, isError: false, isSuccess: false });
  (useTransfer as Mock).mockReturnValue({ mutate: vi.fn(), isPending: false, isError: false, isSuccess: false });
  (useTransactions as Mock).mockReturnValue({ isLoading: false, isError: false, data: { content: [] } });
  (useWallet as Mock).mockReturnValue({ isLoading: true, isError: false, data: undefined });
});

describe('Dashboard data loading states', () => {
  it('shows a loading state while the wallet query is pending', () => {
    (useWallet as Mock).mockReturnValue({ isLoading: true, isError: false, data: undefined });
    renderDashboard();
    expect(screen.getByText('Loading wallet…')).toBeInTheDocument();
  });

  it('shows an error state when the wallet query fails', () => {
    (useWallet as Mock).mockReturnValue({ isLoading: false, isError: true, data: undefined });
    renderDashboard();
    expect(screen.getByText('Couldn’t load your wallet.')).toBeInTheDocument();
  });

  it('renders the wallet balance on success', () => {
    (useWallet as Mock).mockReturnValue({
      isLoading: false,
      isError: false,
      data: { id: 'w1', userId: 'alice@example.com', balance: 70, currency: 'USD', status: 'ACTIVE' },
    });
    renderDashboard();
    expect(screen.getByLabelText('wallet balance')).toHaveTextContent('$70.00');
    expect(screen.getByText('Signed in as alice@example.com')).toBeInTheDocument();
  });
});
