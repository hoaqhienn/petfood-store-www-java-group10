export interface QuoteLine {
  productId: string;
  sku: string;
  name: string;
  quantity: number;
  unitPrice: string;
  lineTotal: string;
}

export interface Quote {
  quoteToken: string;
  cartToken: string;
  cartRevision: number;
  expiresAt: string;
  items: QuoteLine[];
  subtotal: string;
  shippingFee: string;
  grandTotal: string;
  paymentMethod: string;
}

export interface OrderSummary {
  id: string;
  orderCode: string;
  status: string;
  paymentMethod: string;
  paymentStatus: string;
  subtotal: string;
  shippingFee: string;
  grandTotal: string;
  createdAt: string;
  paidAt: string | null;
  version: number;
}

export interface OrderLine {
  productId: string;
  sku: string;
  name: string;
  unitPrice: string;
  quantity: number;
  lineTotal: string;
}

export interface OrderDetail extends OrderSummary {
  recipient: { name: string; phone: string; address: string };
  items: OrderLine[];
}

export interface Page<T> {
  items: T[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}
