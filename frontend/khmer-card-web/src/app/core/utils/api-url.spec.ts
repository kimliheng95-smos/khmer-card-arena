import { isLocalOrLanHost, resolveBackendEndpoints } from './api-url';

describe('api-url resolution', () => {
  it('uses port 8080 on localhost and LAN IPs', () => {
    expect(isLocalOrLanHost('localhost')).toBe(true);
    expect(isLocalOrLanHost('192.168.0.104')).toBe(true);
    expect(isLocalOrLanHost('172.20.10.6')).toBe(true);
    expect(isLocalOrLanHost('kimliheng95-smos.github.io')).toBe(false);

    expect(resolveBackendEndpoints('localhost', 'http:', '')).toEqual({
      apiUrl: 'http://localhost:8080/api',
      wsUrl: 'ws://localhost:8080/ws',
    });

    expect(resolveBackendEndpoints('192.168.0.104', 'http:', 'https://api.example.com')).toEqual({
      apiUrl: 'http://192.168.0.104:8080/api',
      wsUrl: 'ws://192.168.0.104:8080/ws',
    });
  });

  it('uses deployed https backend and wss broker on GitHub Pages', () => {
    expect(
      resolveBackendEndpoints(
        'kimliheng95-smos.github.io',
        'https:',
        'https://khmer-card-arena-api.onrender.com/',
      ),
    ).toEqual({
      apiUrl: 'https://khmer-card-arena-api.onrender.com/api',
      wsUrl: 'wss://khmer-card-arena-api.onrender.com/ws',
    });
  });
});
