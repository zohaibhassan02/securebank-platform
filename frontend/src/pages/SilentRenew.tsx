import { useEffect } from 'react';
import { userManager } from '../auth/userManager';

/** Rendered inside the hidden silent-renew iframe; completes the prompt=none token refresh. */
export function SilentRenew() {
  useEffect(() => {
    void userManager.signinSilentCallback().catch(() => undefined);
  }, []);

  return null;
}
