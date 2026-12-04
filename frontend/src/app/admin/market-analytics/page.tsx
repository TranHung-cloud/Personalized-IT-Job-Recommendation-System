"use client";

import { useCallback, useEffect, useMemo, useState } from "react";
import { useRouter } from "next/navigation";
import {
  Bar,
  BarChart,
  CartesianGrid,
  Cell,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
} from "recharts";
import { AlertCircle, Check, ChevronDown, LoaderCircle, X } from "lucide-react";
import { authenticatedRequest } from "@/lib/authenticatedRequest";

type Range = "30d" | "90d" | "1y" | "2y" | "3y";
type Option = { id: string; name: string };
type PositionCount = { position: string; count: number };
type SalaryByPosition = {
  position: string;
  fresher: number | null;
  junior: number | null;
  middle: number | null;
  senior: number | null;
};
type SkillRate = {
  position: string;
  skill: string;
  jobCount: number;
  positionJobCount: number;
  percentage: number;
};
type LocationCount = { location: string; count: number };
type Analytics = {
  range: Range;
  topN: number;
  topPositions: PositionCount[];
  salaryByPosition: SalaryByPosition[];
  skills: string[];
  skillDistribution: SkillRate[];
  topLocations: LocationCount[];
};

const RANGES: { id: Range; label: string }[] = [
  { id: "30d", label: "30 ngày" },
  { id: "90d", label: "90 ngày" },
  { id: "1y", label: "1 năm" },
  { id: "2y", label: "2 năm" },
  { id: "3y", label: "3 năm" },
];
const LEVELS = [
  { key: "fresher", label: "Fresher", color: "#93C5FD" },
  { key: "junior", label: "Junior", color: "#3B82F6" },
  { key: "middle", label: "Middle", color: "#10B981" },
  { key: "senior", label: "Senior", color: "#8B5CF6" },
] as const;
const POSITION_COLORS = [
  "#2563EB", "#059669", "#D97706", "#7C3AED", "#DB2777", "#0891B2",
  "#65A30D", "#EA580C", "#4F46E5", "#0F766E", "#9333EA", "#B45309",
  "#0284C7", "#C026D3", "#16A34A", "#E11D48", "#4D7C0F", "#6D28D9",
  "#0369A1", "#A16207", "#BE123C", "#047857", "#7E22CE", "#1D4ED8",
];

const formatCount = (value: number) => value.toLocaleString("vi-VN");
const truncateChartLabel = (value: string, maxLength = 18) =>
  value.length > maxLength ? `${value.slice(0, maxLength - 1)}…` : value;
const formatSalary = (value: number) =>
  `${(value / 1_000_000).toLocaleString("vi-VN", { maximumFractionDigits: 1 })} tr`;

