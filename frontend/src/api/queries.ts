import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { apiClient } from './client';
import { config } from '../config';
import type { PagedTransactions, Transfer, TransferRequest, UserInfo, Wallet } from './types';

export const queryKeys = {
  userInfo: ['userinfo'] as const,
  wallet: ['wallet'] as const,
  transactions: (page: number) => ['wallet-transactions', page] as const,
};

/** GET /userinfo — served by auth-service directly (absolute URL bypasses the gateway baseURL). */
export function useUserInfo() {
  return useQuery({
    queryKey: queryKeys.userInfo,
    queryFn: async (): Promise<UserInfo> => {
      const { data } = await apiClient.get<UserInfo>(`${config.oidcAuthority}/userinfo`);
      return data;
    },
  });
}

/** GET /api/v1/wallets/me (via gateway). */
export function useWallet() {
  return useQuery({
    queryKey: queryKeys.wallet,
    queryFn: async (): Promise<Wallet> => {
      const { data } = await apiClient.get<Wallet>('/api/v1/wallets/me');
      return data;
    },
  });
}

/** GET /api/v1/wallets/me/transactions (via gateway). */
export function useTransactions(page = 0, size = 10) {
  return useQuery({
    queryKey: queryKeys.transactions(page),
    queryFn: async (): Promise<PagedTransactions> => {
      const { data } = await apiClient.get<PagedTransactions>('/api/v1/wallets/me/transactions', {
        params: { page, size },
      });
      return data;
    },
  });
}

/** POST /api/v1/transactions/transfers (via gateway), with a fresh Idempotency-Key per attempt. */
export function useTransfer() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: async (request: TransferRequest): Promise<Transfer> => {
      const { data } = await apiClient.post<Transfer>('/api/v1/transactions/transfers', request, {
        headers: { 'Idempotency-Key': crypto.randomUUID() },
      });
      return data;
    },
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: queryKeys.wallet });
      void queryClient.invalidateQueries({ queryKey: ['wallet-transactions'] });
    },
  });
}
