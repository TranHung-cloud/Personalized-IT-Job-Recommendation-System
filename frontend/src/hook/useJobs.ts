"use client";

import { useCallback } from "react";
import { authenticatedRequest } from "@/lib/authenticatedRequest";
import type { ProfileOption } from "@/type/profile";
import type { JobPageView, PageResponse } from "@/type/job";

export type JobFilterOptions = {
  locations: ProfileOption[];
  skills: ProfileOption[];
  positions: ProfileOption[];
  workModes: ProfileOption[];
};

export type JobFilters = {
  search: string;
  locationIds: string[];
  skillIds: string[];
  positionIds: string[];
  workModeIds: string[];
};

export function useJobs() {
  const getJobs = useCallback(
    (token: string, filters: JobFilters, page: number, size = 20) => {
      const params = new URLSearchParams({
        page: String(page),
        size: String(size),
      });

      if (filters.search.trim()) params.set("search", filters.search.trim());
      filters.locationIds.forEach((id) => params.append("locationIds", id));
      filters.skillIds.forEach((id) => params.append("skillIds", id));
      filters.positionIds.forEach((id) => params.append("positionIds", id));
      filters.workModeIds.forEach((id) => params.append("workModeIds", id));

      return authenticatedRequest<PageResponse<JobPageView>>(
        `/api/jobs/page?${params.toString()}`,
        token,
        { fallbackMessage: "Không thể tải danh sách việc làm." },
      );
    },
    [],
  );

  const getFilterOptions = useCallback(async (token: string) => {
    const [locations, skills, positions, workModes] = await Promise.all([
      authenticatedRequest<ProfileOption[]>("/api/locations", token),
      authenticatedRequest<ProfileOption[]>("/api/skills", token),
      authenticatedRequest<ProfileOption[]>("/api/positions", token),
      authenticatedRequest<ProfileOption[]>("/api/work-modes", token),
    ]);
    return { locations, skills, positions, workModes };
  }, []);

  return { getJobs, getFilterOptions };
}
