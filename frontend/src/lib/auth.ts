import { api } from "@/lib/api";

type LoginResponse = {
  accessToken: string;
  tokenType: string;
  expiresIn: number;
};

export async function login(username: string, password: string): Promise<void> {
  const { data } = await api.post<LoginResponse>("/api/auth/login", {
    username,
    password,
  });
  window.localStorage.setItem("access_token", data.accessToken);
}
