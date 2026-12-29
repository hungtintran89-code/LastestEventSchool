import { describe, expect, it } from 'vitest';
import { ApiError } from '../../src/lib/api/client';
import type { AdminSourceConfig } from '../../src/lib/api/types';
import {
  adminErrorMessage,
  hasSourceAudience,
  sourceNextStep,
  syncResultMessage,
} from '../../src/lib/adminWorkflow';

const source: AdminSourceConfig = {
  id: 'source',
  key: 'sgu',
  name: 'SGU',
  kind: 'FACEBOOK_PAGE',
  url: 'https://www.facebook.com/School',
  enabled: false,
  universityWide: false,
  facultyIds: [],
  externalProviderId: null,
  validatedAt: null,
  version: 1,
};
describe('admin workflow guidance', () => {
  it('explains imported sources without an audience before validation/enable/sync', () => {
    expect(hasSourceAudience(source)).toBe(false);
    expect(sourceNextStep(source)).toContain('Sửa phạm vi');
    expect(sourceNextStep({ ...source, universityWide: true })).toContain(
      'kiểm chứng',
    );
    expect(
      sourceNextStep({
        ...source,
        universityWide: true,
        validatedAt: '2026-12-29T00:00:00Z',
      }),
    ).toContain('bật nguồn');
    expect(hasSourceAudience({ ...source, facultyIds: ['cntt'] })).toBe(true);
  });
  it('uses safe error codes to explain what to fix instead of the generic backend detail', () => {
    const error = new ApiError(
      400,
      'INVALID_SOURCE_AUDIENCE',
      'Check the safe error code and source status.',
    );
    expect(adminErrorMessage(error)).toContain('gắn ít nhất một khoa');
    expect(adminErrorMessage(error)).not.toContain('Check the safe');
    expect(
      adminErrorMessage(new ApiError(409, 'SOURCE_COOLDOWN', 'generic')),
    ).toContain('thử kế tiếp');
    expect(
      adminErrorMessage(
        new ApiError(500, 'NEW_UNEXPECTED_CODE', 'private SQL detail'),
      ),
    ).not.toContain('private SQL');
  });
  it('does not describe partial/failed sync runs as a completed success', () => {
    const run = {
      runId: 'r',
      sourceId: 's',
      status: 'PARTIAL',
      received: 6,
      inserted: 2,
      revised: 0,
      warningCodes: [],
      errorCode: 'BUDGET_EXHAUSTED',
      needsRecovery: true,
    };
    expect(syncResultMessage(run)).toContain('chưa hoàn tất');
    expect(syncResultMessage(run)).toContain('thêm mới 2');
    expect(
      syncResultMessage({
        ...run,
        status: 'SUCCESS',
        errorCode: null,
        needsRecovery: false,
      }),
    ).toContain('hoàn tất:');
  });
});
