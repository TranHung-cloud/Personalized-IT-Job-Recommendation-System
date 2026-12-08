"use client";

import { useCallback, useEffect, useMemo, useRef, useState } from "react";
import { useRouter } from "next/navigation";
import {
  BriefcaseBusiness,
  Clock3,
  LoaderCircle,
  MapPin,
  Search,
  SlidersHorizontal,
  Wallet,
  X,
} from "lucide-react";
import { CompanyLogo } from "@/components/common/CompanyLogo";
import { PaginationCard } from "@/components/common/PaginationCard";
import { JobDetailModal } from "@/components/match/JobDetailModal";
import {
  JobFilterModal,
  JOB_FILTER_LABELS,
  type JobFilterKey,
} from "@/components/jobs/JobFilterModal";
import {
  useJobs,
  type JobFilterOptions,
  type JobFilters,
} from "@/hook/useJobs";
import { useMatch } from "@/hook/useMatch";
import type { JobPageView, PageResponse } from "@/type/job";
import type { JobDetailView } from "@/type/match";
import type { ProfileOption } from "@/type/profile";

const PAGE_SIZE = 10;
const INITIAL_FILTERS: JobFilters = {
  search: "",
  locationIds: [],
  skillIds: [],
  positionIds: [],
  workModeIds: [],
};

const FILTER_OPTIONS_BY_KEY: Record<JobFilterKey, keyof JobFilterOptions> = {
  locationIds: "locations",
  skillIds: "skills",
  positionIds: "positions",
  workModeIds: "workModes",
};

function formatList(values: string[] | null | undefined) {
  return (
    values
      ?.map((value) => value.trim())
      .filter(Boolean)
      .join(", ") ?? ""
  );
}

function JobCard({
  job,
  onDetails,
}: {
  job: JobPageView;
  onDetails: (jobId: string) => void;
}) {
  const metadata = [
    { label: "Mức lương", value: job.salary, icon: Wallet },
    {
      label: "Kinh nghiệm",
      value: job.experience?.trim() || "Không yêu cầu",
      icon: Clock3,
    },
    { label: "Địa điểm", value: formatList(job.location), icon: MapPin },
  ].filter((item) => item.value?.trim());

  return (
    <article className="rounded-2xl border border-[#E2E8F0] bg-white p-4 shadow-sm transition hover:border-blue-200 hover:shadow-md sm:p-5">
      <div className="flex items-start gap-3 sm:gap-4">
        <CompanyLogo
          companyId={job.companyId}
          companyName={job.companyName}
          className="size-12 sm:size-14"
        />
        <div className="min-w-0 flex-1">
          <h2 className="text-base font-bold leading-snug text-[#0F172A] sm:text-lg">
            {job.title || "Vị trí chưa cập nhật"}
          </h2>
          <p className="mt-1 truncate text-sm font-medium text-[#475569]">
            {job.companyName || "Nhà tuyển dụng"}
          </p>

          {metadata.length > 0 && (
            <ul className="mt-3 flex flex-wrap gap-x-4 gap-y-2 text-sm text-[#64748B]">
              {metadata.map(({ label, value, icon: Icon }) => (
                <li
                  key={label}
                  className="inline-flex min-w-0 items-center gap-1.5"
                >
                  <Icon
                    size={15}
                    aria-hidden="true"
                    className="shrink-0 text-[#94A3B8]"
                  />
                  <span className="truncate">{value}</span>
                </li>
              ))}
            </ul>
          )}

          {job.skills.length > 0 && (
            <ul className="mt-3 flex flex-wrap gap-2" aria-label="Kỹ năng">
              {job.skills.map((skill) => (
                <li
                  key={skill}
                  className="rounded-full border border-[#E2E8F0] bg-[#F8FAFC] px-2.5 py-1 text-xs font-medium text-[#475569]"
                >
                  {skill}
                </li>
              ))}
            </ul>
          )}
        </div>

        <button
          type="button"
          onClick={() => onDetails(job.jobId)}
          className="hidden min-h-10 shrink-0 items-center gap-1 rounded-lg px-3 text-sm font-semibold text-[#2563EB] transition hover:bg-blue-50 focus-visible:outline-2 focus-visible:outline-[#2563EB] sm:inline-flex"
        >
          Xem chi tiết
        </button>
      </div>
      <button
        type="button"
        onClick={() => onDetails(job.jobId)}
        className="mt-4 inline-flex min-h-10 w-full items-center justify-center gap-2 rounded-lg border border-[#BFDBFE] bg-blue-50 px-4 text-sm font-semibold text-[#1D4ED8] transition hover:bg-blue-100 focus-visible:outline-2 focus-visible:outline-[#2563EB] sm:hidden"
      >
        Xem chi tiết
      </button>
    </article>
  );
}

