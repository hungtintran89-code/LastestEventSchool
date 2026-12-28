import { describe, expect, it, vi } from 'vitest';
import { readBackendHealth } from '../../src/lib/api/health';

describe('health client', () => {
  it('checks the backend and forwards cancellation', async () => {
    const fetchMock = vi
      .fn()
      .mockResolvedValue(new Response(JSON.stringify({ status: 'UP' })));
    vi.stubGlobal('fetch', fetchMock);
    const controller = new AbortController();
    await expect(readBackendHealth(controller.signal)).resolves.toEqual({
      status: 'UP',
    });
    expect(fetchMock).toHaveBeenCalledWith(
      '/actuator/health',
      expect.objectContaining({ signal: controller.signal, cache: 'no-store' }),
    );
  });

  it('does not accept an HTTP error as a healthy backend', async () => {
    vi.stubGlobal(
      'fetch',
      vi.fn().mockResolvedValue(new Response('{}', { status: 503 })),
    );
    await expect(readBackendHealth()).rejects.toThrow();
  });

  it.each([{ status: 'DOWN' }, {}, null, { status: 200 }])(
    'rejects invalid health payload %j',
    async (body) => {
      vi.stubGlobal(
        'fetch',
        vi.fn().mockResolvedValue(new Response(JSON.stringify(body))),
      );
      await expect(readBackendHealth()).rejects.toThrow();
    },
  );
});
