"use client";

import { useEffect, useRef, useState, type FormEvent } from "react";
import { ArrowLeft, ArrowRightLeft, Check, LoaderCircle, Pencil, X } from "lucide-react";
import { AdminJobDetailModal } from "@/components/admin/AdminJobDetailModal";
import { PaginationCard } from "@/components/common/PaginationCard";
import { companyButton, companyInput, companyPrimary, CompanyAvatar, CompanyError, CompanyLoading, CompanySearch } from "./AdminCompanyParts";
import { useCompanyRequest, useCompanyResource, useCompanySearch } from "@/hook/useAdminCompanies";
import type { AdminCompany, CompanyJob, CompanyMember, CompanyPage, CompanySummary } from "@/type/admin-company";

type Props = {
  companyId: string;
  initialCompare: boolean;
  onClose: () => void;
  onChanged: (message: string) => void;
  onSelectCompany: (id: string) => void;
};

export function AdminCompanyDialog({ companyId, initialCompare, onClose, onChanged, onSelectCompany }: Props) {
  const dialog = useRef<HTMLDialogElement>(null);
  const [mode, setMode] = useState<"detail" | "edit" | "merge">(initialCompare ? "merge" : "detail");
  const [version, setVersion] = useState(0);
  const [busy, setBusy] = useState(false);
  const [jobId, setJobId] = useState<string | null>(null);
  const { data: company, loading, error } = useCompanyResource<AdminCompany>(`/${companyId}`, version);

  useEffect(() => {
    const node = dialog.current;
    const previousFocus = document.activeElement as HTMLElement | null;
    const overflow = document.body.style.overflow;
    document.body.style.overflow = "hidden";
    node?.showModal();
    return () => {
      node?.close();
      document.body.style.overflow = overflow;
      previousFocus?.focus();
    };
  }, []);

  function close() {
    if (busy) return;
    if (jobId) { setJobId(null); return; }
    onClose();
  }

  return <dialog ref={dialog} aria-labelledby="company-dialog-title"
    onCancel={(event) => { event.preventDefault(); close(); }}
    onClick={(event) => { if (event.target === event.currentTarget) close(); }}
    className={`m-auto max-h-[92dvh] w-[calc(100%-2rem)] ${mode === "edit" ? "max-w-xl" : "max-w-6xl"} overflow-y-auto rounded-2xl border-0 bg-white p-0 text-slate-900 shadow-2xl backdrop:bg-slate-950/45`}>
    <header className="sticky top-0 z-10 flex items-center justify-between gap-3 border-b border-slate-200 bg-white px-5 py-4 sm:px-6">
      <h2 id="company-dialog-title" className="text-lg font-bold">
        {mode === "edit" ? "Sửa thông tin công ty" : mode === "merge" ? "Đối chiếu và gộp công ty" : "Chi tiết công ty"}
      </h2>
      <button type="button" disabled={busy} onClick={close} aria-label="Đóng chi tiết công ty"
        className="rounded-lg p-2 text-slate-500 hover:bg-slate-100 disabled:opacity-40"><X size={20} /></button>
    </header>
    <div className="p-5 sm:p-6">
      {loading ? <CompanyLoading /> : error ? <CompanyError message={error} /> : company && <>
        {mode === "detail" ? <>
          <div className="flex flex-wrap items-center justify-between gap-4">
            <div className="flex min-w-0 items-center gap-3">
              <CompanyAvatar company={company} version={version} />
              <div className="min-w-0">
                <h3 className="break-words text-xl font-bold">{company.name}</h3>
                <p className="mt-1 text-sm text-slate-500">{company.jobCount} việc làm · {company.userCount} người từng làm</p>
              </div>
            </div>
            <div className="flex flex-wrap gap-2">
              <button type="button" className={companyButton} onClick={() => setMode("edit")}><Pencil size={15} /> Sửa thông tin</button>
              <button type="button" className={companyButton} onClick={() => setMode("merge")}><ArrowRightLeft size={15} /> Gộp công ty</button>
            </div>
          </div>
          {company.similarCompanies.length > 0 && <section className="mt-6 rounded-xl border border-slate-200 bg-slate-50 p-4">
            <div className="flex flex-wrap items-center justify-between gap-2">
              <h3 className="text-sm font-semibold">Công ty tương tự ({company.similarCompanyCount})</h3>
              <button type="button" onClick={() => setMode("merge")} className="text-sm font-semibold text-blue-600 hover:underline">Đối chiếu để gộp</button>
            </div>
            <p className="mt-1 text-xs text-slate-500">Tên gần giống nhau; hãy kiểm tra thông tin trước khi gộp.</p>
            <div className="mt-3 flex flex-wrap gap-2">
              {company.similarCompanies.map((other) => <button key={other.id} type="button"
                onClick={() => onSelectCompany(other.id)} className="flex items-center gap-2 rounded-xl border border-slate-200 bg-white p-2 pr-3 text-left text-sm hover:border-blue-300">
                <CompanyAvatar company={other} small /><span>{other.name}</span>
              </button>)}
            </div>
          </section>}
          <div className="mt-6 grid gap-5 lg:grid-cols-2">
            <CompanyJobs companyId={company.id} count={company.jobCount} version={version} onSelectJob={setJobId} />
            <CompanyMembers companyId={company.id} count={company.userCount} version={version} />
          </div>
        </> : mode === "edit" ? <CompanyEdit company={company} setBusy={setBusy}
          onSaved={() => {
            onChanged("Đã cập nhật thông tin công ty.");
            setVersion((value) => value + 1);
            setMode("detail");
          }} /> : <CompanyMerge company={company} setBusy={setBusy} onCancel={() => setMode("detail")}
          onMerged={(target) => {
            onChanged(`Đã gộp ${company.name} vào ${target.name}.`);
            onSelectCompany(target.id);
          }} />}
      </>}
    </div>
    {jobId && <AdminJobDetailModal jobId={jobId} onClose={() => setJobId(null)} />}
  </dialog>;
}

