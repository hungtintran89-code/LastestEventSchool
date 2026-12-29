export interface HealthResponse {
  status: 'UP';
}

const DEFAULT_HEALTH_TIMEOUT_MS = 8000;

export async function readBackendHealth(
  signal?: AbortSignal,
): Promise<HealthResponse> {
  const deadline = AbortSignal.timeout(DEFAULT_HEALTH_TIMEOUT_MS);
  const requestSignal = signal ? AbortSignal.any([signal, deadline]) : deadline;
  const response = await fetch('/actuator/health', {
    headers: { Accept: 'application/json' },
    cache: 'no-store',
    signal: requestSignal,
  });
  if (!response.ok) throw new Error('Máy chủ chưa sẵn sàng');
  const contentType = response.headers.get('content-type') ?? '';
  if (contentType.split(';')[0]?.trim().toLowerCase() !== 'application/json') {
    throw new Error('Phản hồi trạng thái máy chủ không đúng định dạng JSON');
  }
  const body: unknown = await response.json();
  if (
    typeof body !== 'object' ||
    body === null ||
    !('status' in body) ||
    body.status !== 'UP'
  ) {
    throw new Error('Phản hồi trạng thái máy chủ không hợp lệ');
  }
  return { status: 'UP' };
}
