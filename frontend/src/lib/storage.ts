import type { FacultyItem } from './api/types';

const STORAGE_KEY = 'sgu_notice_selected_faculties_v1';

/**
 * null  => user has not saved a preference yet (first visit -> default CNTT + common)
 * []    => user explicitly unchecked all faculties (common-only)
 * [...] => user explicitly selected one or more faculties (common + selected)
 */
export function loadStoredFacultyIds(): string[] | null {
  try {
    const raw = window.localStorage.getItem(STORAGE_KEY);
    if (raw === null) return null;
    const parsed: unknown = JSON.parse(raw);
    if (!Array.isArray(parsed)) return null;
    return parsed.filter((item): item is string => typeof item === 'string');
  } catch {
    return null;
  }
}

export function saveStoredFacultyIds(ids: string[]): void {
  try {
    window.localStorage.setItem(STORAGE_KEY, JSON.stringify(ids));
  } catch {
    // Ignore private-mode storage failures gracefully.
  }
}

export function findDefaultFaculty(
  faculties: FacultyItem[],
  defaultFacultyKey: string,
): FacultyItem | undefined {
  const target = defaultFacultyKey.toLowerCase();
  const exact = faculties.find((f) => f.key.toLowerCase() === target);
  if (exact) return exact;
  if (target.includes('cntt')) {
    return faculties.find((f) => {
      const k = f.key.toLowerCase();
      return k === 'cntt' || k.endsWith('-cntt');
    });
  }
  return undefined;
}

export function resolveInitialFacultySelection(
  faculties: FacultyItem[],
  defaultFacultyKey: string,
  stored: string[] | null,
): string[] {
  const validIds = new Set(faculties.map((f) => f.id));
  if (stored !== null) {
    return stored.filter((id) => validIds.has(id));
  }
  const preferred = findDefaultFaculty(faculties, defaultFacultyKey);
  return preferred ? [preferred.id] : [];
}
