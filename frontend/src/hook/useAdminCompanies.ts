"use client";

import { useCallback, useEffect, useState } from "react";
import { useRouter } from "next/navigation";
import { authenticatedRequest } from "@/lib/authenticatedRequest";

export function useCompanyRequest() {
  const router = useRouter();
  return useCallback(async function request<T>(path: string, options: RequestInit = {}) {
  const session = window.localStorage.getItem("isAuthenticated") ?? "";
  try {
    return await authenticatedRequest<T>(`/api/admin/companies${path}`, session, {
      ...options,
      fallbackMessage: "Không thể tải dữ liệu công ty. Vui lòng thử lại.",
    });
  } catch (error) {
    if (error instanceof Error && error.message === "SESSION_EXPIRED") {
      window.localStorage.removeItem("isAuthenticated");
      router.replace("/login");
    }
    throw error;
  }
  }, [router]);
}

export function useCompanyResource<T>(path: string, version = 0) {
  const request = useCompanyRequest();
  const key = `${path}:${version}`;
  const [result, setResult] = useState<{ key: string; data: T | null; error: string | null }>(
    { key: "", data: null, error: null },
  );
  useEffect(() => {
    const controller = new AbortController();
    request<T>(path, { signal: controller.signal })
      .then((data) => {
        if (!controller.signal.aborted) setResult({ key, data, error: null });
      })
      .catch((error: unknown) => {
        if (!controller.signal.aborted) setResult({
          key, data: null,
          error: error instanceof Error ? error.message : "Không thể tải dữ liệu công ty.",
        });
      });
    return () => controller.abort();
  }, [path, key, request]);
  return {
    data: result.key === key ? result.data : null,
    error: result.key === key ? result.error : null,
    loading: result.key !== key,
  };
}

export function useCompanySearch(value: string) {
  const [debounced, setDebounced] = useState(value);
  useEffect(() => {
    const timer = window.setTimeout(() => setDebounced(value), 300);
    return () => window.clearTimeout(timer);
  }, [value]);
  return debounced;
}
