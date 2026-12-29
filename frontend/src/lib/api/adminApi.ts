import { buildSignal, parseError, requestJson } from './client';
import type {
  AdminCsrf,
  AdminFeedbackItem,
  AdminPreviewResult,
  AdminRunItem,
  AdminSession,
  AdminSourceConfig,
  AdminSourceInput,
  AdminSyncReport,
  FacultyItem,
  FeedbackStatus,
} from './types';

export function fetchAdminSession(signal?: AbortSignal): Promise<AdminSession> {
  return requestJson<AdminSession>('/api/admin/auth/session', {
    credentials: 'same-origin',
    signal,
  });
}

export function fetchAdminCsrf(signal?: AbortSignal): Promise<AdminCsrf> {
  return requestJson<AdminCsrf>('/api/admin/auth/csrf', {
    credentials: 'same-origin',
    signal,
  });
}

export async function adminLogin(
  username: string,
  password: string,
): Promise<void> {
  const csrf = await fetchAdminCsrf();
  const body = new URLSearchParams({ username, password });
  const response = await fetch('/api/admin/auth/login', {
    method: 'POST',
    credentials: 'same-origin',
    cache: 'no-store',
    headers: {
      'Content-Type': 'application/x-www-form-urlencoded',
      [csrf.headerName]: csrf.token,
      Accept: 'application/json, application/problem+json',
    },
    body: body.toString(),
    signal: buildSignal(),
  });
  if (!response.ok) {
    throw await parseError(response);
  }
}

export async function adminLogout(): Promise<void> {
  const csrf = await fetchAdminCsrf();
  const response = await fetch('/api/admin/auth/logout', {
    method: 'POST',
    credentials: 'same-origin',
    cache: 'no-store',
    headers: {
      [csrf.headerName]: csrf.token,
    },
    signal: buildSignal(),
  });
  if (!response.ok && response.status !== 204) {
    throw await parseError(response);
  }
}

async function adminMutateJson<T>(
  method: 'POST' | 'PUT',
  url: string,
  payload?: unknown,
  timeoutMs = 30000,
): Promise<T> {
  const csrf = await fetchAdminCsrf();
  const headers: Record<string, string> = {
    [csrf.headerName]: csrf.token,
  };
  if (payload !== undefined) {
    headers['Content-Type'] = 'application/json';
  }
  return requestJson<T>(
    url,
    {
      method,
      credentials: 'same-origin',
      headers,
      body: payload !== undefined ? JSON.stringify(payload) : undefined,
    },
    timeoutMs,
  );
}

export function fetchAdminFaculties(): Promise<FacultyItem[]> {
  return requestJson<FacultyItem[]>('/api/admin/faculties', {
    credentials: 'same-origin',
  });
}

export function saveAdminFaculty(
  id: string | null,
  key: string,
  name: string,
): Promise<FacultyItem> {
  return id
    ? adminMutateJson<FacultyItem>('PUT', `/api/admin/faculties/${id}`, {
        key,
        name,
      })
    : adminMutateJson<FacultyItem>('POST', '/api/admin/faculties', {
        key,
        name,
      });
}

export function fetchAdminSources(): Promise<AdminSourceConfig[]> {
  return requestJson<AdminSourceConfig[]>('/api/admin/sources', {
    credentials: 'same-origin',
  });
}

export function previewAdminSource(
  input: AdminSourceInput,
): Promise<AdminPreviewResult> {
  return adminMutateJson<AdminPreviewResult>(
    'POST',
    '/api/admin/sources/preview',
    input,
    55000,
  );
}

export function createAdminSource(
  input: AdminSourceInput,
): Promise<AdminSourceConfig> {
  return adminMutateJson<AdminSourceConfig>(
    'POST',
    '/api/admin/sources',
    input,
    55000,
  );
}

export function updateAdminSource(
  id: string,
  source: AdminSourceInput,
  version: number,
): Promise<AdminSourceConfig> {
  return adminMutateJson<AdminSourceConfig>('PUT', `/api/admin/sources/${id}`, {
    source,
    version,
  });
}

export function validateAdminSource(id: string): Promise<AdminSourceConfig> {
  return adminMutateJson<AdminSourceConfig>(
    'POST',
    `/api/admin/sources/${id}/validate`,
    undefined,
    55000,
  );
}

export function toggleAdminSourceEnabled(
  id: string,
  enabled: boolean,
  version: number,
): Promise<AdminSourceConfig> {
  return adminMutateJson<AdminSourceConfig>(
    'PUT',
    `/api/admin/sources/${id}/enabled`,
    { enabled, version },
  );
}

export function triggerAdminSync(id: string): Promise<AdminSyncReport> {
  return adminMutateJson<AdminSyncReport>(
    'POST',
    `/api/admin/sources/${id}/sync`,
    undefined,
    120000,
  );
}

export function fetchAdminSourceRuns(id: string): Promise<AdminRunItem[]> {
  return requestJson<AdminRunItem[]>(`/api/admin/sources/${id}/runs`, {
    credentials: 'same-origin',
  });
}

export function fetchAdminSourceCheckpoint(
  id: string,
): Promise<Record<string, unknown>> {
  return requestJson<Record<string, unknown>>(
    `/api/admin/sources/${id}/checkpoint`,
    { credentials: 'same-origin' },
  );
}

export function fetchAdminFeedback(
  status?: FeedbackStatus | '',
): Promise<AdminFeedbackItem[]> {
  const url = status
    ? `/api/admin/feedback?status=${encodeURIComponent(status)}`
    : '/api/admin/feedback';
  return requestJson<AdminFeedbackItem[]>(url, { credentials: 'same-origin' });
}

export function updateAdminFeedbackStatus(
  id: string,
  status: FeedbackStatus,
): Promise<AdminFeedbackItem> {
  return adminMutateJson<AdminFeedbackItem>(
    'PUT',
    `/api/admin/feedback/${id}/status`,
    { status },
  );
}

export async function deleteAdminFeedback(id: string): Promise<void> {
  const csrf = await fetchAdminCsrf();
  const response = await fetch(`/api/admin/feedback/${id}`, {
    method: 'DELETE',
    credentials: 'same-origin',
    cache: 'no-store',
    headers: { [csrf.headerName]: csrf.token },
    signal: buildSignal(),
  });
  if (!response.ok && response.status !== 204) {
    throw await parseError(response);
  }
}
