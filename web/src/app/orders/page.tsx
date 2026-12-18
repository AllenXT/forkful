"use client";
import { useQuery } from "@tanstack/react-query";
import Link from "next/link";
import { RequireRole } from "@/components/require-role";
import { StatusBadge } from "@/components/status";
import { api } from "@/lib/api";
import { money, timeAgo } from "@/lib/format";
import type { Order, Page } from "@/lib/types";

export default function OrdersPage() {
  return (
    <RequireRole role="CUSTOMER">
      <OrderList />
    </RequireRole>
  );
}

function OrderList() {
  const orders = useQuery({ queryKey: ["orders"], queryFn: () => api<Page<Order>>("/orders?size=30") });
  if (orders.isLoading) return <p className="mt-16 text-center text-stone-400">Loading…</p>;
  const items = orders.data?.items ?? [];
  return (
    <div className="mx-auto mt-8 max-w-2xl">
      <h1 className="mb-6 text-2xl font-bold">Your orders</h1>
      {items.length === 0 && <p className="text-stone-500">No orders yet.</p>}
      <ul className="space-y-3">
        {items.map((o) => (
          <li key={o.id}>
            <Link href={`/orders/${o.id}`} className="flex items-center gap-4 rounded-2xl border border-stone-200 bg-white p-4 hover:border-stone-400">
              <div className="flex-1">
                <p className="font-semibold">{o.restaurant.name}</p>
                <p className="text-sm text-stone-500">
                  {o.items.reduce((n, i) => n + i.quantity, 0)} items · {timeAgo(o.createdAt)}
                </p>
              </div>
              <StatusBadge status={o.status} />
              <span className="w-20 text-right font-semibold tabular-nums">{money(o.total)}</span>
            </Link>
          </li>
        ))}
      </ul>
    </div>
  );
}
