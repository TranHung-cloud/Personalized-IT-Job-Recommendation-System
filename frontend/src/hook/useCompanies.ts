import { useCallback } from "react";
import type { CompanySuggestion } from "@/type/company";
import { authenticatedRequest } from "@/lib/authenticatedRequest";

const API_URL = (process.env.NEXT_PUBLIC_API_URL ?? "http://localhost:8080").replace(/\/$/, "");

export function useCompanies() {
  const searchCompanies = useCallback(async (keyword: string, signal: AbortSignal) => {
    const token = window.localStorage.getItem("isAuthenticated");
    if (!token) return [] as CompanySuggestion[];

    const query = new URLSearchParams({ keyword });
    const response = await fetch(`${API_URL}/api/companies/search?${query.toString()}`, {
      credentials: "include",
      signal,
    });
    if (!response.ok) throw new Error("Company search failed");

    return await response.json() as CompanySuggestion[];
  }, []);

  const lookupTaxCode = useCallback(async (taxCode: string, signal: AbortSignal) => {
    const session = window.localStorage.getItem("isAuthenticated");
    if (!session) throw new Error("Phiên đăng nhập đã hết hạn. Vui lòng đăng nhập lại.");
    return authenticatedRequest<CompanySuggestion>("/api/companies/tax-lookup", session, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ taxCode }),
      signal,
      fallbackMessage: "Chưa thể tra cứu công ty lúc này. Vui lòng thử lại.",
    });
  }, []);

    const getCompanyLogo = useCallback(async (token: string, companyId: string) :  Promise<string | null> => {
      let response: Response;
      try {
        response = await fetch(`${API_URL}/api/companies/${companyId}/logo`, {
          credentials: "include",
        });
      } catch {
        throw new Error("Không thể kết nối máy chủ để tải logo công ty.");
      }
      if (response.status === 401) throw new Error("SESSION_EXPIRED");
      if (response.status === 404) return null;
      if (!response.ok) throw new Error("Không thể tải logo công ty.");
      return URL.createObjectURL(await response.blob());
    }, []);

  return { searchCompanies, lookupTaxCode, getCompanyLogo };
}
