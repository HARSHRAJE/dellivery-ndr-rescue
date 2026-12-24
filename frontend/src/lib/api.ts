import axios from "axios";

export const api = axios.create({
  baseURL: "",
  headers: { "Content-Type": "application/json" },
});

api.interceptors.request.use((config) => {
  const isCustomerChatRequest = config.url?.startsWith("/api/customer/chat/") ?? false;
  if (typeof window !== "undefined" && !isCustomerChatRequest) {
    const token = window.localStorage.getItem("access_token");
    if (token) config.headers.Authorization = `Bearer ${token}`;
  }
  return config;
});

api.interceptors.response.use(
  (response) => response,
  (error) => {
    const isCustomerChatRequest =
      error.config?.url?.startsWith("/api/customer/chat/") ?? false;
    if (
      error.response?.status === 401 &&
      typeof window !== "undefined" &&
      !isCustomerChatRequest
    ) {
      window.localStorage.removeItem("access_token");
      if (window.location.pathname !== "/login") {
        window.location.replace(new URL("/login", window.location.origin));
      }
    }
    return Promise.reject(error);
  },
);

export function getErrorMessage(error: unknown): string {
  if (axios.isAxiosError<{ message?: string; error?: string }>(error)) {
    return (
      error.response?.data?.message ??
      error.response?.data?.error ??
      error.message ??
      "The request could not be completed."
    );
  }
  return error instanceof Error ? error.message : "Something went wrong.";
}
