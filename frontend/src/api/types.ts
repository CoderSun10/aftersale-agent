export type Role = 'ADMIN' | 'CUSTOMER_SERVICE';
export type EnabledStatus = 'ENABLED' | 'DISABLED';
export type PayStatus = 'UNPAID' | 'PAID';
export type OrderStatus = 'PENDING_SHIPMENT' | 'SHIPPED' | 'COMPLETED' | 'CLOSED';
export type AfterSaleType = 'REFUND_ONLY' | 'RETURN_REFUND' | 'EXCHANGE';
export type AfterSaleStatus = 'DRAFT' | 'SUBMITTED' | 'CLOSED';

export interface PageResult<T> {
  records: T[];
  total: number;
  page: number;
  size: number;
}

export interface User {
  id: number;
  username: string;
  role: Role;
  status: EnabledStatus;
  createdAt: string;
  updatedAt: string;
}

export interface LoginResponse {
  token: string;
  user: User;
}

export interface OrderItemView {
  id: number;
  lineNo: number;
  productName: string;
  quantity: number;
  unitPrice: number;
  amount: number;
}

export interface OrderView {
  id: number;
  orderNo: string;
  buyerName: string;
  buyerPhone: string;
  payStatus: PayStatus;
  orderStatus: OrderStatus;
  paidAmount: number;
  logisticsNo?: string | null;
  logisticsStatus?: string | null;
  remark?: string | null;
  items: OrderItemView[];
  createdAt: string;
  updatedAt: string;
}

export interface OrderItemInput {
  productName: string;
  quantity: number;
  unitPrice: number;
}

export interface OrderInput {
  orderNo: string;
  buyerName: string;
  buyerPhone: string;
  payStatus: PayStatus;
  orderStatus: OrderStatus;
  logisticsNo?: string;
  logisticsStatus?: string;
  remark?: string;
  items: OrderItemInput[];
}

export interface SegmentView {
  id: number;
  segmentNo: number;
  content: string;
  hasVector: boolean;
  status: EnabledStatus;
}

export interface RuleView {
  id: number;
  title: string;
  content: string;
  status: EnabledStatus;
  segments: SegmentView[];
  vectorWarning: boolean;
  createdAt: string;
  updatedAt: string;
}

export interface SegmentSource {
  segmentId: number;
  ruleId: number;
  ruleTitle: string;
  segmentNo: number;
  content: string;
  segmentStatus: EnabledStatus;
  ruleStatus: EnabledStatus;
}

export interface CitationView {
  segmentId: number;
  ruleTitle: string;
  segmentNo: number;
  content: string;
  score?: number;
}

export interface AfterSaleView {
  id: number;
  afterSaleNo: string;
  orderId: number;
  orderNo: string;
  type: AfterSaleType;
  refundAmount: number;
  replyText: string;
  status: AfterSaleStatus;
  idempotencyKey: string;
  createdBy: number;
  createdByName?: string | null;
  submittedBy?: number | null;
  submittedAt?: string | null;
  closedBy?: number | null;
  closedAt?: string | null;
  citations: CitationView[];
  createdAt: string;
  updatedAt: string;
}

export interface AgentMessage {
  id: number;
  seq: number;
  role: 'USER' | 'ASSISTANT';
  content: string;
  createdAt: string;
}

export interface AgentToolCall {
  id: number;
  roundId: number;
  seq: number;
  roundSeq: number;
  toolName: string;
  inputJson: string;
  outputJson: string;
  createdAt: string;
}

export interface AgentSession {
  id: number;
  orderId: number;
  orderNo: string;
  summaryOrderNo?: string | null;
  summaryAfterSaleTypes?: string | null;
  summaryOpenQuestions?: string | null;
  messages: AgentMessage[];
  toolCalls: AgentToolCall[];
  createdAt: string;
  updatedAt: string;
}

export interface OrderFacts {
  orderNo: string;
  payStatus: PayStatus;
  orderStatus: OrderStatus;
  paidAmount: number;
  logisticsNo?: string | null;
  logisticsStatus?: string | null;
  items: Array<{
    productName: string;
    quantity: number;
    unitPrice: number;
    amount: number;
  }>;
}

export interface AskResponse {
  roundId: number;
  status: 'ANSWERED' | 'NO_RULE' | 'FAILED' | 'STEP_EXHAUSTED';
  answer?: string | null;
  errorMessage?: string | null;
  citations: CitationView[];
  toolCalls: AgentToolCall[];
  draft?: AfterSaleView | null;
  orderFacts?: OrderFacts | null;
  ruleNotFound: boolean;
}
