"use client";

import { Building2, LoaderCircle, Search } from "lucide-react";
import { CompanyLogo } from "@/components/common/CompanyLogo";
import type { CompanySummary } from "@/type/admin-company";

export const companyInput = "h-10 w-full rounded-xl border border-slate-300 bg-white px-3 text-sm text-slate-900 outline-none focus:border-blue-600 focus:ring-2 focus:ring-blue-100";
export const companyButton = "inline-flex items-center justify-center gap-2 rounded-xl border border-slate-200 bg-white px-4 py-2.5 text-sm font-semibold text-slate-700 transition hover:bg-slate-50 disabled:cursor-not-allowed disabled:opacity-50";
export const companyPrimary = "inline-flex items-center justify-center gap-2 rounded-xl bg-blue-600 px-4 py-2.5 text-sm font-semibold text-white transition hover:bg-blue-700 disabled:cursor-not-allowed disabled:opacity-50";

export function CompanyAvatar({ company, version = 0, small = false }: {
  company: Pick<CompanySummary, "id" | "name" | "hasLogo">; version?: number; small?: boolean;
}) {
  const size = small ? "size-9" : "size-12";
  return company.hasLogo ? (
    <CompanyLogo key={`${company.id}:${version}`} companyId={company.id} companyName={company.name} className={size} />
  ) : (
    <span className={`flex shrink-0 items-center justify-center rounded-xl border border-slate-200 bg-slate-50 text-slate-400 ${size}`}>
      <Building2 size={small ? 17 : 22} aria-hidden="true" />
    </span>
  );
}

export function CompanySearch({ value, onChange, label, placeholder }: {
  value: string; onChange: (value: string) => void; label: string; placeholder: string;
}) {
  return <label className="relative block min-w-0 flex-1">
    <span className="sr-only">{label}</span>
    <Search size={16} className="pointer-events-none absolute left-3.5 top-3 text-slate-400" aria-hidden="true" />
    <input type="search" value={value} onChange={(e) => onChange(e.target.value)} placeholder={placeholder}
      className={`${companyInput} pl-10`} />
  </label>;
}

export function CompanyLoading() {
  return <div role="status" className="flex items-center justify-center gap-2 py-12 text-sm text-slate-500">
    <LoaderCircle size={20} className="animate-spin text-blue-600" aria-hidden="true" /> Đang tải…
  </div>;
}

export function CompanyError({ message }: { message: string }) {
  return <p role="alert" className="rounded-xl border border-red-200 bg-red-50 p-4 text-sm text-red-700">{message}</p>;
}
