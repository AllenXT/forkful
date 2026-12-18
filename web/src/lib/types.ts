// Shapes returned by the Spring Boot API (money arrives as decimal strings).
export type Role = "CUSTOMER" | "OWNER" | "ADMIN";

export type User = { id: string; email: string; fullName: string; role: Role };

export type RestaurantSummary = {
  id: string;
  slug: string;
  name: string;
  cuisine: string;
  description: string;
  imageUrl: string | null;
  open: boolean;
  prepMinutes: number;
  deliveryFee: string;
  rating: string | null;
  ratingCount: number;
};

export type MenuItem = {
  id: string;
  category: string;
  name: string;
  description: string;
  price: string;
  imageUrl: string | null;
  available: boolean;
};

export type RestaurantDetail = {
  restaurant: RestaurantSummary;
  address: string;
  menu: { category: string; items: MenuItem[] }[];
};

export type Page<T> = { items: T[]; page: number; size: number; totalItems: number; totalPages: number };

export type CartLine = {
  menuItemId: string;
  name: string;
  unitPrice: string;
  quantity: number;
  lineTotal: string;
  available: boolean;
};

export type Cart = {
  restaurant: { id: string; slug: string; name: string; open: boolean } | null;
  lines: CartLine[];
  subtotal: string;
  deliveryFee: string;
  tax: string;
  total: string;
  itemCount: number;
};

export type OrderStatus = "PLACED" | "ACCEPTED" | "PREPARING" | "READY" | "COMPLETED" | "REJECTED" | "CANCELLED";

export type Order = {
  id: string;
  restaurant: { id: string; slug: string; name: string };
  customerId: string;
  status: OrderStatus;
  items: { menuItemId: string; name: string; unitPrice: string; quantity: number; lineTotal: string }[];
  subtotal: string;
  deliveryFee: string;
  tax: string;
  total: string;
  deliveryAddress: string;
  note: string | null;
  createdAt: string;
  updatedAt: string;
  history: { status: OrderStatus; at: string }[];
  allowedTransitions: OrderStatus[];
  reviewed: boolean;
};

export type OrderEvent = {
  eventId: string;
  type: "OrderPlaced" | "OrderStatusChanged";
  orderId: string;
  restaurantId: string;
  customerId: string;
  status: OrderStatus;
  previousStatus: OrderStatus | null;
  total: string;
  occurredAt: string;
};

export type Review = { id: string; author: string; rating: number; comment: string; createdAt: string };
