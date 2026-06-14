import axios from 'axios';
import { config } from '../config';

/**
 * Axios instance for the gateway-fronted resource APIs. The current access token and an
 * unauthorized handler are injected by the AuthProvider so this module stays free of React/auth
 * coupling.
 */
let tokenProvider: () => string | null = () => null;
let unauthorizedHandler: () => void = () => {};

export function setAuthTokenProvider(provider: () => string | null): void {
  tokenProvider = provider;
}

export function setUnauthorizedHandler(handler: () => void): void {
  unauthorizedHandler = handler;
}

export const apiClient = axios.create({ baseURL: config.gatewayUrl });

apiClient.interceptors.request.use((requestConfig) => {
  const token = tokenProvider();
  if (token) {
    requestConfig.headers.set('Authorization', `Bearer ${token}`);
  }
  return requestConfig;
});

apiClient.interceptors.response.use(
  (response) => response,
  (error) => {
    if (axios.isAxiosError(error) && error.response?.status === 401) {
      unauthorizedHandler();
    }
    return Promise.reject(error);
  },
);