function CompanyJobs({ companyId, count, version, onSelectJob }: {
  companyId: string; count: number; version: number; onSelectJob: (id: string) => void;
}) {
  const [search, setSearch] = useState("");
  const [page, setPage] = useState(0);
  const keyword = useCompanySearch(search);
  const { data, loading, error } = useCompanyResource<CompanyPage<CompanyJob>>(
    `/${companyId}/jobs?${new URLSearchParams({ search: keyword, page: String(page), size: "5" })}`, version,
  );
  return <section className="overflow-hidden rounded-xl border border-slate-200">
    <header className="space-y-3 border-b border-slate-200 p-4">
      <h3 className="font-semibold">Việc làm liên quan <span className="ml-1 text-sm font-normal text-slate-500">({count})</span></h3>
      <CompanySearch value={search} onChange={(value) => { setSearch(value); setPage(0); }} label="Tìm việc làm của công ty" placeholder="Tìm tiêu đề việc làm…" />
    </header>
    {loading ? <CompanyLoading /> : error ? <div className="p-4"><CompanyError message={error} /></div> : <>
      <ul className="divide-y divide-slate-100">
        {data?.content.map((job) => <li key={job.id} className="flex items-start justify-between gap-3 p-4">
          <div className="min-w-0"><p className="break-words text-sm font-semibold">{job.title || "Chưa có tiêu đề"}</p>
            <p className="mt-1 text-xs text-slate-500">{job.siteName || "Chưa có nguồn"}</p></div>
          <button type="button" onClick={() => onSelectJob(job.id)} className="shrink-0 text-xs font-semibold text-blue-600 hover:underline">Chi tiết</button>
        </li>)}
      </ul>
      {!data?.content.length && <p className="p-8 text-center text-sm text-slate-500">Không có việc làm phù hợp.</p>}
      {data && <PaginationCard currentPage={page} totalPages={data.totalPages} onPageChange={setPage} />}
    </>}
  </section>;
}

function CompanyMembers({ companyId, count, version }: { companyId: string; count: number; version: number }) {
  const [search, setSearch] = useState("");
  const [page, setPage] = useState(0);
  const keyword = useCompanySearch(search);
  const { data, loading, error } = useCompanyResource<CompanyPage<CompanyMember>>(
    `/${companyId}/members?${new URLSearchParams({ search: keyword, page: String(page), size: "5" })}`, version,
  );
  const month = (value: string) => `${value.slice(5, 7)}/${value.slice(0, 4)}`;
  return <section className="overflow-hidden rounded-xl border border-slate-200">
    <header className="space-y-3 border-b border-slate-200 p-4">
      <h3 className="font-semibold">Người từng làm <span className="ml-1 text-sm font-normal text-slate-500">({count})</span></h3>
      <CompanySearch value={search} onChange={(value) => { setSearch(value); setPage(0); }} label="Tìm người từng làm" placeholder="Tìm email người dùng…" />
    </header>
    {loading ? <CompanyLoading /> : error ? <div className="p-4"><CompanyError message={error} /></div> : <>
      <ul className="divide-y divide-slate-100">
        {data?.content.map((member) => <li key={member.id} className="p-4">
          <p className="break-all text-sm font-semibold">{member.email}</p>
          <ul className="mt-2 space-y-1.5">
            {member.experiences.map((experience, index) => <li key={`${experience.position}:${experience.startAt}:${index}`} className="text-xs leading-relaxed text-slate-500">
              {experience.position} · {month(experience.startAt)} – {experience.endAt ? month(experience.endAt) : "Hiện tại"}
            </li>)}
          </ul>
        </li>)}
      </ul>
      {!data?.content.length && <p className="p-8 text-center text-sm text-slate-500">Không có người dùng phù hợp.</p>}
      {data && <PaginationCard currentPage={page} totalPages={data.totalPages} onPageChange={setPage} />}
    </>}
  </section>;
}

