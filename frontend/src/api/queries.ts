import axios from 'axios';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { apiClient } from './client';
import { config } from '../config';
import type { DepositRequest, PagedTransactions, PagedUsers, Transfer, TransferRequest, UserInfo, Wallet } from './types';

/** A wallet is created on first deposit/credit, so a brand-new account legitimately has none yet. */
function isNotFound(error: unknown): boolean {
  return axios.isAxiosError(error) && error.response?.status === 404;
}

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

/** GET /api/v1/admin/users (ROLE_ADMIN) — called directly on auth-service, like /userinfo. */
export function useUsers(page = 0, size = 50) {
  return useQuery({
    queryKey: ['admin-users', page] as const,
    queryFn: async (): Promise<PagedUsers> => {
      const { data } = await apiClient.get<PagedUsers>(`${config.oidcAuthority}/api/v1/admin/users`, {
        params: { page, size },
      });
      return data;
    },
  });
}

/** GET /api/v1/wallets/me (via gateway). Returns null when the user has no wallet yet (404). */
export function useWallet() {
  return useQuery({
    queryKey: queryKeys.wallet,
    queryFn: async (): Promise<Wallet | null> => {
      try {
        const { data } = await apiClient.get<Wallet>('/api/v1/wallets/me');
        return data;
      } catch (error) {
        if (isNotFound(error)) return null;
        throw error;
      }
    },
  });
}

/** GET /api/v1/wallets/me/transactions (via gateway). Empty when there's no wallet yet (404). */
export function useTransactions(page = 0, size = 10) {
  return useQuery({
    queryKey: queryKeys.transactions(page),
    queryFn: async (): Promise<PagedTransactions> => {
      try {
        const { data } = await apiClient.get<PagedTransactions>('/api/v1/wallets/me/transactions', {
          params: { page, size },
        });
        return data;
      } catch (error) {
        if (isNotFound(error)) {
          return { content: [], page, size, totalElements: 0, totalPages: 0 };
        }
        throw error;
      }
    },
  });
}

/** POST /api/v1/wallets/me/deposit (via gateway). Funds the wallet, auto-creating it on first use. */
export function useDeposit() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: async (request: DepositRequest): Promise<Wallet> => {
      const { data } = await apiClient.post<Wallet>('/api/v1/wallets/me/deposit', request);
      return data;
    },
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: queryKeys.wallet });
      void queryClient.invalidateQueries({ queryKey: ['wallet-transactions'] });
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
