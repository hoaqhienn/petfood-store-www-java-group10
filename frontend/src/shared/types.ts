export interface Product {
  id: string;
  sku?: string;
  name: string;
  description: string;
  brand: string;
  categoryName: string;
  species: string;
  lifeStage: string;
  weightGrams: number;
  price: string;
  availableStock: number;
  imageUrl?: string | null;
  color?: string;
  flavor?: string;
}

export interface ProductPage {
  items: Product[];
  page: number;
  totalPages: number;
  totalElements: number;
}

export function shopLink(
  path = "/products",
  params: Record<string, string> = {},
) {
  const query = new URLSearchParams(params).toString();
  return query ? `${path}?${query}` : path;
}
export function formatPrice(price: string | number) {
  return new Intl.NumberFormat("vi-VN", {
    style: "currency",
    currency: "VND",
    maximumFractionDigits: 0,
  }).format(typeof price === "string" ? BigInt(price) : price);
}
