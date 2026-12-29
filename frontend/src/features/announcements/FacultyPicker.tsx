import { useEffect, useRef, useState } from 'react';
import { ChevronDownIcon, CloseIcon, FilterIcon } from '../../components/Icons';
import type { FacultyItem } from '../../lib/api/types';
import { findDefaultFaculty } from '../../lib/storage';

interface FacultyPickerProps {
  faculties: FacultyItem[];
  selectedIds: string[];
  defaultFacultyKey: string;
  onChange: (nextIds: string[]) => void;
}

export function FacultyPicker({
  faculties,
  selectedIds,
  defaultFacultyKey,
  onChange,
}: FacultyPickerProps) {
  const [open, setOpen] = useState(false);
  const wrapRef = useRef<HTMLDivElement>(null);

  useEffect(() => {
    if (!open) return;
    const onPointerDown = (event: MouseEvent) => {
      if (wrapRef.current && !wrapRef.current.contains(event.target as Node)) {
        setOpen(false);
      }
    };
    const onKeyDown = (event: KeyboardEvent) => {
      if (event.key === 'Escape') setOpen(false);
    };
    document.addEventListener('mousedown', onPointerDown);
    document.addEventListener('keydown', onKeyDown);
    return () => {
      document.removeEventListener('mousedown', onPointerDown);
      document.removeEventListener('keydown', onKeyDown);
    };
  }, [open]);

  const selectedSet = new Set(selectedIds);
  const selectedNames = faculties
    .filter((f) => selectedSet.has(f.id))
    .map((f) => f.name);

  const buttonSummary =
    selectedNames.length === 0
      ? 'Chỉ Toàn trường'
      : selectedNames.length === 1
        ? `Toàn trường + ${selectedNames[0]}`
        : `Toàn trường + ${selectedNames.length} khoa`;

  const toggleFaculty = (id: string) => {
    if (selectedSet.has(id)) {
      onChange(selectedIds.filter((item) => item !== id));
    } else {
      onChange([...selectedIds, id]);
    }
  };

  const defaultFaculty = findDefaultFaculty(faculties, defaultFacultyKey);

  return (
    <div className="faculty-picker-wrap" ref={wrapRef}>
      <button
        type="button"
        className="picker-trigger"
        aria-expanded={open}
        aria-controls="faculty-picker-panel"
        onClick={() => setOpen((prev) => !prev)}
      >
        <FilterIcon size={16} />
        <span>Chọn khoa: {buttonSummary}</span>
        {selectedNames.length > 0 && (
          <span className="picker-count" aria-hidden="true">
            {selectedNames.length}
          </span>
        )}
        <ChevronDownIcon size={16} />
      </button>

      {open && (
        <div
          id="faculty-picker-panel"
          role="region"
          aria-label="Chọn các khoa muốn theo dõi"
          className="picker-panel"
        >
          <div className="picker-panel-head">
            <h2 className="picker-panel-title">Phạm vi theo dõi</h2>
            <button
              type="button"
              className="btn-ghost"
              aria-label="Đóng bảng chọn khoa"
              onClick={() => setOpen(false)}
            >
              <CloseIcon size={16} />
            </button>
          </div>

          <div className="picker-always">
            <span>Toàn trường — luôn bật (Page trường, CTSV…)</span>
          </div>

          {faculties.length === 0 ? (
            <p className="picker-empty">
              Chưa có danh mục khoa nào được cấu hình. Hiện đang hiển thị thông
              báo toàn trường.
            </p>
          ) : (
            <ul className="picker-list">
              {faculties.map((faculty) => {
                const checked = selectedSet.has(faculty.id);
                return (
                  <li key={faculty.id}>
                    <label className="picker-option">
                      <input
                        type="checkbox"
                        checked={checked}
                        onChange={() => toggleFaculty(faculty.id)}
                      />
                      <span>{faculty.name}</span>
                    </label>
                  </li>
                );
              })}
            </ul>
          )}

          <div className="picker-actions">
            <button
              type="button"
              className="btn-ghost"
              onClick={() => onChange([])}
            >
              Chỉ Toàn trường
            </button>
            {defaultFaculty && (
              <button
                type="button"
                className="btn-ghost"
                onClick={() => onChange([defaultFaculty.id])}
              >
                Mặc định ({defaultFaculty.name})
              </button>
            )}
          </div>
        </div>
      )}
    </div>
  );
}