function JobLoadingCard() {
  return (
    <div
      className="animate-pulse rounded-2xl border border-[#E2E8F0] bg-white p-5"
      aria-hidden="true"
    >
      <div className="flex gap-4">
        <div className="size-14 rounded-xl bg-slate-100" />
        <div className="flex-1 space-y-3 pt-1">
          <div className="h-4 w-2/5 rounded bg-slate-100" />
          <div className="h-3 w-1/4 rounded bg-slate-100" />
          <div className="h-3 w-3/5 rounded bg-slate-100" />
        </div>
      </div>
    </div>
  );
}

export default function JobsPage() {
  const router = useRouter();
  const { getJobs, getFilterOptions } = useJobs();
  const { getJobDetail } = useMatch();
  const [jobs, setJobs] = useState<JobPageView[]>([]);
  const [options, setOptions] = useState({
    locations: [],
    skills: [],
    positions: [],
    workModes: [],
  } as {
    locations: ProfileOption[];
    skills: ProfileOption[];
    positions: ProfileOption[];
    workModes: ProfileOption[];
  });
  const [filters, setFilters] = useState<JobFilters>(INITIAL_FILTERS);
  const [search, setSearch] = useState("");
  const [debouncedSearch, setDebouncedSearch] = useState("");
  const [currentPage, setCurrentPage] = useState(0);
  const [totalPages, setTotalPages] = useState(0);
  const [totalElements, setTotalElements] = useState(0);
  const [loading, setLoading] = useState(true);
  const [optionsLoading, setOptionsLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [filterError, setFilterError] = useState<string | null>(null);
  const [retryKey, setRetryKey] = useState(0);
  const [activeFilter, setActiveFilter] = useState<JobFilterKey | null>(null);
  const [selectedJobId, setSelectedJobId] = useState<string | null>(null);
  const [jobDetail, setJobDetail] = useState<JobDetailView | null>(null);
  const [jobDetailLoading, setJobDetailLoading] = useState(false);
  const [jobDetailError, setJobDetailError] = useState<string | null>(null);
  const detailRequestId = useRef(0);

  const endSession = useCallback(() => {
    window.localStorage.removeItem("isAuthenticated");
    window.localStorage.removeItem("accessToken");
    window.localStorage.removeItem("accountRole");
    window.localStorage.removeItem("accountEmail");
    router.replace("/login");
  }, [router]);

  useEffect(() => {
    const token = window.localStorage.getItem("isAuthenticated");
    if (!token) {
      endSession();
      return;
    }

    let cancelled = false;
    setOptionsLoading(true);
    getFilterOptions(token)
      .then((result) => {
        if (!cancelled) {
          setOptions(result);
          setFilterError(null);
        }
      })
      .catch((cause: unknown) => {
        if (cancelled) return;
        if (cause instanceof Error && cause.message === "SESSION_EXPIRED") {
          endSession();
          return;
        }
        setFilterError(
          cause instanceof Error ? cause.message : "Không thể tải bộ lọc.",
        );
      })
      .finally(() => {
        if (!cancelled) setOptionsLoading(false);
      });

    return () => {
      cancelled = true;
    };
  }, [endSession, getFilterOptions, retryKey]);

  useEffect(() => {
    const timeoutId = window.setTimeout(() => {
      setDebouncedSearch(search.trim());
      setCurrentPage(0);
    }, 350);
    return () => window.clearTimeout(timeoutId);
  }, [search]);

  useEffect(() => {
    const token = window.localStorage.getItem("isAuthenticated");
    if (!token) {
      endSession();
      return;
    }

    let cancelled = false;
    setLoading(true);
    setError(null);
    const requestFilters = { ...filters, search: debouncedSearch };

    getJobs(token, requestFilters, currentPage, PAGE_SIZE)
      .then((response: PageResponse<JobPageView>) => {
        if (cancelled) return;
        setJobs(response.content);
        setCurrentPage(response.number);
        setTotalPages(response.totalPages);
        setTotalElements(response.totalElements);
      })
      .catch((cause: unknown) => {
        if (cancelled) return;
        if (cause instanceof Error && cause.message === "SESSION_EXPIRED") {
          endSession();
          return;
        }
        setError(
          cause instanceof Error
            ? cause.message
            : "Không thể tải danh sách việc làm.",
        );
      })
      .finally(() => {
        if (!cancelled) setLoading(false);
      });

    return () => {
      cancelled = true;
    };
  }, [currentPage, debouncedSearch, endSession, filters, getJobs, retryKey]);

  const loadJobDetail = useCallback(
    async (jobId: string) => {
      const requestId = ++detailRequestId.current;
      const token = window.localStorage.getItem("isAuthenticated");
      if (!token) {
        endSession();
        return;
      }

      setSelectedJobId(jobId);
      setJobDetail(null);
      setJobDetailError(null);
      setJobDetailLoading(true);
      try {
        const result = await getJobDetail(token, jobId);
        if (requestId === detailRequestId.current) setJobDetail(result);
      } catch (cause: unknown) {
        if (requestId !== detailRequestId.current) return;
        if (cause instanceof Error && cause.message === "SESSION_EXPIRED") {
          endSession();
          return;
        }
        setJobDetailError(
          cause instanceof Error
            ? cause.message
            : "Không thể tải thông tin công việc.",
        );
      } finally {
        if (requestId === detailRequestId.current) setJobDetailLoading(false);
      }
    },
    [endSession, getJobDetail],
  );

  const closeJobDetail = useCallback(() => {
    detailRequestId.current += 1;
    setSelectedJobId(null);
    setJobDetail(null);
    setJobDetailError(null);
    setJobDetailLoading(false);
  }, []);

  const applyFilter = useCallback((key: JobFilterKey, ids: string[]) => {
    setFilters((current) => ({ ...current, [key]: ids }));
    setCurrentPage(0);
    setActiveFilter(null);
  }, []);

  const resetFilters = useCallback(() => {
    setFilters(INITIAL_FILTERS);
    setSearch("");
    setDebouncedSearch("");
    setCurrentPage(0);
  }, []);

  const activeFilterCount =
    filters.locationIds.length +
    filters.skillIds.length +
    filters.positionIds.length +
    filters.workModeIds.length;
  const activeFilterOptions = activeFilter
    ? options[FILTER_OPTIONS_BY_KEY[activeFilter]]
    : [];
  const activeFilterIds = activeFilter ? filters[activeFilter] : [];
  const selectedLabels = useMemo(() => {
    const selected: { key: JobFilterKey; id: string; name: string }[] = [];
    (Object.keys(FILTER_OPTIONS_BY_KEY) as JobFilterKey[]).forEach((key) => {
      filters[key].forEach((id) => {
        const option = options[FILTER_OPTIONS_BY_KEY[key]].find(
          (item) => item.id === id,
        );
        if (option) selected.push({ key, id, name: option.name });
      });
    });
    return selected;
  }, [filters, options]);

  return (
    <div className="mx-auto max-w-7xl space-y-5">
      <header className="rounded-2xl border border-[#E2E8F0] bg-white p-5 sm:p-6">
        <div className="flex items-start gap-3">
          <div className="grid size-11 shrink-0 place-items-center rounded-xl bg-blue-50 text-[#2563EB]">
            <BriefcaseBusiness size={22} aria-hidden="true" />
          </div>
          <div>
            <p className="text-xs font-semibold uppercase tracking-[0.12em] text-[#2563EB]">
              Khám phá cơ hội
            </p>
            <h1 className="mt-1 text-2xl font-bold tracking-tight text-[#0F172A]">
              Việc làm
            </h1>
            <p className="mt-1 text-sm text-[#64748B]">
              Tìm công việc phù hợp với kỹ năng và định hướng của bạn.
            </p>
          </div>
        </div>

        <form
          className="mt-5"
          role="search"
          onSubmit={(event) => {
            event.preventDefault();
            setDebouncedSearch(search.trim());
            setCurrentPage(0);
          }}
        >
          <label className="relative block min-w-0">
            <span className="sr-only">
              Tìm theo vị trí, công ty hoặc kỹ năng
            </span>
            <Search
              size={18}
              aria-hidden="true"
              className="pointer-events-none absolute left-3 top-1/2 -translate-y-1/2 text-[#94A3B8]"
            />
            <input
              type="search"
              value={search}
              onChange={(event) => setSearch(event.target.value)}
              placeholder="Tên vị trí, công ty hoặc kỹ năng..."
              className="h-12 w-full rounded-xl border border-[#CBD5E1] bg-white pl-10 pr-3 text-sm outline-none transition focus:border-[#2563EB] focus:ring-4 focus:ring-blue-100"
            />
          </label>
        </form>
      </header>

      <div className="grid items-start gap-5 lg:grid-cols-[250px_minmax(0,1fr)]">
        <aside className="sticky top-20 z-20 rounded-2xl border border-[#E2E8F0] bg-white p-4 shadow-sm sm:p-5">
          <div className="mb-4 flex items-center gap-2">
            <SlidersHorizontal
              size={17}
              aria-hidden="true"
              className="text-[#2563EB]"
            />
            <h2 className="font-bold text-[#0F172A]">Bộ lọc</h2>
          </div>
          <div className="grid grid-cols-2 gap-2 lg:grid-cols-1">
            {(Object.keys(FILTER_OPTIONS_BY_KEY) as JobFilterKey[]).map(
              (key) => {
                const count = filters[key].length;
                return (
                  <button
                    key={key}
                    type="button"
                    onClick={() => setActiveFilter(key)}
                    disabled={optionsLoading}
                    className="flex min-h-11 items-center justify-between gap-2 rounded-lg border border-[#E2E8F0] px-3 text-left text-sm font-medium text-[#334155] transition hover:border-blue-200 hover:bg-blue-50 disabled:opacity-50"
                  >
                    <span className="truncate">{JOB_FILTER_LABELS[key]}</span>
                    <span className="flex shrink-0 items-center gap-1.5 text-[#64748B]">
                      {count > 0 && (
                        <span className="grid size-5 place-items-center rounded-full bg-blue-100 text-xs font-bold text-[#1D4ED8]">
                          {count}
                        </span>
                      )}
                      <span aria-hidden="true">⌄</span>
                    </span>
                  </button>
                );
              },
            )}
          </div>
          {filterError && (
            <p role="alert" className="mt-3 text-xs leading-5 text-red-700">
              {filterError}
            </p>
          )}
          {(activeFilterCount > 0 || search) && (
            <button
              type="button"
              onClick={resetFilters}
              className="mt-4 inline-flex min-h-9 items-center gap-1.5 text-sm font-semibold text-[#2563EB] hover:text-[#1D4ED8]"
            >
              <X size={15} aria-hidden="true" /> Xóa bộ lọc
            </button>
          )}
        </aside>

        <section aria-labelledby="job-list-heading" className="min-w-0">
          <div className="mb-3 flex flex-wrap items-center justify-between gap-2 px-1">
            <h2
              id="job-list-heading"
              className="text-base font-bold text-[#0F172A]"
            >
              Việc làm{" "}
              <span className="ml-1 font-medium text-[#64748B]">
                {loading
                  ? "đang tải..."
                  : `${totalElements.toLocaleString("vi-VN")} kết quả`}
              </span>
            </h2>
          </div>

          {selectedLabels.length > 0 && (
            <ul
              className="mb-4 flex flex-wrap gap-2"
              aria-label="Bộ lọc đang áp dụng"
            >
              {selectedLabels.map(({ key, id, name }) => (
                <li key={`${key}:${id}`}>
                  <button
                    type="button"
                    onClick={() =>
                      setFilters((current) => ({
                        ...current,
                        [key]: current[key].filter((value) => value !== id),
                      }))
                    }
                    className="inline-flex min-h-8 items-center gap-1 rounded-full border border-blue-200 bg-blue-50 pl-3 pr-2 text-xs font-medium text-[#1D4ED8] hover:bg-blue-100"
                    aria-label={`Bỏ lọc ${JOB_FILTER_LABELS[key]}: ${name}`}
                  >
                    {name}
                    <X size={13} aria-hidden="true" />
                  </button>
                </li>
              ))}
            </ul>
          )}

          {error ? (
            <div
              role="alert"
              className="grid min-h-56 place-items-center rounded-2xl border border-red-200 bg-white p-6 text-center"
            >
              <div>
                <p className="font-semibold text-[#0F172A]">
                  Không thể tải danh sách việc làm
                </p>
                <p className="mt-1 max-w-md text-sm text-[#64748B]">{error}</p>
                <button
                  type="button"
                  onClick={() => setRetryKey((key) => key + 1)}
                  className="mt-4 min-h-10 rounded-lg bg-[#2563EB] px-4 text-sm font-semibold text-white hover:bg-[#1D4ED8]"
                >
                  Thử lại
                </button>
              </div>
            </div>
          ) : loading ? (
            <div
              className="space-y-3"
              role="status"
              aria-label="Đang tải việc làm"
            >
              <JobLoadingCard />
              <JobLoadingCard />
              <JobLoadingCard />
              <span className="sr-only">
                <LoaderCircle className="animate-spin" /> Đang tải việc làm...
              </span>
            </div>
          ) : jobs.length ? (
            <div className="space-y-3">
              {jobs.map((job) => (
                <JobCard key={job.jobId} job={job} onDetails={loadJobDetail} />
              ))}
              <PaginationCard
                currentPage={currentPage}
                totalPages={totalPages}
                onPageChange={setCurrentPage}
              />
            </div>
          ) : (
            <div className="grid min-h-64 place-items-center rounded-2xl border border-dashed border-[#CBD5E1] bg-white px-6 py-10 text-center">
              <div className="max-w-sm">
                <BriefcaseBusiness
                  size={34}
                  aria-hidden="true"
                  className="mx-auto text-[#94A3B8]"
                />
                <h3 className="mt-4 font-bold text-[#0F172A]">
                  Không tìm thấy việc làm phù hợp
                </h3>
                <p className="mt-1 text-sm leading-6 text-[#64748B]">
                  Thử đổi từ khóa hoặc xóa bớt bộ lọc để xem thêm cơ hội.
                </p>
                <button
                  type="button"
                  onClick={resetFilters}
                  className="mt-4 min-h-10 rounded-lg border border-[#CBD5E1] px-4 text-sm font-semibold text-[#334155] hover:bg-[#F8FAFC]"
                >
                  Xóa bộ lọc
                </button>
              </div>
            </div>
          )}
        </section>
      </div>

      {activeFilter && (
        <JobFilterModal
          key={activeFilter}
          filterKey={activeFilter}
          options={activeFilterOptions}
          selectedIds={activeFilterIds}
          onClose={() => setActiveFilter(null)}
          onApply={(ids) => applyFilter(activeFilter, ids)}
        />
      )}

      {selectedJobId && (
        <JobDetailModal
          job={jobDetail}
          loading={jobDetailLoading}
          error={jobDetailError}
          onClose={closeJobDetail}
          onRetry={() => void loadJobDetail(selectedJobId)}
        />
      )}
    </div>
  );
}
