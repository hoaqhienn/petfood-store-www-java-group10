// Nhãn tiếng Việt cho các mã backend trả về.

export const SPECIES: Record<string, string> = {
  DOG: "Chó",
  CAT: "Mèo",
  BOTH: "Chó & mèo",
};

export const LIFE_STAGES: Record<string, string> = {
  JUNIOR: "Con non",
  ADULT: "Trưởng thành",
  SENIOR: "Lớn tuổi",
  ALL: "Mọi độ tuổi",
};

export const ORDER_STATUS: Record<string, string> = {
  PENDING: "Chờ xác nhận",
  CONFIRMED: "Đã xác nhận",
  SHIPPING: "Đang giao",
  COMPLETED: "Hoàn thành",
  CANCELLED: "Đã hủy",
};

export const PAYMENT_STATUS: Record<string, string> = {
  UNPAID: "Chưa thanh toán (COD)",
  PAID: "Đã thu tiền",
};

export const ACCOUNT_STATUS: Record<string, string> = {
  ACTIVE: "Đang hoạt động",
  LOCKED: "Đã khóa",
};

export const ROLES: Record<string, string> = {
  CUSTOMER: "Khách hàng",
  ADMIN: "Quản trị",
};

export const NOTIFICATION_STATUS: Record<string, string> = {
  PENDING: "Đang chờ gửi",
  SENT: "Đã gửi",
  FAILED: "Gửi lỗi",
  CANCELLED: "Đã hủy",
};

export const NOTIFICATION_TYPE: Record<string, string> = {
  REGISTRATION: "Chào mừng đăng ký",
  ORDER_PLACED: "Xác nhận đơn COD",
};

/** Bước tiếp theo hợp lệ của đơn COD (BR16). */
export const NEXT_STATUS: Record<string, string[]> = {
  PENDING: ["CONFIRMED", "CANCELLED"],
  CONFIRMED: ["SHIPPING", "CANCELLED"],
  SHIPPING: ["COMPLETED"],
};

export function label(map: Record<string, string>, value: string | null | undefined) {
  return value ? map[value] || value : "—";
}

export function formatDateTime(value: string | null | undefined) {
  if (!value) return "—";
  return new Intl.DateTimeFormat("vi-VN", {
    day: "2-digit",
    month: "2-digit",
    year: "numeric",
    hour: "2-digit",
    minute: "2-digit",
    timeZone: "Asia/Ho_Chi_Minh",
  }).format(new Date(value));
}

export function formatDate(value: string | null | undefined) {
  if (!value) return "—";
  return new Intl.DateTimeFormat("vi-VN", { dateStyle: "medium", timeZone: "UTC" }).format(
    new Date(value + "T00:00:00Z"),
  );
}
