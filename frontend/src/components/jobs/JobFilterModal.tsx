"use client";

import { useEffect, useMemo, useRef, useState } from "react";
import { Search, X } from "lucide-react";
import type { ProfileOption } from "@/type/profile";

export type JobFilterKey =
  | "locationIds"
  | "skillIds"
  | "positionIds"
  | "workModeIds";

const FILTER_LABELS: Record<JobFilterKey, string> = {
  locationIds: "Địa điểm",
  skillIds: "Kỹ năng",
  positionIds: "Vị trí",
  workModeIds: "Hình thức làm việc",
};

export function JobFilterModal({
  filterKey,
  options,
  selectedIds,
  onClose,
  onApply,
}: {
  filterKey: JobFilterKey;
  options: ProfileOption[];
  selectedIds: string[];
  onClose: () => void;
  onApply: (ids: string[]) => void;
}) {
  const [draftIds, setDraftIds] = useState(selectedIds);
  const [query, setQuery] = useState("");
  const closeRef = useRef<HTMLButtonElement>(null);
  const label = FILTER_LABELS[filterKey];
  const visibleOptions = useMemo(
    () =>
      options.filter((option) =>
        option.name.toLocaleLowerCase().includes(query.trim().toLocaleLowerCase()),
      ),
    [options, query],
  );

  useEffect(() => {
    const previousOverflow = document.body.style.overflow;
    document.body.style.overflow = "hidden";
    closeRef.current?.focus();

    function handleKeyDown(event: KeyboardEvent) {
      if (event.key === "Escape") onClose();
    }

    window.addEventListener("keydown", handleKeyDown);
    return () => {
      window.removeEventListener("keydown", handleKeyDown);
      document.body.style.overflow = previousOverflow;
    };
  }, [onClose]);

  function toggle(id: string) {
    setDraftIds((current) =>
      current.includes(id) ? current.filter((value) => value !== id) : [...current, id],
    );
  }

  return (
    <div
      className="fixed inset-0 z-[110] grid place-items-center bg-slate-950/45 p-4 sm:p-6"
      onMouseDown={(event) => {
        if (event.target === event.currentTarget) onClose();
      }}
    >
      <section
        role="dialog"
        aria-modal="true"
        aria-labelledby="job-filter-title"
        className="flex max-h-[min(680px,90dvh)] w-full max-w-lg flex-col overflow-hidden rounded-2xl bg-white shadow-xl"
      >
        <header className="flex items-center justify-between border-b border-[#E2E8F0] px-5 py-4 sm:px-6">
          <div>
            <p className="text-xs font-semibold uppercase tracking-[0.12em] text-[#2563EB]">
              Bộ lọc việc làm
            </p>
            <h2 id="job-filter-title" className="mt-1 text-lg font-bold text-[#0F172A]">
              Chọn {label.toLocaleLowerCase()}
            </h2>
          </div>
          <button
            ref={closeRef}
            type="button"
            onClick={onClose}
            aria-label="Đóng bộ lọc"
            className="grid size-10 place-items-center rounded-lg text-[#64748B] hover:bg-[#F1F5F9] focus-visible:outline-2 focus-visible:outline-[#2563EB]"
          >
            <X size={19} aria-hidden="true" />
          </button>
        </header>

        <div className="p-5 sm:px-6">
          <label className="relative block">
            <span className="sr-only">Tìm {label.toLocaleLowerCase()}</span>
            <Search
              size={17}
              aria-hidden="true"
              className="pointer-events-none absolute left-3 top-1/2 -translate-y-1/2 text-[#94A3B8]"
            />
            <input
              value={query}
              onChange={(event) => setQuery(event.target.value)}
              placeholder={`Tìm ${label.toLocaleLowerCase()}...`}
              className="h-11 w-full rounded-lg border border-[#CBD5E1] bg-white pl-10 pr-3 text-sm outline-none focus:border-[#2563EB] focus:ring-4 focus:ring-blue-100"
            />
          </label>
        </div>

        <div className="min-h-0 flex-1 overflow-y-auto px-5 pb-5 sm:px-6">
          {draftIds.length > 0 && (
            <div className="mb-4 flex flex-wrap gap-2" aria-label={`${label} đã chọn`}>
              {draftIds.map((id) => {
                const option = options.find((item) => item.id === id);
                if (!option) return null;
                return (
                  <button
                    key={id}
                    type="button"
                    onClick={() => toggle(id)}
                    className="inline-flex min-h-8 items-center gap-1 rounded-full border border-blue-200 bg-blue-50 pl-3 pr-2 text-sm text-[#1D4ED8] hover:bg-blue-100"
                    aria-label={`Bỏ ${option.name}`}
                  >
                    {option.name}
                    <X size={14} aria-hidden="true" />
                  </button>
                );
              })}
            </div>
          )}

          {visibleOptions.length ? (
            <ul className="space-y-1" aria-label={label}>
              {visibleOptions.map((option) => (
                <li key={option.id}>
                  <label className="flex min-h-11 cursor-pointer items-center gap-3 rounded-lg px-3 text-sm text-[#334155] transition hover:bg-[#F8FAFC]">
                    <input
                      type="checkbox"
                      checked={draftIds.includes(option.id)}
                      onChange={() => toggle(option.id)}
                      className="size-4 accent-[#2563EB]"
                    />
                    <span>{option.name}</span>
                  </label>
                </li>
              ))}
            </ul>
          ) : (
            <p className="rounded-xl bg-[#F8FAFC] px-4 py-8 text-center text-sm text-[#64748B]">
              {options.length ? "Không tìm thấy lựa chọn phù hợp." : "Chưa có lựa chọn."}
            </p>
          )}
        </div>

        <footer className="flex items-center justify-between gap-3 border-t border-[#E2E8F0] bg-white px-5 py-4 sm:px-6">
          <button
            type="button"
            onClick={() => setDraftIds([])}
            disabled={!draftIds.length}
            className="min-h-10 rounded-lg px-3 text-sm font-semibold text-[#475569] hover:bg-[#F1F5F9] disabled:cursor-not-allowed disabled:opacity-40"
          >
            Xóa lựa chọn
          </button>
          <div className="flex gap-2">
            <button
              type="button"
              onClick={onClose}
              className="min-h-10 rounded-lg border border-[#CBD5E1] px-4 text-sm font-semibold text-[#334155] hover:bg-[#F8FAFC]"
            >
              Hủy
            </button>
            <button
              type="button"
              onClick={() => onApply(draftIds)}
              className="min-h-10 rounded-lg bg-[#2563EB] px-4 text-sm font-semibold text-white hover:bg-[#1D4ED8]"
            >
              Áp dụng{draftIds.length ? ` (${draftIds.length})` : ""}
            </button>
          </div>
        </footer>
      </section>
    </div>
  );
}

export const JOB_FILTER_LABELS = FILTER_LABELS;
