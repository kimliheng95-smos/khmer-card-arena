import { DEPLOYED_BACKEND_URL } from '../config/api-config';

export interface BackendEndpoints {
  apiUrl: string;
  wsUrl: string;
}

export function isLocalOrLanHost(hostname: string): boolean {
  if (!hostname || hostname === 'localhost' || hostname === '127.0.0.1' || hostname === '[::1]') {
    return true;
  }
  if (hostname.startsWith('192.168.') || hostname.startsWith('10.')) {
    return true;
  }
  const m = /^172\.(\d{1,3})\./.exec(hostname);
  if (m) {
    const second = Number(m[1]);
    return second >= 16 && second <= 31;
  }
  return false;
}

export function resolveBackendEndpoints(
  hostname: string,
  protocol: string,
  deployedBackendUrl: string,
): BackendEndpoints {
  const safeHost = hostname || 'localhost';
  if (isLocalOrLanHost(safeHost)) {
    return {
      apiUrl: `http://${safeHost}:8080/api`,
      wsUrl: `ws://${safeHost}:8080/ws`,
    };
  }

  const trimmed = deployedBackendUrl.trim().replace(/\/+$/, '');
  if (trimmed) {
    const wsBase = trimmed.replace(/^https:\/\//i, 'wss://').replace(/^http:\/\//i, 'ws://');
    return {
      apiUrl: `${trimmed}/api`,
      wsUrl: `${wsBase}/ws`,
    };
  }

  const httpProto = protocol === 'https:' ? 'https:' : 'http:';
  const wsProto = protocol === 'https:' ? 'wss:' : 'ws:';
  return {
    apiUrl: `${httpProto}//${safeHost}/api`,
    wsUrl: `${wsProto}//${safeHost}/ws`,
  };
}

export function apiBaseUrl(): string {
  const host =
    typeof window !== 'undefined' && window.location?.hostname ? window.location.hostname : 'localhost';
  const proto =
    typeof window !== 'undefined' && window.location?.protocol ? window.location.protocol : 'http:';
  return resolveBackendEndpoints(host, proto, DEPLOYED_BACKEND_URL).apiUrl;
}

export function wsBrokerUrl(): string {
  const host =
    typeof window !== 'undefined' && window.location?.hostname ? window.location.hostname : 'localhost';
  const proto =
    typeof window !== 'undefined' && window.location?.protocol ? window.location.protocol : 'http:';
  return resolveBackendEndpoints(host, proto, DEPLOYED_BACKEND_URL).wsUrl;
}

export function isMissingCloudBackendConfig(): boolean {
  if (typeof window === 'undefined' || !window.location?.hostname) {
    return false;
  }
  return !isLocalOrLanHost(window.location.hostname) && DEPLOYED_BACKEND_URL.trim() === '';
}
