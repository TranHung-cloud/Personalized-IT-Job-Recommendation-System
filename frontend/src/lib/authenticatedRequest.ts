type AuthenticatedRequestOptions = RequestInit & {
  fallbackMessage?: string;
};

const API_URL = (process.env.NEXT_PUBLIC_API_URL ?? "http://localhost:8080").replace(/\/$/, "");

export async function authenticatedRequest<T>(
  path: string,
  _sessionMarker: string,
  options: AuthenticatedRequestOptions = {},
): Promise<T> {
  const { fallbackMessage = "Không thể tải dữ liệu. Vui lòng thử lại.", ...init } = options;
  let response: Response;
  try {
    response = await fetch(`${API_URL}${path}`, {
      ...init,
      credentials: "include",
      headers: { ...(init.headers ?? {}) },
    });
  } catch {
    throw new Error("Không thể kết nối máy chủ. Vui lòng thử lại sau.");
  }

  if (!response.ok) {
    if (response.status === 401) throw new Error("SESSION_EXPIRED");
    let message = response.status === 413
      ? "Tệp tải lên quá lớn. Vui lòng chọn tệp có dung lượng nhỏ hơn."
      : fallbackMessage;
    try {
      const body: unknown = await response.json();
      if (body && typeof body === "object") {
        const payload = body as Record<string, unknown>;
        const inputErrors = Array.isArray(payload.errors)
          ? payload.errors.flatMap((error: unknown) => {
              if (typeof error === "string" && error.trim()) return [error];
              if (error && typeof error === "object" && "message" in error &&
                  typeof error.message === "string" && error.message.trim()) {
                return [error.message];
              }
              return [];
            })
          : [];
        const detail = [payload.detail, payload.error_message, payload.message, payload.title]
          .find((value): value is string => typeof value === "string" && !!value.trim());
        message = inputErrors.length ? [...new Set(inputErrors)].join("\n") : detail ?? message;
      }
    } catch {
      // Use the fallback when the response has no JSON body.
    }
    throw new Error(message);
  }

  if (response.status === 204 || response.status === 202) return undefined as T;
  if (response.headers.get("content-type")?.includes("application/json")) {
    return (await response.json()) as T;
  }
  return undefined as T;
}
