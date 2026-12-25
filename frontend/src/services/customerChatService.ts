import { api } from "@/lib/api";
import type {
  ChatLanguage,
  CustomerChat,
  CustomerChatMessage,
} from "@/types/customer-chat";

function chatPath(token: string) {
  return `/api/customer/chat/${encodeURIComponent(token)}`;
}

export async function loadCustomerChat(token: string): Promise<CustomerChat> {
  const response = await api.get<CustomerChat>(chatPath(token));
  return response.data;
}

export async function loadCustomerMessages(
  token: string,
): Promise<CustomerChatMessage[]> {
  const response = await api.get<CustomerChatMessage[]>(`${chatPath(token)}/messages`);
  return response.data;
}

export async function sendCustomerMessage(
  token: string,
  message: string,
  preferredLanguage: ChatLanguage,
): Promise<CustomerChat> {
  const response = await api.post<CustomerChat>(`${chatPath(token)}/messages`, {
    message,
    preferredLanguage,
  });
  return response.data;
}
