import type { ProblemDetail } from './types';

export const DEFAULT_TIMEOUT_MS = 12000;

export class ApiError extends Error {
  readonly status: number;
  readonly code: string;

  constructor(status: number, code: string, message: string) {
    super(message);
    this.name = 'ApiError';
    this.status = status;
    this.code = code;
  }
}

export function buildSignal(
  signal?: AbortSignal,
  timeoutMs = DEFAULT_TIMEOUT_MS,
): AbortSignal {
  const deadline = AbortSignal.timeout(timeoutMs);
  return signal ? AbortSignal.any([signal, deadline]) : deadline;
}

function mimeType(response: Response): string {
  return (
    (response.headers.get('content-type') ?? '')
      .split(';')[0]
      ?.trim()
      .toLowerCase() ?? ''
  );
}

export async function parseError(response: Response): Promise<ApiError> {
  const mime = mimeType(response);
  if (mime === 'application/problem+json' || mime === 'application/json') {
    try {
      const parsed = (await response.json()) as Partial<ProblemDetail>;
      if (
        typeof parsed.code === 'string' &&
        typeof parsed.detail === 'string'
      ) {
        return new ApiError(response.status, parsed.code, parsed.detail);
      }
    } catch {
      // Fall through to generic status error.
    }
  }
  return new ApiError(
    response.status,
    `HTTP_${response.status}`,
    `Yêu cầu thất bại (HTTP ${response.status}).`,
  );
}

export async function requestJson<T>(
  url: string,
  init: RequestInit = {},
  timeoutMs = DEFAULT_TIMEOUT_MS,
): Promise<T> {
  const response = await fetch(url, {
    ...init,
    cache: 'no-store',
    headers: {
      Accept: 'application/json, application/problem+json',
      ...init.headers,
    },
    signal: buildSignal(init.signal ?? undefined, timeoutMs),
  });
  if (!response.ok) {
    throw await parseError(response);
  }
  const mime = mimeType(response);
  if (mime !== 'application/json') {
    throw new ApiError(
      response.status,
      'INVALID_CONTENT_TYPE',
      'Phản hồi máy chủ không đúng định dạng JSON.',
    );
  }
  return (await response.json()) as T;
}
