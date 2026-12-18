import { Check, X } from "lucide-react";
import { clsx } from "clsx";
import { PROGRESS, STATUS_LABEL, timeAgo } from "@/lib/format";
import type { Order, OrderStatus } from "@/lib/types";

const BADGE: Record<OrderStatus, string> = {
  PLACED: "bg-sky-100 text-sky-800",
  ACCEPTED: "bg-indigo-100 text-indigo-800",
  PREPARING: "bg-amber-100 text-amber-800",
  READY: "bg-emerald-100 text-emerald-800",
  COMPLETED: "bg-stone-200 text-stone-700",
  REJECTED: "bg-red-100 text-red-700",
  CANCELLED: "bg-red-100 text-red-700",
};

export function StatusBadge({ status }: { status: OrderStatus }) {
  return <span className={clsx("rounded-full px-2.5 py-0.5 text-xs font-semibold", BADGE[status])}>{STATUS_LABEL[status]}</span>;
}

/** Progress through the kitchen, with the time each step happened. */
export function Timeline({ order }: { order: Order }) {
  const when = new Map(order.history.map((h) => [h.status, h.at]));
  if (order.status === "REJECTED" || order.status === "CANCELLED") {
    return (
      <p className="flex items-center gap-2 font-semibold text-red-600">
        <X className="h-5 w-5" /> {STATUS_LABEL[order.status]}
      </p>
    );
  }
  const current = PROGRESS.indexOf(order.status);
  return (
    <ol className="space-y-4" aria-label="Order progress">
      {PROGRESS.map((s, i) => {
        const done = i <= current;
        return (
          <li key={s} className="flex items-center gap-3" aria-current={i === current ? "step" : undefined}>
            <span className={clsx("flex h-7 w-7 items-center justify-center rounded-full", done ? "bg-orange-600 text-white" : "bg-stone-200 text-stone-400", i === current && "ring-4 ring-orange-100")}>
              {done ? <Check className="h-4 w-4" /> : i + 1}
            </span>
            <span className={clsx(done ? "font-semibold" : "text-stone-400")}>{STATUS_LABEL[s]}</span>
            {when.get(s) && <span className="text-sm text-stone-400">{timeAgo(when.get(s)!)}</span>}
          </li>
        );
      })}
    </ol>
  );
}
