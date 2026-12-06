"use client";

import { useEffect, useId, useRef, useState } from "react";
import { useCompanies } from "@/hook/useCompanies";
import { useDropdownPlacement } from "@/hook/useDropdownPlacement";
import type { CompanySuggestion } from "@/type/company";
import { TaxCodeCompanyModal } from "./TaxCodeCompanyModal";

export function CompanyPicker({ selected, onSelect, hasError }: {
  selected: CompanySuggestion;
  onSelect: (company: CompanySuggestion | null) => void;
  hasError: boolean;
}) {
  const inputId = useId();
  const listId = useId();
  const errorId = useId();
  const inputRef = useRef<HTMLInputElement>(null);
  const { searchCompanies } = useCompanies();
  const [query, setQuery] = useState<string | null>(null);
  const [isOpen, setIsOpen] = useState(false);
  const [taxModalOpen, setTaxModalOpen] = useState(false);
  const [suggestions, setSuggestions] = useState<CompanySuggestion[]>([]);
  const [searchError, setSearchError] = useState(false);
  const displayName = selected.taxCode ? `${selected.name} · MST: ${selected.taxCode}` : selected.name;
  const value = query ?? displayName;
  const { placement, maxHeight } = useDropdownPlacement(isOpen, inputRef, suggestions.length);

  useEffect(() => {
    const keyword = query?.trim();
    if (!isOpen || !keyword) return;
    const controller = new AbortController();
    const timeoutId = window.setTimeout(() => {
      void searchCompanies(keyword, controller.signal).then((items) => {
        if (!controller.signal.aborted) setSuggestions(items);
      }).catch(() => {
        if (!controller.signal.aborted) { setSuggestions([]); setSearchError(true); }
      });
    }, 300);
    return () => { window.clearTimeout(timeoutId); controller.abort(); };
  }, [isOpen, query, searchCompanies]);

  function choose(company: CompanySuggestion) {
    onSelect(company);
    setQuery(null);
    setSuggestions([]);
    setIsOpen(false);
    setTaxModalOpen(false);
  }

  return <div className="min-w-0 text-sm font-medium text-[#334155]">
    <label htmlFor={inputId}>Công ty</label>
    <div className="relative mt-1.5" onBlur={(event) => {
      if (!event.currentTarget.contains(event.relatedTarget)) setIsOpen(false);
    }}>
      <input ref={inputRef} id={inputId} type="search" role="combobox" aria-autocomplete="list"
        aria-expanded={isOpen && suggestions.length > 0} aria-controls={listId}
        aria-invalid={hasError} aria-describedby={hasError ? errorId : undefined}
        autoComplete="off" required value={value} title={value}
        onFocus={() => { if (query !== null) setIsOpen(true); }}
        onChange={(event) => {
          setQuery(event.target.value); setSuggestions([]); setSearchError(false); setIsOpen(true); onSelect(null);
        }}
        onKeyDown={(event) => {
          if (event.key === "Escape") { event.preventDefault(); event.stopPropagation(); setIsOpen(false); }
          if (event.key === "Enter") {
            event.preventDefault();
            if (isOpen && suggestions[0]) choose(suggestions[0]);
          }
        }}
        placeholder="Tìm công ty…"
        className={`h-11 w-full min-w-0 rounded-lg border bg-white px-3 text-sm text-[#0F172A] outline-none focus:ring-4 focus:ring-blue-100 ${hasError ? "border-red-500" : "border-[#CBD5E1] focus:border-blue-600"}`} />
      {isOpen && suggestions.length > 0 && <ul id={listId} role="listbox" aria-label="Công ty gợi ý"
        style={{ maxHeight: `${maxHeight}px` }}
        className={`absolute inset-x-0 z-30 overflow-y-auto rounded-xl border border-[#CBD5E1] bg-white p-1.5 shadow-lg ${placement === "above" ? "bottom-full mb-1" : "top-full mt-1"}`}>
        {suggestions.map((company, index) => <li key={`${company.id ?? company.domain ?? company.name}-${index}`} role="presentation">
          <button type="button" role="option" aria-selected={company.id ? company.id === selected.id : company.selectionToken === selected.selectionToken}
            title={company.name} onMouseDown={(event) => event.preventDefault()} onClick={() => choose(company)}
            className="block min-h-10 w-full min-w-0 rounded-lg px-3 py-2 text-left text-sm hover:bg-blue-50 focus-visible:bg-blue-50 focus-visible:outline-none">
            <span className="block truncate">{company.name}</span>
            {(company.taxCode || company.domain) && <span className="block truncate text-xs text-[#64748B]">{company.taxCode ? `MST: ${company.taxCode}` : company.domain}</span>}
          </button>
        </li>)}
      </ul>}
    </div>
    {searchError && <p role="status" className="mt-1 text-xs text-[#64748B]">Chưa thể tìm tên công ty. Bạn có thể thử lại hoặc tra cứu bằng mã số thuế.</p>}
    <button type="button" onClick={() => { setIsOpen(false); setTaxModalOpen(true); }}
      className="mt-1 min-h-9 rounded text-left text-xs font-medium text-blue-700 hover:underline focus-visible:outline-2 focus-visible:outline-blue-600">Không tìm thấy công ty?</button>
    {hasError && <p id={errorId} role="alert" className="text-xs text-red-600">Chọn công ty trong danh sách hoặc tra cứu bằng mã số thuế.</p>}
    {taxModalOpen && <TaxCodeCompanyModal onClose={() => setTaxModalOpen(false)} onSelect={choose} />}
  </div>;
}
