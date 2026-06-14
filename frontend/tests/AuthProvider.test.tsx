import { describe, it, expect, vi, beforeEach } from 'vitest';
import { render, screen, waitFor } from '@testing-library/react';
import type { User, UserManager } from 'oidc-client-ts';
import { AuthProvider } from '../src/auth/AuthProvider';
import { useAuth } from '../src/auth/useAuth';

// Capture the token provider the AuthProvider registers with the axios client.
let capturedTokenProvider: (() => string | null) | null = null;
const unauthorizedHandler = vi.fn();
vi.mock('../src/api/client', () => ({
  setAuthTokenProvider: (fn: () => string | null) => {
    capturedTokenProvider = fn;
  },
  setUnauthorizedHandler: () => unauthorizedHandler,
}));

interface FakeUserManager extends UserManager {
  fire: (event: 'silentRenewError' | 'accessTokenExpired') => void;
}

function createFakeUserManager(initialUser: User | null): FakeUserManager {
  const handlers: Record<string, Array<(...args: unknown[]) => void>> = {
    silentRenewError: [],
    accessTokenExpired: [],
  };
  const register = (key: string) => (cb: (...args: unknown[]) => void) => handlers[key]?.push(cb);
  const noop = (): void => undefined;

  return {
    getUser: vi.fn().mockResolvedValue(initialUser),
    removeUser: vi.fn().mockResolvedValue(undefined),
    signinRedirect: vi.fn().mockResolvedValue(undefined),
    events: {
      addUserLoaded: noop,
      removeUserLoaded: noop,
      addUserUnloaded: noop,
      removeUserUnloaded: noop,
      addAccessTokenExpired: register('accessTokenExpired'),
      removeAccessTokenExpired: noop,
      addSilentRenewError: register('silentRenewError'),
      removeSilentRenewError: noop,
    },
    fire: (event: 'silentRenewError' | 'accessTokenExpired') => handlers[event]?.forEach((cb) => cb()),
  } as unknown as FakeUserManager;
}

function Probe() {
  const { isAuthenticated, isLoading, accessToken } = useAuth();
  if (isLoading) {
    return <div>loading</div>;
  }
  return <div>{isAuthenticated ? `auth:${accessToken}` : 'anon'}</div>;
}

const user = { access_token: 'tok-123', expired: false } as unknown as User;

beforeEach(() => {
  capturedTokenProvider = null;
});

describe('AuthProvider', () => {
  it('exposes an authenticated session and a token provider for the API client', async () => {
    const manager = createFakeUserManager(user);
    render(
      <AuthProvider userManager={manager}>
        <Probe />
      </AuthProvider>,
    );

    expect(await screen.findByText('auth:tok-123')).toBeInTheDocument();
    expect(capturedTokenProvider?.()).toBe('tok-123');
  });

  it('renders as anonymous when there is no stored user', async () => {
    const manager = createFakeUserManager(null);
    render(
      <AuthProvider userManager={manager}>
        <Probe />
      </AuthProvider>,
    );
    expect(await screen.findByText('anon')).toBeInTheDocument();
  });

  it('logs out when a silent renew fails', async () => {
    const manager = createFakeUserManager(user);
    render(
      <AuthProvider userManager={manager}>
        <Probe />
      </AuthProvider>,
    );
    expect(await screen.findByText('auth:tok-123')).toBeInTheDocument();

    manager.fire('silentRenewError');

    await waitFor(() => expect(manager.removeUser).toHaveBeenCalled());
    expect(await screen.findByText('anon')).toBeInTheDocument();
  });
});
