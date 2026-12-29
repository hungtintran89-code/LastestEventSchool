import { describe, expect, it, vi } from 'vitest';
import { readBackendHealth } from '../../src/lib/api/health';

const JSON_HEADERS = { 'Content-Type': 'application/json' };

describe('health client', () => {
  it('checks the backend and forwards cancellation', async () => {
    const fetchMock = vi.fn().mockResolvedValue(
      new Response(JSON.stringify({ status: 'UP' }), {
        headers: JSON_HEADERS,
      }),
    );
    vi.stubGlobal('fetch', fetchMock);
    const controller = new AbortController();
    await expect(readBackendHealth(controller.signal)).resolves.toEqual({
      status: 'UP',
    });
    expect(fetchMock).toHaveBeenCalledWith(
      '/actuator/health',
      expect.objectContaining({
        signal: expect.any(AbortSignal),
        cache: 'no-store',
      }),
    );
    const options = fetchMock.mock.calls[0]?.[1] as RequestInit;
    controller.abort();
    expect(options.signal?.aborted).toBe(true);
  });

  it('retains its deadline even when the component supplies a cancellation signal', async () => {
    const deadline = new AbortController();
    const timeout = vi
      .spyOn(AbortSignal, 'timeout')
      .mockReturnValue(deadline.signal);
    vi.stubGlobal(
      'fetch',
      vi.fn(
        (_url, options: RequestInit) =>
          new Promise((_resolve, reject) => {
            options.signal?.addEventListener(
              'abort',
              () => reject(new Error('timeout')),
              { once: true },
            );
          }),
      ),
    );
    try {
      const pending = expect(
        readBackendHealth(new AbortController().signal),
      ).rejects.toThrow('timeout');
      deadline.abort();
      await pending;
    } finally {
      timeout.mockRestore();
    }
  });

  it('rejects a misleading Content-Type parameter containing application/json', async () => {
    vi.stubGlobal(
      'fetch',
      vi.fn().mockResolvedValue(
        new Response('{"status":"UP"}', {
          headers: { 'Content-Type': 'text/html; note=application/json' },
        }),
      ),
    );
    await expect(readBackendHealth()).rejects.toThrow();
  });

  it('attaches a default timeout signal when caller omits one', async () => {
    const fetchMock = vi.fn().mockResolvedValue(
      new Response(JSON.stringify({ status: 'UP' }), {
        headers: JSON_HEADERS,
      }),
    );
    vi.stubGlobal('fetch', fetchMock);
    await expect(readBackendHealth()).resolves.toEqual({ status: 'UP' });
    const options = fetchMock.mock.calls[0]?.[1] as RequestInit;
    expect(options.signal).toBeInstanceOf(AbortSignal);
  });

  it('rejects non-JSON responses such as HTML error pages', async () => {
    vi.stubGlobal(
      'fetch',
      vi.fn().mockResolvedValue(
        new Response('<html>UP</html>', {
          status: 200,
          headers: { 'Content-Type': 'text/html' },
        }),
      ),
    );
    await expect(readBackendHealth()).rejects.toThrow();
  });

  it('does not accept an HTTP error as a healthy backend', async () => {
    vi.stubGlobal(
      'fetch',
      vi
        .fn()
        .mockResolvedValue(
          new Response('{}', { status: 503, headers: JSON_HEADERS }),
        ),
    );
    await expect(readBackendHealth()).rejects.toThrow();
  });

  it.each([{ status: 'DOWN' }, {}, null, { status: 200 }])(
    'rejects invalid health payload %j',
    async (body) => {
      vi.stubGlobal(
        'fetch',
        vi
          .fn()
          .mockResolvedValue(
            new Response(JSON.stringify(body), { headers: JSON_HEADERS }),
          ),
      );
      await expect(readBackendHealth()).rejects.toThrow();
    },
  );
});