function CompanyEdit({ company, setBusy, onSaved }: {
  company: AdminCompany; setBusy: (busy: boolean) => void; onSaved: () => void;
}) {
  const request = useCompanyRequest();
  const [name, setName] = useState(company.name);
  const [logo, setLogo] = useState<File | null>(null);
  const [preview, setPreview] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [saving, setSaving] = useState(false);
  useEffect(() => () => {
    if (preview) URL.revokeObjectURL(preview);
  }, [preview]);

  function chooseLogo(file: File | null) {
    setError(null);
    if (!file) return;
    if (!["image/png", "image/jpeg", "image/webp"].includes(file.type) || file.size === 0 || file.size > 5 * 1024 * 1024) {
      setError("Hãy chọn ảnh JPEG, PNG hoặc WebP có dung lượng tối đa 5 MB.");
      return;
    }
    setLogo(file);
    setPreview(URL.createObjectURL(file));
  }

  async function save(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (saving) return;
    setError(null);
    setSaving(true);
    setBusy(true);
    try {
      const body = new FormData();
      body.append("name", name.trim());
      if (logo) body.append("logo", logo);
      await request<void>(`/${company.id}`, { method: "PUT", body });
      onSaved();
    } catch (cause) { setError(cause instanceof Error ? cause.message : "Không thể lưu thông tin công ty."); }
    finally { setSaving(false); setBusy(false); }
  }

  return <form onSubmit={save} className="mx-auto max-w-xl space-y-6">
    <div className="flex items-center gap-4">
      {preview ? <span className="flex size-20 items-center justify-center overflow-hidden rounded-xl border border-slate-200">
        {/* eslint-disable-next-line @next/next/no-img-element */}
        <img src={preview} alt="Logo mới của công ty" className="size-full object-contain" />
      </span> : <CompanyAvatar company={company} />}
      <label className="block text-sm font-medium text-slate-700">Logo công ty
        <input type="file" accept="image/png,image/jpeg,image/webp" disabled={saving}
          onChange={(event) => chooseLogo(event.target.files?.[0] ?? null)}
          className="mt-2 block max-w-full text-xs text-slate-500 file:mr-3 file:rounded-lg file:border-0 file:bg-slate-100 file:px-3 file:py-2 file:font-semibold file:text-slate-700" />
        <span className="mt-2 block text-xs font-normal text-slate-500">JPEG, PNG hoặc WebP · Tối đa 5 MB</span>
      </label>
    </div>
    <label className="block text-sm font-semibold">Tên công ty
      <input autoFocus required maxLength={255} value={name} disabled={saving} onChange={(event) => setName(event.target.value)} className={`${companyInput} mt-2`} />
    </label>
    {error && <CompanyError message={error} />}
    <div className="flex justify-end gap-2 border-t border-slate-200 pt-4">
      <button type="submit" disabled={saving || !name.trim()} className={companyPrimary}>
        {saving && <LoaderCircle size={16} className="animate-spin" />} {saving ? "Đang lưu…" : "Lưu thay đổi"}
      </button>
    </div>
  </form>;
}

