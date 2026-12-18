import type { OrderStatus } from "./types";

const usd = new Intl.NumberFormat("en-US", { style: "currency", currency: "USD" });
/** Money arrives as exact decimal strings; format for display only. */
export const money = (amount: string | number) => usd.format(Number(amount));

const rtf = new Intl.RelativeTimeFormat("en", { numeric: "auto" });
export function timeAgo(iso: string, now = Date.now()) {
  const secs = Math.round((new Date(iso).getTime() - now) / 1000);
  if (Math.abs(secs) < 60) return "just now";
  if (Math.abs(secs) < 3600) return rtf.format(Math.round(secs / 60), "minute");
  if (Math.abs(secs) < 86400) return rtf.format(Math.round(secs / 3600), "hour");
  return rtf.format(Math.round(secs / 86400), "day");
}

export const STATUS_LABEL: Record<OrderStatus, string> = {
  PLACED: "Order placed",
  ACCEPTED: "Accepted by the restaurant",
  PREPARING: "Being prepared",
  READY: "Ready for pickup",
  COMPLETED: "Completed",
  REJECTED: "Declined by the restaurant",
  CANCELLED: "Cancelled",
};

/** Button labels for the kitchen's next actions. */
export const ACTION_LABEL: Partial<Record<OrderStatus, string>> = {
  ACCEPTED: "Accept",
  REJECTED: "Decline",
  PREPARING: "Start cooking",
  READY: "Mark ready",
  COMPLETED: "Picked up",
  CANCELLED: "Cancel order",
};

export const PROGRESS: OrderStatus[] = ["PLACED", "ACCEPTED", "PREPARING", "READY", "COMPLETED"];
