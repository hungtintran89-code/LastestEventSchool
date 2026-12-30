import { requestJson } from './client';
import type {
  FacultyItem,
  FeedPage,
  FeedbackReceipt,
  FeedbackSubmission,
  PublicConfig,
  SourceItem,
  SubscriptionConfig,
  SubscriptionReceipt,
  SubscriptionRequestPayload,
} from './types';

export interface FeedQuery {
  limit?: number;
  cursor?: string | null;
  facultyIds?: string[];
  commonOnly?: boolean;
  includeCommon?: boolean;
  sourceId?: string | null;
  drlOnly?: boolean;
}

export function fetchPublicConfig(signal?: AbortSignal): Promise<PublicConfig> {
  return requestJson<PublicConfig>('/api/v1/public-config', { signal });
}

export function fetchFaculties(signal?: AbortSignal): Promise<FacultyItem[]> {
  return requestJson<FacultyItem[]>('/api/v1/faculties', { signal });
}

export function fetchSources(
  options: {
    facultyIds?: string[];
    commonOnly?: boolean;
    includeCommon?: boolean;
  } = {},
  signal?: AbortSignal,
): Promise<SourceItem[]> {
  const params = new URLSearchParams();
  if (options.commonOnly) {
    params.set('commonOnly', 'true');
  } else if (options.facultyIds && options.facultyIds.length > 0) {
    params.set('facultyIds', options.facultyIds.join(','));
    if (options.includeCommon === false) {
      params.set('includeCommon', 'false');
    }
  }
  const qs = params.toString();
  return requestJson<SourceItem[]>(
    qs ? `/api/v1/sources?${qs}` : '/api/v1/sources',
    { signal },
  );
}

export function fetchFeed(
  query: FeedQuery,
  signal?: AbortSignal,
): Promise<FeedPage> {
  const params = new URLSearchParams();
  if (query.limit) params.set('limit', String(query.limit));
  if (query.sourceId) params.set('sourceId', query.sourceId);
  if (query.drlOnly) params.set('drlOnly', 'true');
  if (query.commonOnly) {
    params.set('commonOnly', 'true');
  } else if (query.facultyIds && query.facultyIds.length > 0) {
    params.set('facultyIds', query.facultyIds.join(','));
    if (query.includeCommon === false) {
      params.set('includeCommon', 'false');
    }
  }
  if (query.cursor) params.set('cursor', query.cursor);
  const qs = params.toString();
  return requestJson<FeedPage>(
    qs ? `/api/v1/announcements?${qs}` : '/api/v1/announcements',
    { signal },
  );
}

export function submitFeedback(
  payload: FeedbackSubmission,
  signal?: AbortSignal,
): Promise<FeedbackReceipt> {
  return requestJson<FeedbackReceipt>('/api/v1/feedback', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(payload),
    signal,
  });
}

export function fetchSubscriptionConfig(
  signal?: AbortSignal,
): Promise<SubscriptionConfig> {
  return requestJson<SubscriptionConfig>('/api/v1/subscriptions/config', {
    signal,
  });
}

export function requestSubscription(
  payload: SubscriptionRequestPayload,
  signal?: AbortSignal,
): Promise<SubscriptionReceipt> {
  return requestJson<SubscriptionReceipt>('/api/v1/subscriptions/request', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(payload),
    signal,
  });
}

export function verifySubscription(
  payload: { subscriptionId?: string; code?: string; token?: string },
  signal?: AbortSignal,
): Promise<SubscriptionReceipt> {
  return requestJson<SubscriptionReceipt>('/api/v1/subscriptions/verify', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(payload),
    signal,
  });
}

export function requestUnsubscribe(
  payload: SubscriptionRequestPayload,
  signal?: AbortSignal,
): Promise<SubscriptionReceipt> {
  return requestJson<SubscriptionReceipt>(
    '/api/v1/subscriptions/unsubscribe-request',
    {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(payload),
      signal,
    },
  );
}

export function verifyUnsubscribe(
  payload: { subscriptionId: string; code: string },
  signal?: AbortSignal,
): Promise<SubscriptionReceipt> {
  return requestJson<SubscriptionReceipt>(
    '/api/v1/subscriptions/unsubscribe-verify',
    {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(payload),
      signal,
    },
  );
}

export function unsubscribeNotification(
  token: string,
  signal?: AbortSignal,
): Promise<SubscriptionReceipt> {
  return requestJson<SubscriptionReceipt>('/api/v1/subscriptions/unsubscribe', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ token }),
    signal,
  });
}
