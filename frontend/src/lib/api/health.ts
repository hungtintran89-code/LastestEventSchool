export interface HealthResponse {
  status: 'UP';
}

export async function readBackendHealth(
  signal?: AbortSignal,
): Promise<HealthResponse> {
  const response = await fetch('/actuator/health', {
    headers: { Accept: 'application/json' },
    cache: 'no-store',
    signal,
  });
  if (!response.ok) throw new Error('Máy chủ chưa sẵn sàng');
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
