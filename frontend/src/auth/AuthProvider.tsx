import { createContext, useEffect, useMemo, useRef, useState, type ReactNode } from 'react';
import type { User, UserManager } from 'oidc-client-ts';
import { userManager as defaultUserManager } from './userManager';
import { setAuthTokenProvider, setUnauthorizedHandler } from '../api/client';

export interface AuthContextValue {
  user: User | null;
  isAuthenticated: boolean;
  isLoading: boolean;
  isAdmin: boolean;
  accessToken: string | null;
  login: () => Promise<void>;
  logout: () => Promise<void>;
}

/** Roles live in the access token's `roles` claim (not the id_token); decode them client-side. */
function rolesFromAccessToken(accessToken: string | undefined): string[] {
  if (!accessToken) return [];
  try {
    const payload = accessToken.split('.')[1];
    const json = JSON.parse(atob(payload.replace(/-/g, '+').replace(/_/g, '/'))) as { roles?: unknown };
    return Array.isArray(json.roles) ? (json.roles as string[]) : [];
  } catch {
    return [];
  }
}

export const AuthContext = createContext<AuthContextValue | undefined>(undefined);

interface AuthProviderProps {
  children: ReactNode;
  userManager?: UserManager;
}

/**
 * Owns the OIDC user lifecycle: loads any stored session, reacts to renew/expiry events, and on a
 * failed silent renew (or a 401 from the API) forces logout. Exposes the access token to the shared
 * axios instance via {@link setAuthTokenProvider}.
 */
export function AuthProvider({ children, userManager = defaultUserManager }: AuthProviderProps) {
  const [user, setUser] = useState<User | null>(null);
  const [isLoading, setIsLoading] = useState(true);
  const userRef = useRef<User | null>(null);
  userRef.current = user;

  useEffect(() => {
    let active = true;
    setAuthTokenProvider(() => userRef.current?.access_token ?? null);

    const forceLogout = (): void => {
      void userManager.removeUser().finally(() => {
        if (active) {
          setUser(null);
        }
      });
    };
    setUnauthorizedHandler(forceLogout);

    userManager
      .getUser()
      .then((stored) => {
        if (active) {
          setUser(stored && !stored.expired ? stored : null);
          setIsLoading(false);
        }
      })
      .catch(() => {
        if (active) {
          setIsLoading(false);
        }
      });

    const onLoaded = (loaded: User): void => setUser(loaded);
    const onUnloaded = (): void => setUser(null);
    userManager.events.addUserLoaded(onLoaded);
    userManager.events.addUserUnloaded(onUnloaded);
    userManager.events.addAccessTokenExpired(forceLogout);
    userManager.events.addSilentRenewError(forceLogout);

    return () => {
      active = false;
      userManager.events.removeUserLoaded(onLoaded);
      userManager.events.removeUserUnloaded(onUnloaded);
      userManager.events.removeAccessTokenExpired(forceLogout);
      userManager.events.removeSilentRenewError(forceLogout);
    };
  }, [userManager]);

  const value = useMemo<AuthContextValue>(
    () => ({
      user,
      isAuthenticated: Boolean(user) && !user?.expired,
      isLoading,
      isAdmin: rolesFromAccessToken(user?.access_token).includes('ADMIN'),
      accessToken: user?.access_token ?? null,
      login: () => userManager.signinRedirect(),
      logout: async () => {
        // Clear the local SPA session first, then run RP-initiated logout against the IdP's
        // end-session endpoint so the auth-service session cookie is cleared too — otherwise the
        // next sign-in silently re-uses the existing IdP session (SSO) and skips the login prompt.
        const idTokenHint = user?.id_token;
        await userManager.removeUser();
        setUser(null);
        if (idTokenHint) {
          await userManager.signoutRedirect({ id_token_hint: idTokenHint });
        } else {
          // Without an id_token the IdP can't validate the end-session request (it would land on an
          // error page). The local session is already cleared, so just return to the landing page.
          window.location.assign('/');
        }
      },
    }),
    [user, isLoading, userManager],
  );

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}
