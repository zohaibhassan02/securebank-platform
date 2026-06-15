export interface UserInfo {
  sub: string;
  email?: string;
  [claim: string]: unknown;
}

export interface Wallet {
  id: string;
  userId: string;
  balance: number;
  currency: string;
  status: string;
}

export interface Transaction {
  id: string;
  type: 'CREDIT' | 'DEBIT';
  amount: number;
  description: string;
  createdAt: string;
}

export interface PagedTransactions {
  content: Transaction[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

export interface Transfer {
  id: string;
  fromUserId: string;
  toUserId: string;
  amount: number;
  currency: string;
  status: 'PENDING' | 'COMPLETED' | 'FAILED' | 'REVERSED';
  failureReason?: string | null;
  initiatedAt: string;
  completedAt?: string | null;
}

export interface TransferRequest {
  toUserEmail: string;
  amount: number;
  currency: string;
}

export interface DepositRequest {
  amount: number;
  currency: string;
}

export interface AdminUser {
  id: string;
  email: string;
  roles: string[];
  status: string;
  createdAt: string;
  lastLoginAt: string | null;
}

export interface PagedUsers {
  content: AdminUser[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}
