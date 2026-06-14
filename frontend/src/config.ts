import { z } from 'zod';

const envSchema = z.object({
  VITE_GATEWAY_URL: z.string().url().default('http://localhost:8080'),
  VITE_OIDC_AUTHORITY: z.string().url().default('http://localhost:9000'),
  VITE_OIDC_CLIENT_ID: z.string().min(1).default('securebank-spa'),
  VITE_OIDC_REDIRECT_URI: z.string().url().default('http://localhost:5173/callback'),
});

const parsed = envSchema.parse(import.meta.env);

export const config = {
  gatewayUrl: parsed.VITE_GATEWAY_URL,
  oidcAuthority: parsed.VITE_OIDC_AUTHORITY,
  oidcClientId: parsed.VITE_OIDC_CLIENT_ID,
  oidcRedirectUri: parsed.VITE_OIDC_REDIRECT_URI,
} as const;
