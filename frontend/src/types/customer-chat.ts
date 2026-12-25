export type ChatLanguage = "en" | "hi" | "ta";

export type CustomerChatMessage = {
  sender: "CUSTOMER" | "AI" | "OPS";
  message: string;
  createdAt: string;
};

export type CustomerChat = {
  customerName: string | null;
  shipmentAwb: string;
  conversationStatus: string;
  preferredLanguage: ChatLanguage;
  messages: CustomerChatMessage[];
};

export type CustomerChatLinkInfo = {
  chatUrl: string | null;
  linkStatus: string;
  notificationStatus: string;
  expiresAt: string | null;
};
