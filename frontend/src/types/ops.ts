export type PageResponse<T> = {
  content: T[];
  totalElements: number;
  totalPages: number;
  page: number;
  size: number;
};

export type DashboardMetrics = {
  totalNdrs: number;
  openNdrs: number;
  totalConversations: number;
  rescuedShipments: number;
  rtoCount: number;
  pendingConversations: number;
  humanTakeovers: number;
  rescueRate: number;
};

export type EvaluatorNdrItem = {
  ndrId: string;
  customerNameMasked: string;
  phoneNumberMasked: string;
  reason: string | null;
  attemptNo: number | null;
  status: string;
  conversationState: string | null;
};

export type EvaluatorMessage = {
  sender: string;
  text: string;
  createdAt: string;
};

export type EvaluatorAction = {
  actionType: string;
  status: string;
  createdAt: string;
};

export type EvaluatorConversation = {
  ndrId: string;
  state: string;
  language: string | null;
  humanTakeover: boolean;
  messages: EvaluatorMessage[];
  actions: EvaluatorAction[];
};

export type NdrItem = {
  ndrId: string;
  awb: string;
  customerName: string | null;
  reason: string | null;
  paymentMode: string | null;
  status: string;
  city: string | null;
  conversationState: string | null;
  conversationId: number | null;
};

export type ConversationSummary = {
  conversationId: number;
  awb: string;
  customerName: string;
  reason: string;
  language: string;
  state: string;
  humanTakeover: boolean;
  lastMessage: string | null;
  createdAt: string;
  updatedAt: string;
};

export type ConversationMessage = {
  id: number;
  sender: string;
  text: string;
  createdAt: string;
};

export type ConversationAction = {
  actionType: string;
  status: string;
  createdAt: string;
};

export type ConversationDetail = {
  conversationId: number;
  ndrId: string;
  awb: string;
  state: string;
  language: string;
  humanTakeover: boolean;
  messages: ConversationMessage[];
  actions: ConversationAction[];
};

export type UnknownAction = {
  actionId: number;
  conversationId: number;
  awb: string;
  actionType: string;
  status: string;
  errorMessage: string | null;
  createdAt: string;
  updatedAt: string;
};
