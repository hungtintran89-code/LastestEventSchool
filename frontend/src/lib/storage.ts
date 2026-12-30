import type { FacultyItem } from './api/types';

const LEGACY_STORAGE_KEY = 'sgu_notice_selected_faculties_v1';
const SCOPE_STORAGE_KEY = 'sgu_notice_scope_v2';

export interface ScopeSelection {
  includeCommon: boolean;
  facultyIds: string[];
}

/**
 * null => user has not saved a preference yet (first visit -> default Toàn trường only)
 */
export function loadStoredScope(): ScopeSelection | null {
  try {
    const rawV2 = window.localStorage.getItem(SCOPE_STORAGE_KEY);
    if (rawV2 !== null) {
      const parsed: unknown = JSON.parse(rawV2);
      if (parsed && typeof parsed === 'object') {
        const obj = parsed as Record<string, unknown>;
        const includeCommon =
          typeof obj.includeCommon === 'boolean' ? obj.includeCommon : true;
        const facultyIds = Array.isArray(obj.facultyIds)
          ? obj.facultyIds.filter(
              (item): item is string => typeof item === 'string',
            )
          : [];
        return { includeCommon, facultyIds };
      }
    }
    const rawLegacy = window.localStorage.getItem(LEGACY_STORAGE_KEY);
    if (rawLegacy !== null) {
      const parsed: unknown = JSON.parse(rawLegacy);
      if (Array.isArray(parsed)) {
        const facultyIds = parsed.filter(
          (item): item is string => typeof item === 'string',
        );
        return { includeCommon: true, facultyIds };
      }
    }
    return null;
  } catch {
    return null;
  }
}

export function saveStoredScope(scope: ScopeSelection): void {
  try {
    window.localStorage.setItem(SCOPE_STORAGE_KEY, JSON.stringify(scope));
  } catch {
    // Ignore private-mode storage failures gracefully.
  }
}

export function resolveInitialScopeSelection(
  faculties: FacultyItem[],
  stored: ScopeSelection | null,
): ScopeSelection {
  const validIds = new Set(faculties.map((f) => f.id));
  if (stored !== null) {
    return {
      includeCommon: stored.includeCommon,
      facultyIds: stored.facultyIds.filter((id) => validIds.has(id)),
    };
  }
  return { includeCommon: true, facultyIds: [] };
}