export default function AdminMarketAnalyticsPage() {
  const router = useRouter();
  const [range, setRange] = useState<Range>("1y");
  const [topN, setTopN] = useState(10);
  const [locationOptions, setLocationOptions] = useState<Option[]>([]);
  const [locationIds, setLocationIds] = useState<string[]>([]);
  const [locationSearch, setLocationSearch] = useState("");
  const [locationMenuOpen, setLocationMenuOpen] = useState(false);
  const [topNMenuOpen, setTopNMenuOpen] = useState(false);
  const [analytics, setAnalytics] = useState<Analytics | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  const loadAnalytics = useCallback(
    async (
      selectedRange: Range,
      selectedTopN: number,
      selectedLocations: string[],
    ) => {
      const token = window.localStorage.getItem("isAuthenticated");
      if (!token) {
        router.replace("/login");
        return;
      }
      setLoading(true);
      setError(null);
      const params = new URLSearchParams({
        range: selectedRange,
        topN: String(selectedTopN),
      });
      selectedLocations.forEach((id) => params.append("locationIds", id));
      try {
        const data = await authenticatedRequest<Analytics>(
          `/api/admin/market-analytics?${params.toString()}`,
          token,
          { fallbackMessage: "Không thể tải phân tích thị trường." },
        );
        setAnalytics(data);
      } catch (cause) {
        if (cause instanceof Error && cause.message === "SESSION_EXPIRED") {
          window.localStorage.removeItem("isAuthenticated");
          window.localStorage.removeItem("accessToken");
          window.localStorage.removeItem("accountRole");
          window.localStorage.removeItem("accountEmail");
          router.replace("/login");
          return;
        }
        setError(
          cause instanceof Error
            ? cause.message
            : "Không thể tải phân tích thị trường.",
        );
      } finally {
        setLoading(false);
      }
    },
    [router],
  );

  useEffect(() => {
    const token = window.localStorage.getItem("isAuthenticated");
    if (!token) {
      router.replace("/login");
      return;
    }
    authenticatedRequest<Option[]>("/api/locations", token)
      .then(setLocationOptions)
      .catch((cause: unknown) => {
        if (cause instanceof Error && cause.message === "SESSION_EXPIRED") {
          router.replace("/login");
          return;
        }
        setError(
          cause instanceof Error
            ? cause.message
            : "Không thể tải danh sách địa điểm.",
        );
      });
  }, [router]);

  useEffect(() => {
    const timeout = window.setTimeout(
      () => void loadAnalytics(range, topN, locationIds),
      180,
    );
    return () => window.clearTimeout(timeout);
  }, [range, topN, locationIds, loadAnalytics]);

  const visibleLocations = useMemo(
    () =>
      locationOptions.filter((option) =>
        option.name
          .toLocaleLowerCase()
          .includes(locationSearch.trim().toLocaleLowerCase()),
      ),
    [locationOptions, locationSearch],
  );
  const selectedLocations = locationIds
    .map((id) => locationOptions.find((option) => option.id === id))
    .filter((option): option is Option => Boolean(option));
  const skillChart = useMemo(() => {
    const ratesByPosition = new Map<string, SkillRate[]>();
    for (const rate of analytics?.skillDistribution ?? []) {
      const positionRates = ratesByPosition.get(rate.position) ?? [];
      positionRates.push(rate);
      ratesByPosition.set(rate.position, positionRates);
    }
    const rows = (analytics?.topPositions ?? []).flatMap(({ position }, positionIndex) =>
      (ratesByPosition.get(position) ?? []).map((rate, skillIndex) => ({
        ...rate,
        key: `${position}\u0000${rate.skill}`,
        groupStart: skillIndex === 0,
        color: POSITION_COLORS[positionIndex % POSITION_COLORS.length],
      })),
    );
    return { rows };
  }, [analytics]);
  function toggleLocation(id: string) {
    setLocationIds((current) =>
      current.includes(id)
        ? current.filter((item) => item !== id)
        : [...current, id],
    );
  }

  const cardClass =
    "rounded-2xl border border-[#E2E8F0] bg-white p-5 shadow-sm";
  const chartHeight = Math.max(260, (analytics?.topN ?? topN) * 34);

  return (
    <main className="mx-auto max-w-7xl space-y-6 px-4 py-6 sm:px-6 lg:px-8">
      <div className="flex flex-col gap-4">
        <div>
          <h1 className="text-xl font-bold tracking-tight text-[#0F172A] sm:text-2xl">
            Phân tích thị trường việc làm
          </h1>
          <p className="mt-1 text-sm text-[#64748B]">
            Nhu cầu tuyển dụng, mức lương và kỹ năng theo thị trường.
          </p>
        </div>
        <div className="rounded-2xl border border-[#E2E8F0] bg-white p-4 shadow-sm">
          <div className="flex flex-wrap items-center gap-2">
            <div
              className="flex flex-wrap items-center gap-1 rounded-xl bg-[#F1F5F9] p-1"
              aria-label="Khoảng thời gian"
            >
              {RANGES.map((item) => (
                <button
                  key={item.id}
                  type="button"
                  onClick={() => setRange(item.id)}
                  aria-pressed={range === item.id}
                  className={`min-h-9 rounded-lg px-3 text-xs font-semibold transition ${range === item.id ? "bg-[#2563EB] text-white shadow-sm" : "text-[#475569] hover:bg-white"}`}
                >
                  {item.label}
                </button>
              ))}
            </div>
            <div className="relative">
              <button
                type="button"
                onClick={() => setLocationMenuOpen((open) => !open)}
                aria-expanded={locationMenuOpen}
                className="inline-flex min-h-11 items-center gap-2 rounded-lg border border-[#CBD5E1] bg-white px-3 text-sm font-medium text-[#334155] hover:bg-[#F8FAFC]"
              >
                Địa điểm
                {locationIds.length > 0
                  ? ` (${locationIds.length})`
                  : ": Tất cả"}
                <ChevronDown size={15} />
              </button>
              {locationMenuOpen && (
                <div className="absolute left-0 top-full z-40 mt-2 w-72 rounded-xl border border-[#CBD5E1] bg-white p-2 shadow-xl">
                  <input
                    type="search"
                    value={locationSearch}
                    onChange={(event) => setLocationSearch(event.target.value)}
                    placeholder="Tìm địa điểm…"
                    className="h-10 w-full rounded-lg border border-[#CBD5E1] px-3 text-sm outline-none focus:border-[#2563EB] focus:ring-4 focus:ring-blue-100"
                  />
                  <div className="mt-2 max-h-60 overflow-y-auto">
                    {visibleLocations.length ? (
                      visibleLocations.map((option) => {
                        const checked = locationIds.includes(option.id);
                        return (
                          <button
                            key={option.id}
                            type="button"
                            role="checkbox"
                            aria-checked={checked}
                            onClick={() => toggleLocation(option.id)}
                            className="flex min-h-10 w-full items-center gap-2 rounded-lg px-2 text-left text-sm text-[#334155] hover:bg-blue-50"
                          >
                            <span
                              className={`grid size-4 place-items-center rounded border ${checked ? "border-[#2563EB] bg-[#2563EB] text-white" : "border-[#94A3B8]"}`}
                            >
                              {checked && <Check size={12} />}
                            </span>
                            <span className="truncate">{option.name}</span>
                          </button>
                        );
                      })
                    ) : (
                      <p className="px-2 py-3 text-sm text-[#64748B]">
                        Không tìm thấy địa điểm.
                      </p>
                    )}
                  </div>
                  <div className="flex justify-between border-t border-[#E2E8F0] pt-2">
                    <button
                      type="button"
                      onClick={() => setLocationIds([])}
                      className="min-h-9 px-2 text-xs font-semibold text-[#475569] hover:text-[#1D4ED8]"
                    >
                      Xóa lựa chọn
                    </button>
                    <button
                      type="button"
                      onClick={() => setLocationMenuOpen(false)}
                      className="min-h-9 rounded-lg bg-[#2563EB] px-3 text-xs font-semibold text-white"
                    >
                      Xong
                    </button>
                  </div>
                </div>
              )}
            </div>
            <div className="relative">
              <button
                type="button"
                onClick={() => setTopNMenuOpen((open) => !open)}
                aria-expanded={topNMenuOpen}
                className="inline-flex min-h-11 items-center gap-2 rounded-lg border border-[#CBD5E1] bg-white px-3 text-sm font-medium text-[#334155] hover:bg-[#F8FAFC]"
              >
                Top {topN}
                <ChevronDown size={15} />
              </button>
              {topNMenuOpen && (
                <div
                  role="listbox"
                  aria-label="Top hiển thị"
                  className="absolute left-0 top-full z-40 mt-2 w-36 rounded-xl border border-[#CBD5E1] bg-white p-1.5 shadow-xl"
                >
                  {[5, 10, 20].map((value) => (
                    <button
                      key={value}
                      type="button"
                      role="option"
                      aria-selected={topN === value}
                      onClick={() => {
                        setTopN(value);
                        setTopNMenuOpen(false);
                      }}
                      className={`flex min-h-10 w-full items-center justify-between rounded-lg px-3 text-left text-sm ${topN === value ? "bg-blue-50 font-semibold text-[#1D4ED8]" : "text-[#334155] hover:bg-[#F8FAFC]"}`}
                    >
                      Top {value} {topN === value && <Check size={15} />}
                    </button>
                  ))}
                </div>
              )}
            </div>
          </div>
          {selectedLocations.length > 0 && (
            <div
              className="hide-scrollbar mt-3 flex gap-2 overflow-x-auto pb-1"
              aria-label="Địa điểm đã chọn"
            >
              {selectedLocations.map((option) => (
                <span
                  key={option.id}
                  className="inline-flex min-h-8 shrink-0 items-center gap-1 rounded-full border border-blue-200 bg-blue-50 pl-3 pr-1 text-sm text-[#1D4ED8]"
                >
                  {option.name}
                  <button
                    type="button"
                    aria-label={`Bỏ ${option.name}`}
                    onClick={() => toggleLocation(option.id)}
                    className="grid size-7 place-items-center rounded-full hover:bg-blue-100"
                  >
                    <X size={14} />
                  </button>
                </span>
              ))}
            </div>
          )}
        </div>
      </div>

      {error && (
        <div
          role="alert"
          className="flex items-center gap-3 rounded-2xl border border-red-200 bg-red-50 p-4 text-sm text-red-700"
        >
          <AlertCircle size={18} />
          <p>{error}</p>
        </div>
      )}

      <div className="grid grid-cols-1 gap-6 xl:grid-cols-2">
        <section className={`${cardClass} xl:col-span-2`} aria-labelledby="salary-heading">
          <ChartHeading
            id="salary-heading"
            title="Lương theo vị trí và kinh nghiệm"
            subtitle="Trung vị lương của các tin có mức lương, theo số năm kinh nghiệm yêu cầu."
          />
          <div className="mb-3 flex flex-wrap gap-x-4 gap-y-2 text-xs text-[#475569]">
            {LEVELS.map((level) => (
              <span
                key={level.key}
                className="inline-flex items-center gap-1.5"
              >
                <i
                  className="size-2.5 rounded-sm"
                  style={{ backgroundColor: level.color }}
                />
                {level.label}
              </span>
            ))}
          </div>
          <ChartState
            loading={loading}
            empty={
              !analytics?.salaryByPosition.some((item) =>
                LEVELS.some((level) => item[level.key] != null),
              )
            }
            emptyMessage="Chưa có tin đủ dữ liệu lương và kinh nghiệm trong phạm vi lọc."
          />
          {!loading &&
          analytics?.salaryByPosition.some((item) =>
            LEVELS.some((level) => item[level.key] != null),
          ) ? (
            <div className="overflow-x-auto">
              <div
                style={{
                  width: `max(100%, ${Math.max(1, analytics.salaryByPosition.length) * 68}px)`,
                  height: 280,
                }}
              >
                <ResponsiveContainer width="100%" height="100%">
                  <BarChart
                    data={analytics.salaryByPosition}
                    margin={{ left: 0, right: 8, top: 8, bottom: 48 }}
                  >
                    <CartesianGrid
                      strokeDasharray="3 3"
                      stroke="#F1F5F9"
                      vertical={false}
                    />
                    <XAxis
                      dataKey="position"
                      interval={0}
                      angle={-25}
                      textAnchor="end"
                      height={70}
                      tick={{ fill: "#64748B", fontSize: 10 }}
                      axisLine={{ stroke: "#E2E8F0" }}
                      tickLine={false}
                    />
                    <YAxis
                      tickFormatter={(value) => formatSalary(Number(value))}
                      tick={{ fill: "#64748B", fontSize: 10 }}
                      axisLine={false}
                      tickLine={false}
                    />
                    <Tooltip
                      formatter={(value) => [
                        value == null
                          ? "Chưa có dữ liệu"
                          : `${formatCount(Number(value))} ₫`,
                        "Trung vị",
                      ]}
                    />
                    {LEVELS.map((level) => (
                      <Bar
                        key={level.key}
                        dataKey={level.key}
                        name={level.label}
                        fill={level.color}
                        radius={[3, 3, 0, 0]}
                        maxBarSize={24}
                      />
                    ))}
                  </BarChart>
                </ResponsiveContainer>
              </div>
            </div>
          ) : null}
        </section>

        <section className={`${cardClass} xl:col-span-1`} aria-labelledby="positions-heading">
          <ChartHeading
            id="positions-heading"
            title="Vị trí IT tuyển dụng nhiều nhất"
            subtitle="Số tin đăng theo vị trí trong khoảng thời gian và địa điểm đã chọn."
          />
          <ChartState loading={loading} empty={!analytics?.topPositions.length} />
          {!loading && analytics?.topPositions.length ? (
            <ResponsiveContainer width="100%" height={chartHeight}>
              <BarChart
                data={analytics.topPositions}
                layout="vertical"
                margin={{ left: 12, right: 30, top: 8, bottom: 4 }}
              >
                <CartesianGrid stroke="#F1F5F9" horizontal={false} />
                <XAxis
                  type="number"
                  allowDecimals={false}
                  tick={{ fill: "#64748B", fontSize: 11 }}
                  axisLine={{ stroke: "#E2E8F0" }}
                  tickLine={false}
                />
                <YAxis
                  type="category"
                  dataKey="position"
                  width={150}
                  tick={{ fill: "#475569", fontSize: 11 }}
                  axisLine={false}
                  tickLine={false}
                />
                <Tooltip
                  formatter={(value) => [formatCount(Number(value)), "Số tin"]}
                />
                <Bar
                  dataKey="count"
                  fill="#3B82F6"
                  radius={[0, 6, 6, 0]}
                  barSize={18}
                />
              </BarChart>
            </ResponsiveContainer>
          ) : null}
        </section>
        <section className={`${cardClass} xl:col-span-1`} aria-labelledby="locations-heading">
          <ChartHeading
            id="locations-heading"
            title="Địa điểm tuyển dụng nhiều nhất"
            subtitle={
              locationIds.length
                ? "Số tin đăng chỉ trong các địa điểm đã chọn."
                : "Số tin đăng theo địa điểm trong khoảng thời gian đã chọn."
            }
          />
          <ChartState
            loading={loading}
            empty={!analytics?.topLocations.length}
          />
          {!loading && analytics?.topLocations.length ? (
            <ResponsiveContainer width="100%" height={chartHeight}>
              <BarChart
                data={analytics.topLocations}
                layout="vertical"
                margin={{ left: 8, right: 28, top: 8, bottom: 4 }}
              >
                <CartesianGrid stroke="#F1F5F9" horizontal={false} />
                <XAxis
                  type="number"
                  allowDecimals={false}
                  tick={{ fill: "#64748B", fontSize: 11 }}
                  axisLine={{ stroke: "#E2E8F0" }}
                  tickLine={false}
                />
                <YAxis
                  type="category"
                  dataKey="location"
                  width={120}
                  tick={{ fill: "#475569", fontSize: 11 }}
                  axisLine={false}
                  tickLine={false}
                />
                <Tooltip
                  formatter={(value) => [formatCount(Number(value)), "Số tin"]}
                />
                <Bar
                  dataKey="count"
                  fill="#10B981"
                  radius={[0, 6, 6, 0]}
                  barSize={18}
                />
              </BarChart>
            </ResponsiveContainer>
          ) : null}
        </section>
      </div>

      <section className={`${cardClass} xl:col-span-2`} aria-labelledby="skills-heading">
        <ChartHeading
          id="skills-heading"
          title="Kỹ năng được yêu cầu theo vị trí"
          subtitle="Mỗi cụm là một vị trí; các thanh thể hiện tỷ lệ tin yêu cầu 3 kỹ năng phổ biến nhất tại vị trí đó."
        />
        <ChartState
          loading={loading}
          empty={!skillChart.rows.length}
        />
        {!loading && skillChart.rows.length ? (
          <ResponsiveContainer width="100%" height={Math.max(280, skillChart.rows.length * 34)}>
            <BarChart
              data={skillChart.rows}
              layout="vertical"
              margin={{ left: 0, right: 24, top: 8, bottom: 8 }}
              barCategoryGap={6}
            >
              <CartesianGrid stroke="#F1F5F9" horizontal={false} />
              <XAxis
                type="number"
                domain={[0, 100]}
                tickFormatter={(value) => `${value}%`}
                tick={{ fill: "#64748B", fontSize: 11 }}
                axisLine={{ stroke: "#E2E8F0" }}
                tickLine={false}
              />
              <YAxis
                type="category"
                dataKey="key"
                width={270}
                tickLine={false}
                axisLine={false}
                tick={({ x, y, payload }) => {
                  const row = skillChart.rows.find((item) => item.key === String(payload.value));
                  if (!row) return null;
                  const tickX = Number(x);
                  const tickY = Number(y);
                  return (
                    <g>
                      {row.groupStart && (
                        <text x={tickX - 260} y={tickY} textAnchor="start" dominantBaseline="middle" fill="#334155" fontSize={11} fontWeight={700}>
                          <title>{row.position}</title>
                          {truncateChartLabel(row.position, 18)}
                        </text>
                      )}
                      <text x={tickX - 130} y={tickY} textAnchor="start" dominantBaseline="middle" fill="#475569" fontSize={11}>
                        <title>{row.skill}</title>
                        {truncateChartLabel(row.skill, 18)}
                      </text>
                    </g>
                  );
                }}
              />
              <Tooltip
                cursor={{ fill: "#F8FAFC" }}
                content={({ active, payload }) => {
                  if (!active || !payload?.length) return null;
                  const row = payload[0]?.payload as (typeof skillChart.rows)[number] | undefined;
                  if (!row) return null;
                  return (
                    <div className="rounded-xl border border-[#E2E8F0] bg-white p-3 shadow-lg">
                      <p className="text-xs font-bold text-[#0F172A]">{row.position}</p>
                      <p className="mt-1 text-xs text-[#334155]">
                        <span className="font-semibold">{row.skill}:</span>{" "}
                        {formatCount(row.jobCount)}/{formatCount(row.positionJobCount)} ({row.percentage.toFixed(0)}%)
                      </p>
                    </div>
                  );
                }}
              />
              <Bar dataKey="percentage" name="Tỷ lệ tin" radius={[0, 5, 5, 0]} barSize={17} isAnimationActive={false}>
                {skillChart.rows.map((row) => (
                  <Cell key={row.key} fill={row.color} />
                ))}
              </Bar>
            </BarChart>
          </ResponsiveContainer>
        ) : null}
      </section>

      {loading && (
        <div className="sr-only" role="status">
          Đang tải dữ liệu biểu đồ…
        </div>
      )}
    </main>
  );
}

function ChartHeading({
  id,
  title,
  subtitle,
}: {
  id: string;
  title: string;
  subtitle: string;
}) {
  return (
    <div className="mb-4">
      <h2 id={id} className="text-base font-bold text-[#0F172A]">
        {title}
      </h2>
      <p className="mt-1 text-xs leading-5 text-[#64748B]">{subtitle}</p>
    </div>
  );
}

function ChartState({
  loading,
  empty,
  emptyMessage = "Chưa có dữ liệu trong khoảng thời gian và phạm vi đã chọn.",
}: {
  loading: boolean;
  empty: boolean;
  emptyMessage?: string;
}) {
  if (loading)
    return (
      <div className="flex h-24 items-center justify-center">
        <LoaderCircle
          className="size-6 animate-spin text-[#2563EB]"
          aria-label="Đang tải"
        />
      </div>
    );
  if (empty)
    return (
      <div className="grid min-h-24 place-items-center rounded-xl bg-[#F8FAFC] px-4 text-center text-sm text-[#64748B]">
        {emptyMessage}
      </div>
    );
  return null;
}
