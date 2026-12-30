import { useEffect, useRef, useState } from 'react';
import { ChevronDownIcon, CloseIcon, FilterIcon } from '../../components/Icons';
import type { FacultyItem } from '../../lib/api/types';
import type { ScopeSelection } from '../../lib/storage';

interface FacultyPickerProps {
  faculties: FacultyItem[];
  includeCommon: boolean;
  selectedIds: string[];
  onChange: (next: ScopeSelection) => void;
}

export function FacultyPicker({
  faculties,
  includeCommon,
  selectedIds,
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

  let buttonSummary: string;
  if (!includeCommon && selectedNames.length === 0) {
    buttonSummary = 'Chưa chọn phạm vi';
  } else if (includeCommon && selectedNames.length === 0) {
    buttonSummary = 'Toàn trường';
  } else if (includeCommon && selectedNames.length === 1) {
    buttonSummary = `Toàn trường + ${selectedNames[0]}`;
  } else if (includeCommon) {
    buttonSummary = `Toàn trường + ${selectedNames.length} kênh`;
  } else if (selectedNames.length === 1) {
    buttonSummary = selectedNames[0]!;
  } else {
    buttonSummary = `${selectedNames.length} kênh đã chọn`;
  }

  const activeCount = (includeCommon ? 1 : 0) + selectedNames.length;

  const toggleCommon = () => {
    onChange({
      includeCommon: !includeCommon,
      facultyIds: selectedIds,
    });
  };

  const toggleFaculty = (id: string) => {
    const nextIds = selectedSet.has(id)
      ? selectedIds.filter((item) => item !== id)
      : [...selectedIds, id];
    onChange({
      includeCommon,
      facultyIds: nextIds,
    });
  };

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
        <span>Chọn khoa / kênh: {buttonSummary}</span>
        {activeCount > 0 && (
          <span className="picker-count" aria-hidden="true">
            {activeCount}
          </span>
        )}
        <ChevronDownIcon size={16} />
      </button>

      {open && (
        <div
          id="faculty-picker-panel"
          role="region"
          aria-label="Chọn phạm vi khoa hoặc kênh muốn theo dõi"
          className="picker-panel"
        >
          <div className="picker-panel-head">
            <h2 className="picker-panel-title">Phạm vi theo dõi</h2>
            <button
              type="button"
              className="btn-ghost"
              aria-label="Đóng bảng chọn phạm vi"
              onClick={() => setOpen(false)}
            >
              <CloseIcon size={16} />
            </button>
          </div>

          <label
            className={`picker-option picker-option--common${includeCommon ? ' picker-option--active' : ''}`}
          >
            <input
              type="checkbox"
              checked={includeCommon}
              onChange={toggleCommon}
            />
            <span>Toàn trường (Page trường, CTSV…)</span>
          </label>

          {faculties.length === 0 ? (
            <p className="picker-empty">
              Chưa có danh mục khoa hoặc kênh riêng nào được cấu hình.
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
              onClick={() => onChange({ includeCommon: true, facultyIds: [] })}
            >
              Mặc định (Toàn trường)
            </button>
            {activeCount > 0 && (
              <button
                type="button"
                className="btn-ghost"
                onClick={() =>
                  onChange({ includeCommon: false, facultyIds: [] })
                }
              >
                Bỏ chọn tất cả
              </button>
            )}
          </div>
        </div>
      )}
    </div>
  );
}
