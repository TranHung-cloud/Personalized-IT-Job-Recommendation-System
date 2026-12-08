"use client";

import { useState } from "react";
import { Building2, ChevronRight } from "lucide-react";
import { PaginationCard } from "@/components/common/PaginationCard";
import { Select } from "@/components/ui/select";
import { ToastNotice } from "@/components/ui/toast-notice";
import { AdminCompanyDialog } from "@/components/admin/AdminCompanyDialog";
import {
  CompanyAvatar,
  CompanyError,
  CompanyLoading,
  CompanySearch,
} from "@/components/admin/AdminCompanyParts";
import { useCompanyResource, useCompanySearch } from "@/hook/useAdminCompanies";
import type { AdminCompany, CompanyPage } from "@/type/admin-company";

export default function AdminCompaniesPage() {
  const [search, setSearch] = useState("");
  const [comparison, setComparison] = useState("all");
  const [page, setPage] = useState(0);
  const [version, setVersion] = useState(0);
  const [selected, setSelected] = useState<{
    id: string;
    compare: boolean;
  } | null>(null);
  const [notice, setNotice] = useState("");
  const keyword = useCompanySearch(search);
  const params = new URLSearchParams({
    search: keyword,
    comparison,
    page: String(page),
    size: "10",
  });
  const { data, loading, error } = useCompanyResource<
    CompanyPage<AdminCompany>
  >(`?${params}`, version);

  function changed(message: string) {
    setNotice(message);
    setVersion((value) => value + 1);
    setPage(0);
  }

  return (
    <div className="mx-auto max-w-7xl">
      <ToastNotice kind="success" message={notice} />
      <section className="overflow-hidden rounded-2xl border border-slate-200 bg-white shadow-sm">
        <header className="border-b border-slate-200 p-5 sm:p-6">
          <h1 className="text-xl font-bold tracking-tight text-slate-900 sm:text-2xl">
            Công ty
          </h1>
          <p className="mt-1 text-sm text-slate-500">
            Thông tin công ty, việc làm và những người từng làm việc tại đây.
          </p>
          <div className="mt-5 flex flex-col gap-3 sm:flex-row sm:items-center">
            <CompanySearch
              value={search}
              onChange={(value) => {
                setSearch(value);
                setPage(0);
              }}
              label="Tìm công ty"
              placeholder="Tìm tên công ty…"
            />
            <Select
              options={[
                { id: "all", name: "Tất cả công ty" },
                { id: "similar", name: "Có công ty tương tự" },
                { id: "none", name: "Không có công ty tương tự" },
              ]}
              selectedId={comparison}
              onChange={(value) => {
                setComparison(value);
                setPage(0);
              }}
              placeholder="Tất cả công ty"
              emptyMessage="Không có lựa chọn."
              ariaLabel="Lọc công ty tương tự"
              triggerClassName="min-w-[240px]"
            />
          </div>
        </header>
        {error && (
          <div className="p-5">
            <CompanyError message={error} />
          </div>
        )}
        <div className="overflow-x-auto">
          <table className="w-full text-left text-sm">
            <thead className="border-b border-slate-200 bg-slate-50 text-xs font-semibold uppercase tracking-wide text-slate-500">
              <tr>
                <th scope="col" className="px-5 py-4">
                  Công ty
                </th>
                <th
                  scope="col"
                  className="px-4 py-4 text-center whitespace-nowrap"
                >
                  Việc làm
                </th>
                <th
                  scope="col"
                  className="px-4 py-4 text-center whitespace-nowrap"
                >
                  Người từng làm
                </th>
                <th scope="col" className="px-5 py-4 whitespace-nowrap">
                  Công ty tương tự
                </th>
                <th scope="col" className="px-5 py-4 text-right">
                  Thao tác
                </th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-200">
              {loading ? (
                <tr>
                  <td colSpan={5}>
                    <CompanyLoading />
                  </td>
                </tr>
              ) : !data?.content.length ? (
                <tr>
                  <td colSpan={5} className="py-16 text-center text-slate-500">
                    <Building2
                      className="mx-auto mb-3 text-slate-300"
                      size={36}
                      aria-hidden="true"
                    />
                    {error
                      ? "Danh sách chưa tải được."
                      : "Không tìm thấy công ty phù hợp."}
                  </td>
                </tr>
              ) : (
                data.content.map((company) => {
                  const first = company.similarCompanies[0];
                  return (
                    <tr key={company.id} className="hover:bg-slate-50/60">
                      <td className="px-5 py-4">
                        <button
                          type="button"
                          onClick={() =>
                            setSelected({ id: company.id, compare: false })
                          }
                          className="flex max-w-sm items-center gap-3 text-left font-semibold text-slate-900 hover:text-blue-600"
                        >
                          <CompanyAvatar company={company} version={version} />
                          <span className="min-w-40 break-words">
                            {company.name}
                          </span>
                        </button>
                      </td>
                      <td className="px-4 py-4 text-center tabular-nums text-slate-700">
                        {company.jobCount.toLocaleString("vi-VN")}
                      </td>
                      <td className="px-4 py-4 text-center tabular-nums text-slate-700">
                        {company.userCount.toLocaleString("vi-VN")}
                      </td>
                      <td className="px-5 py-4">
                        {first ? (
                          <div className="min-w-44 max-w-xs">
                            <button
                              type="button"
                              onClick={() =>
                                setSelected({ id: first.id, compare: false })
                              }
                              className="flex items-center gap-2.5 text-left text-slate-700 hover:text-blue-600"
                            >
                              <CompanyAvatar
                                company={first}
                                small
                                version={version}
                              />
                              <span className="break-words">{first.name}</span>
                            </button>
                            {company.similarCompanyCount > 1 && (
                              <button
                                type="button"
                                onClick={() =>
                                  setSelected({ id: company.id, compare: true })
                                }
                                className="mt-2 text-xs font-medium text-blue-600 hover:underline"
                              >
                                +{company.similarCompanyCount - 1} công ty
                              </button>
                            )}
                          </div>
                        ) : (
                          <span
                            className="text-slate-400"
                            aria-label="Không có công ty tương tự"
                          >
                            —
                          </span>
                        )}
                      </td>
                      <td className="px-5 py-4 text-right">
                        <button
                          type="button"
                          onClick={() =>
                            setSelected({ id: company.id, compare: false })
                          }
                          className="inline-flex items-center gap-1 whitespace-nowrap font-semibold text-blue-600 hover:underline"
                        >
                          Chi tiết <ChevronRight size={15} aria-hidden="true" />
                        </button>
                      </td>
                    </tr>
                  );
                })
              )}
            </tbody>
          </table>
        </div>
        {!loading && data && (
          <footer className="flex flex-col items-center justify-between gap-2 border-t border-slate-200 px-5 sm:flex-row">
            <p className="py-4 text-xs text-slate-500">
              {data.totalElements === 0
                ? "0 công ty"
                : `Hiển thị ${page * 20 + 1}-${page * 20 + data.content.length} / ${data.totalElements.toLocaleString("vi-VN")} công ty`}
            </p>
            <PaginationCard
              currentPage={page}
              totalPages={data.totalPages}
              onPageChange={setPage}
            />
          </footer>
        )}
      </section>
      {selected && (
        <AdminCompanyDialog
          key={selected.id}
          companyId={selected.id}
          initialCompare={selected.compare}
          onClose={() => setSelected(null)}
          onChanged={changed}
          onSelectCompany={(id) => setSelected({ id, compare: false })}
        />
      )}
    </div>
  );
}
