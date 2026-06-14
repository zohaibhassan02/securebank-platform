import { UserManager, WebStorageStateStore, type UserManagerSettings } from 'oidc-client-ts';
import { config } from '../config';

/**
 * Authorization Code + PKCE against auth-service. Public clients get no refresh token from SAS, so
 * silent renew uses a hidden `prompt=none` iframe (silent_redirect_uri) against the IdP session.
 */
export function createUserManager(): UserManager {
  const settings: UserManagerSettings = {
    authority: config.oidcAuthority,
    client_id: config.oidcClientId,
    redirect_uri: config.oidcRedirectUri,
    silent_redirect_uri: `${window.location.origin}/silent-renew`,
    post_logout_redirect_uri: `${window.location.origin}/`,
    response_type: 'code',
    scope: 'openid profile',
    automaticSilentRenew: true,
    monitorSession: false,
    userStore: new WebStorageStateStore({ store: window.localStorage }),
  };
  return new UserManager(settings);
}

export const userManager = createUserManager();
