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
  hasDrl?: boolean | null;
  drlStatus?: 'PENDING' | 'REVIEW' | 'CLASSIFIED';
}

export interface FeedPage {
  items: AnnouncementItem[];
  nextCursor: string | null;
  snapshotAt: string;
}

export interface DrlReviewItem {
  id: string;
  sourceName: string;
  title: string | null;
  content: string;
  contentState: ContentState;
  originalUrl: string;
  hasDrl: boolean | null;
  status: 'PENDING' | 'REVIEW' | 'CLASSIFIED';
  method: 'RULES' | 'ADMIN' | null;
  reason: string | null;
  evidence: string | null;
  contentHash: string;
  version: number;
}

export interface DrlReviewPage {
  items: DrlReviewItem[];
  nextOffset: number | null;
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
  received: number;
  inserted: number;
  revised: number;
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

export type TelegramOutboxState =
  | 'PENDING'
  | 'PROCESSING'
  | 'RETRY'
  | 'SENT'
  | 'UNCERTAIN'
  | 'DEAD'
  | 'CANCELLED';

export interface TelegramPolicyView {
  targetKey: string;
  enabled: boolean;
  activateFrom: string | null;
  dispatcherEnabled: boolean;
  botConfigured: boolean;
  chatConfigured: boolean;
  publicCtaEnabled: boolean;
  publicChannelUrl: string | null;
}

export interface TelegramOutboxStats {
  pending: number;
  processing: number;
  retry: number;
  sent: number;
  uncertain: number;
  dead: number;
  cancelled: number;
}

export interface TelegramAdminStatus {
  policy: TelegramPolicyView;
  stats: TelegramOutboxStats;
}

export interface TelegramOutboxItem {
  id: string;
  announcementId: string;
  sourceName: string;
  label: string;
  originalUrl: string;
  publishedAt: string | null;
  targetKey: string;
  state: TelegramOutboxState;
  attempts: number;
  createdAt: string;
  nextAttemptAt: string;
  messageId: string | null;
  sentAt: string | null;
  lastErrorCode: string | null;
}

export interface TelegramDispatchReport {
  reclaimedToUncertain: number;
  claimed: number;
  sent: number;
  retried: number;
  uncertain: number;
  dead: number;
  note: string;
}

export interface TelegramTestMessageResult {
  delivered: boolean;
  status: string;
  messageId: string | null;
  errorCode: string | null;
}

export type SubscriptionChannel = 'TELEGRAM' | 'EMAIL';
export type SubscriptionScopeMode = 'ALL' | 'DRL_ONLY';

export interface SubscriptionConfig {
  telegramEnabled: boolean;
  telegramBotUsername: string | null;
  emailEnabled: boolean;
}

export interface SubscriptionRequestPayload {
  channel: SubscriptionChannel;
  destination: string;
  scopeMode: SubscriptionScopeMode;
  facultyIds: string[];
  commonOnly: boolean;
  includeCommon?: boolean;
  website: string;
}

export interface SubscriptionReceipt {
  subscriptionId: string;
  channel: SubscriptionChannel;
  maskedDestination: string;
  scopeMode: SubscriptionScopeMode;
  commonOnly: boolean;
  status: 'PENDING_VERIFY' | 'PENDING_UNSUBSCRIBE' | 'ACTIVE' | 'UNSUBSCRIBED';
  expiresAt: string | null;
}

export interface AdminSubscriberItem {
  id: string;
  channel: SubscriptionChannel;
  maskedDestination: string;
  scopeMode: SubscriptionScopeMode;
  commonOnly: boolean;
  facultyCount: number;
  status: 'PENDING_VERIFY' | 'PENDING_UNSUBSCRIBE' | 'ACTIVE' | 'UNSUBSCRIBED';
  createdAt: string;
  activatedAt: string | null;
}

export interface AdminDeliveryItem {
  id: string;
  subscriptionId: string;
  channel: SubscriptionChannel;
  maskedDestination: string;
  announcementId: string;
  sourceName: string;
  label: string;
  originalUrl: string;
  triggerType: 'NEW_POST' | 'DRL_CONFIRMED';
  state: TelegramOutboxState;
  attempts: number;
  createdAt: string;
  nextAttemptAt: string;
  providerMessageId: string | null;
  sentAt: string | null;
  lastErrorCode: string | null;
}

export interface AdminNotificationSummary {
  telegramBotConfigured: boolean;
  telegramBotUsername: string | null;
  emailConfigured: boolean;
  emailHost: string | null;
  dispatcherEnabled: boolean;
  activeSubscriptions: number;
  pendingVerifySubscriptions: number;
  unsubscribedCount: number;
  stats: TelegramOutboxStats;
  subscriptions: AdminSubscriberItem[];
  deliveries: AdminDeliveryItem[];
}

export interface AdminIntegrationSettings {
  dispatcherEnabled: boolean;
  telegramBotUsername: string | null;
  telegramBotTokenSet: boolean;
  mailEnabled: boolean;
  mailHost: string | null;
  mailPort: number;
  mailUsername: string | null;
  mailFromAddress: string | null;
  mailFromName: string;
  mailStartTls: boolean;
  mailSsl: boolean;
  mailPublicBaseUrl: string;
  mailPasswordSet: boolean;
  aiEnabled: boolean;
  aiModel: string;
  aiMinConfidence: number;
  aiDailyBudget: number;
  aiApiKeySet: boolean;
  persistentEncryptionKeyConfigured: boolean;
}

export interface AdminTelegramSettingsInput {
  dispatcherEnabled: boolean;
  botUsername: string;
  botToken: string;
  clearBotToken: boolean;
}

export interface AdminMailSettingsInput {
  enabled: boolean;
  host: string;
  port: number;
  username: string;
  password: string;
  clearPassword: boolean;
  fromAddress: string;
  fromName: string;
  startTls: boolean;
  ssl: boolean;
  publicBaseUrl: string;
}

export interface AdminAiSettingsInput {
  enabled: boolean;
  model: string;
  apiKey: string;
  clearApiKey: boolean;
  minConfidence: number;
  dailyBudget: number;
}