function CompanyMerge({ company, setBusy, onCancel, onMerged }: {
  company: AdminCompany; setBusy: (busy: boolean) => void; onCancel: () => void; onMerged: (target: CompanySummary) => void;
}) {
  const [search, setSearch] = useState("");
  const [page, setPage] = useState(0);
  const request = useCompanyRequest();
  const [target, setTarget] = useState<CompanySummary | null>(null);
  const [confirmed, setConfirmed] = useState(false);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const keyword = useCompanySearch(search);
  const { data, loading, error: searchError } = useCompanyResource<CompanyPage<AdminCompany>>(
    `?${new URLSearchParams({ search: keyword, excludeId: company.id, page: String(page), size: "5" })}`,
  );

  function choose(other: CompanySummary) { setTarget(other); setConfirmed(false); setError(null); }

  async function merge() {
    if (!target || !confirmed || saving) return;
    setError(null);
    setSaving(true);
    setBusy(true);
    try {
      await request<void>(`/${company.id}/merge`, {
        method: "POST", headers: { "Content-Type": "application/json" }, body: JSON.stringify({ targetId: target.id }),
      });
      onMerged(target);
    } catch (cause) { setError(cause instanceof Error ? cause.message : "Không thể gộp công ty."); }
    finally { setSaving(false); setBusy(false); }
  }

  function option(other: CompanySummary) {
    return <button key={other.id} type="button" disabled={saving} onClick={() => choose(other)}
      aria-pressed={target?.id === other.id}
      className={`flex w-full items-center gap-3 rounded-xl border p-3 text-left transition disabled:opacity-50 ${target?.id === other.id ? "border-blue-500 bg-blue-50" : "border-slate-200 hover:border-blue-300"}`}>
      <CompanyAvatar company={other} small />
      <span className="min-w-0 flex-1"><span className="block break-words text-sm font-semibold">{other.name}</span>
        <span className="mt-1 block text-xs text-slate-500">{other.jobCount} việc làm · {other.userCount} người từng làm</span></span>
      {target?.id === other.id && <Check size={18} className="shrink-0 text-blue-600" aria-hidden="true" />}
    </button>;
  }

  return <div className="space-y-5">
    <button type="button" disabled={saving} onClick={onCancel} className="inline-flex items-center gap-2 text-sm font-medium text-slate-500 hover:text-slate-900"><ArrowLeft size={16} /> Quay lại chi tiết</button>
    <div className="grid gap-5 lg:grid-cols-2">
      <section className="space-y-4">
        <h3 className="font-semibold">Chọn công ty giữ lại</h3>
        {company.similarCompanies.length > 0 && <div className="space-y-2">
          <p className="text-xs font-medium text-slate-500">Công ty có tên tương tự</p>
          {company.similarCompanies.map(option)}
        </div>}
        <CompanySearch value={search} onChange={(value) => { setSearch(value); setPage(0); }}
          label="Tìm công ty giữ lại" placeholder="Tìm công ty khác để gộp vào…" />
        {loading ? <CompanyLoading /> : searchError ? <CompanyError message={searchError} /> : <>
          <div className="space-y-2">{data?.content.map(option)}</div>
          {!data?.content.length && <p className="py-4 text-center text-sm text-slate-500">Không tìm thấy công ty phù hợp.</p>}
          {data && <PaginationCard currentPage={page} totalPages={data.totalPages} onPageChange={setPage} />}
        </>}
      </section>
      <section className="h-fit space-y-4 rounded-xl border border-slate-200 bg-slate-50 p-4 sm:p-5">
        <h3 className="font-semibold">Thông tin sau khi gộp</h3>
        <div className="flex items-center gap-3"><CompanyAvatar company={company} />
          <div className="min-w-0"><p className="text-xs text-slate-500">Công ty đang chọn</p><p className="break-words text-sm font-semibold">{company.name}</p></div></div>
        {target ? <>
          <p className="text-xs text-slate-500">Gộp vào</p>
          <div className="flex items-center gap-3"><CompanyAvatar company={target} />
            <p className="break-words text-sm font-semibold">{target.name}</p></div>
          <ul className="space-y-2 text-sm leading-relaxed text-slate-600">
            <li>Giữ tên và logo của <strong>{target.name}</strong>.</li>
            <li>Chuyển toàn bộ việc làm và kinh nghiệm làm việc sang công ty này.</li>
            <li>Mỗi người được tính một lần; các giai đoạn làm việc được giữ lại.</li>
          </ul>
          <label className="flex items-start gap-2.5 rounded-lg border border-amber-200 bg-amber-50 p-3 text-sm leading-relaxed text-amber-900">
            <input type="checkbox" checked={confirmed} disabled={saving} onChange={(event) => setConfirmed(event.target.checked)} className="mt-1 size-4 shrink-0 accent-blue-600" />
            <span>Tôi đã đối chiếu và xác nhận hai bản ghi là cùng một công ty. Bản ghi {company.name} sẽ được bỏ sau khi gộp.</span>
          </label>
        </> : <p className="py-6 text-sm text-slate-500">Chọn một công ty bên trái để xem thông tin trước khi gộp.</p>}
      </section>
    </div>
    {error && <CompanyError message={error} />}
    <footer className="flex justify-end gap-2 border-t border-slate-200 pt-4">
      <button type="button" disabled={saving} onClick={onCancel} className={companyButton}>Hủy</button>
      <button type="button" disabled={!target || !confirmed || saving} onClick={merge} className={companyPrimary}>
        {saving ? <LoaderCircle size={16} className="animate-spin" /> : <ArrowRightLeft size={16} />}
        {saving ? "Đang gộp…" : "Xác nhận gộp"}
      </button>
    </footer>
  </div>;
}
