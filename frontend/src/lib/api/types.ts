export type SourceKind = 'FACEBOOK_PAGE' | 'WEBSITE';
export type DateBasis = 'PUBLISHED' | 'FIRST_SEEN';
export type ContentState = 'PRESENT' | 'NO_CAPTION' | 'UNAVAILABLE' | 'PARTIAL';
export type PublicationPrecision = 'SECOND' | 'DAY' | 'UNKNOWN';
export type SourceStatus =
  'NEVER_FETCHED' | 'OK' | 'WARNING' | 'ERROR' | 'DISABLED';

export type FeedbackCategory =
  'FEATURE_REQUEST' | 'NEW_SOURCE' | 'BUG_REPORT' | 'OTHER';

export type FeedbackStatus = 'NEW' | 'READ' | 'ARCHIVED';

export interface AnnouncementItem {
  id: string;
  sourceId: string;
  sourceName: string;
  sourceKind: SourceKind;
  label: string;
  excerpt: string;
  originalUrl: string;
  publishedAt: string | null;
  firstSeenAt: string;
  displayTime: string;
  dateBasis: DateBasis;
  contentState: ContentState;
  publicationPrecision: PublicationPrecision;
}

export interface FeedPage {
  items: AnnouncementItem[];
  nextCursor: string | null;
  snapshotAt: string;
}

export interface SourceItem {
  id: string;
  name: string;
  kind: SourceKind;
  url: string;
  status: SourceStatus;
  stale: boolean;
  lastAttemptAt: string | null;
  lastSuccessAt: string | null;
  warningCodes: string[];
}

export interface FacultyItem {
  id: string;
  key: string;
  name: string;
}

export interface PublicConfig {
  facultyKey: string;
  facultyName: string;
  telegramEnabled: boolean;
  telegramChannelUrl: string | null;
}

export interface ProblemDetail {
  type: string;
  title: string;
  status: number;
  detail: string;
  code: string;
}

export interface FeedbackSubmission {
  category: FeedbackCategory;
  message: string;
  contact?: string;
  website?: string;
}

export interface FeedbackReceipt {
  id: string;
  category: FeedbackCategory;
  status: FeedbackStatus;
  createdAt: string;
}

export interface AdminSession {
  authenticated: boolean;
  username: string | null;
}

export interface AdminCsrf {
  headerName: string;
  token: string;
}

export interface AdminSourceInput {
  name: string;
  kind: SourceKind;
  url: string;
  universityWide: boolean;
  facultyIds: string[];
}

export interface AdminSourceConfig {
  id: string;
  key: string;
  name: string;
  kind: SourceKind;
  url: string;
  enabled: boolean;
  universityWide: boolean;
  facultyIds: string[];
  externalProviderId: string | null;
  validatedAt: string | null;
  version: number;
}

export interface AdminPreviewResult {
  url: string;
  externalId: string | null;
  posts: Array<{
    externalId: string;
    originalUrl: string;
    title: string | null;
    content: string;
    contentState: ContentState;
    publishedAt: string | null;
    observedAt: string;
    publicationPrecision: PublicationPrecision;
  }>;
  warningCodes: string[];
}

export interface AdminSyncReport {
  runId: string;
  sourceId: string;
  status: string;
  received: number;
  inserted: number;
  revised: number;
  warningCodes: string[];
  errorCode: string | null;
  needsRecovery: boolean;
}

export interface AdminRunItem {
  id: string;
  mode: string;
  status: string;
  startedAt: string;
  finishedAt: string | null;
  receivedCount: number;
  insertedCount: number;
  revisedCount: number;
  warningCodes: string[];
  errorCode: string | null;
}

export interface AdminFeedbackItem {
  id: string;
  category: FeedbackCategory;
  message: string;
  contact: string | null;
  status: FeedbackStatus;
  createdAt: string;
}
