"use client";

import { useEffect, useId, useRef, useState, type FormEvent } from "react";
import { createPortal } from "react-dom";
import { X } from "lucide-react";
import { useCompanies } from "@/hook/useCompanies";
import type { CompanySuggestion } from "@/type/company";

export function TaxCodeCompanyModal({ onSelect, onClose }: {
  onSelect: (company: CompanySuggestion) => void;
  onClose: () => void;
}) {
  const dialogRef = useRef<HTMLDialogElement>(null);
  const requestRef = useRef<AbortController | null>(null);
  const inputRef = useRef<HTMLInputElement>(null);
  const titleId = useId();
  const inputId = useId();
  const errorId = useId();
  const { lookupTaxCode } = useCompanies();
  const [taxCode, setTaxCode] = useState("");
  const [result, setResult] = useState<CompanySuggestion | null>(null);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    const dialog = dialogRef.current;
    if (!dialog) return;
    dialog.showModal();
    inputRef.current?.focus();
    return () => {
      requestRef.current?.abort();
      if (dialog.open) dialog.close();
    };
  }, []);

  async function search(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    event.stopPropagation();
    requestRef.current?.abort();
    setResult(null);
    setError(null);
    const normalized = taxCode.trim();
    if (!/^(?:[0-9]{10}|[0-9]{13}|[0-9]{10}-[0-9]{3})$/.test(normalized)) {
      setError("Mã số thuế phải gồm 10 số hoặc 13 số (có thể có dấu - trước 3 số cuối).");
      inputRef.current?.focus();
      return;
    }
    const controller = new AbortController();
    requestRef.current = controller;
    setLoading(true);
    try {
      const company = await lookupTaxCode(normalized, controller.signal);
      if (!controller.signal.aborted) setResult(company);
    } catch (cause) {
      if (!controller.signal.aborted) setError(cause instanceof Error && cause.message === "SESSION_EXPIRED"
        ? "Phiên đăng nhập đã hết hạn. Vui lòng đăng nhập lại."
        : cause instanceof Error ? cause.message : "Chưa thể tra cứu công ty. Vui lòng thử lại.");
    } finally {
      if (!controller.signal.aborted) setLoading(false);
    }
  }

  return createPortal(
    <dialog ref={dialogRef} aria-labelledby={titleId}
      onCancel={(event) => { event.preventDefault(); event.stopPropagation(); onClose(); }}
      className="m-auto max-h-[calc(100dvh-2rem)] w-[calc(100%-2rem)] max-w-lg overflow-y-auto rounded-2xl border-0 bg-white p-0 text-[#0F172A] shadow-2xl backdrop:bg-slate-950/60">
      <form onSubmit={search}>
        <header className="flex items-start justify-between gap-3 border-b border-[#E2E8F0] p-5">
          <div>
            <h2 id={titleId} className="text-lg font-bold">Tìm công ty bằng mã số thuế</h2>
            <p className="mt-1 text-sm text-[#64748B]">Tra cứu doanh nghiệp tại Việt Nam.</p>
          </div>
          <button type="button" onClick={onClose} aria-label="Đóng tra cứu mã số thuế"
            className="flex size-10 shrink-0 items-center justify-center rounded-lg hover:bg-slate-100 focus-visible:outline-2 focus-visible:outline-blue-600">
            <X size={18} aria-hidden="true" />
          </button>
        </header>
        <div className="space-y-4 p-5">
          <div>
            <label htmlFor={inputId} className="text-sm font-semibold">Mã số thuế công ty</label>
            <div className="mt-2 flex flex-col gap-2 sm:flex-row">
              <input ref={inputRef} id={inputId} inputMode="numeric" autoComplete="off" maxLength={14}
                value={taxCode} placeholder="Ví dụ: 0104128565" aria-invalid={!!error}
                aria-describedby={error ? errorId : undefined}
                onChange={(event) => {
                  requestRef.current?.abort();
                  setTaxCode(event.target.value);
                  setResult(null);
                  setError(null);
                  setLoading(false);
                }}
                className="h-11 min-w-0 flex-1 rounded-lg border border-[#CBD5E1] px-3 text-sm outline-none focus:border-blue-600 focus:ring-4 focus:ring-blue-100" />
              <button type="submit" disabled={loading || !taxCode.trim()}
                className="min-h-11 rounded-lg bg-blue-600 px-4 text-sm font-semibold text-white hover:bg-blue-700 disabled:opacity-50 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-blue-600">
                {loading ? "Đang tra cứu…" : "Tra cứu"}
              </button>
            </div>
          </div>
          <div aria-live="polite" aria-busy={loading}>
            {loading && <p className="text-sm text-[#64748B]">Đang tìm thông tin công ty…</p>}
            {error && <p id={errorId} role="alert" className="rounded-lg border border-red-200 bg-red-50 p-3 text-sm text-red-700">{error}</p>}
            {result && <section className="space-y-3 rounded-xl border border-blue-200 bg-blue-50 p-4">
              <p className="text-xs font-semibold text-blue-700">Kết quả tra cứu</p>
              <h3 className="break-words text-sm font-bold">{result.name}</h3>
              <p className="text-sm text-[#475569]">Mã số thuế: {result.taxCode}</p>
              <p className="text-xs text-[#64748B]">Chọn đúng công ty bạn muốn thêm vào kinh nghiệm.</p>
              <button type="button" onClick={() => onSelect(result)}
                className="min-h-11 rounded-lg bg-blue-600 px-4 text-sm font-semibold text-white hover:bg-blue-700 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-blue-600">Chọn công ty</button>
            </section>}
          </div>
        </div>
        <footer className="flex justify-end border-t border-[#E2E8F0] p-4">
          <button type="button" onClick={onClose} className="min-h-11 rounded-lg border border-[#CBD5E1] px-4 text-sm font-semibold hover:bg-slate-50 focus-visible:outline-2 focus-visible:outline-blue-600">Hủy</button>
        </footer>
      </form>
    </dialog>, document.body,
  );
}
