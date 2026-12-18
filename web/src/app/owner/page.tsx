"use client";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { BellRing, Pencil } from "lucide-react";
import Link from "next/link";
import { toast } from "sonner";
import { RequireRole } from "@/components/require-role";
import { Button } from "@/components/ui";
import { api } from "@/lib/api";
import { ACTION_LABEL, money, timeAgo } from "@/lib/format";
import { useOrderEvents } from "@/lib/realtime";
import type { Order, OrderStatus, RestaurantSummary } from "@/lib/types";

const COLUMNS: { status: OrderStatus; title: string }[] = [
  { status: "PLACED", title: "New" },
  { status: "ACCEPTED", title: "Accepted" },
  { status: "PREPARING", title: "Cooking" },
  { status: "READY", title: "Ready" },
];

export default function KitchenPage() {
  return (
    <RequireRole role="OWNER">
      <Kitchen />
    </RequireRole>
  );
}

/** One live subscription per restaurant the owner runs. */
function KitchenFeed({ restaurantId }: { restaurantId: string }) {
  const qc = useQueryClient();
  useOrderEvents(`/topic/restaurants/${restaurantId}/orders`, (e) => {
    qc.invalidateQueries({ queryKey: ["kitchen"] });
    if (e.type === "OrderPlaced") toast("New order!", { icon: <BellRing className="h-4 w-4" />, description: money(e.total) });
    if (e.status === "CANCELLED") toast.warning(`Order #${e.orderId.slice(0, 8)} was cancelled by the customer`);
  });
  return null;
}

function Kitchen() {
  const qc = useQueryClient();
  const restaurants = useQuery({ queryKey: ["mine"], queryFn: () => api<RestaurantSummary[]>("/owner/restaurants") });
  const orders = useQuery({ queryKey: ["kitchen"], queryFn: () => api<Order[]>("/owner/orders?active=true") });

  const toggleOpen = useMutation({
    mutationFn: (r: RestaurantSummary) => api(`/owner/restaurants/${r.id}`, { method: "PATCH", body: { open: !r.open } }),
    onSuccess: () => qc.invalidateQueries({ queryKey: ["mine"] }),
  });
  const move = useMutation({
    mutationFn: ({ id, status }: { id: string; status: OrderStatus }) =>
      api<Order>(`/orders/${id}/status`, { method: "POST", body: { status } }),
    onSettled: () => qc.invalidateQueries({ queryKey: ["kitchen"] }),
    onError: (e) => toast.error(e.message), // e.g. 409 if a colleague moved it first
  });

  const mine = restaurants.data ?? [];
  const names = new Map(mine.map((r) => [r.id, r.name]));
  return (
    <div className="mt-8">
      {mine.map((r) => <KitchenFeed key={r.id} restaurantId={r.id} />)}
      <div className="mb-6 flex flex-wrap items-center gap-3">
        <h1 className="mr-auto text-2xl font-bold">Kitchen</h1>
        {mine.map((r) => (
          <div key={r.id} className="flex items-center gap-2 rounded-full border border-stone-200 bg-white py-1 pr-1 pl-4 text-sm">
            <span className="font-semibold">{r.name}</span>
            <button onClick={() => toggleOpen.mutate(r)} aria-pressed={r.open} className={`rounded-full px-3 py-1 font-semibold ${r.open ? "bg-emerald-100 text-emerald-800" : "bg-stone-200 text-stone-600"}`}>
              {r.open ? "Open" : "Closed"}
            </button>
            <Link href={`/owner/menu?r=${r.id}`} aria-label={`Edit ${r.name} menu`} className="rounded-full p-1.5 hover:bg-stone-100"><Pencil className="h-4 w-4" /></Link>
          </div>
        ))}
      </div>
      {mine.length === 0 && !restaurants.isLoading && <p className="text-stone-500">You don&apos;t run any restaurants yet.</p>}
      <div className="grid gap-4 md:grid-cols-4">
        {COLUMNS.map((col) => {
          const list = (orders.data ?? []).filter((o) => o.status === col.status);
          return (
            <section key={col.status} aria-label={col.title} className="rounded-2xl bg-stone-100 p-3">
              <h2 className="mb-3 flex justify-between px-1 text-sm font-bold uppercase tracking-wide text-stone-500">
                {col.title} <span>{list.length}</span>
              </h2>
              <ul className="space-y-3">
                {list.map((o) => (
                  <li key={o.id} className="rounded-xl bg-white p-3 shadow-sm" data-testid="kitchen-order">
                    <p className="flex justify-between text-xs text-stone-500">
                      <span>#{o.id.slice(0, 8)} · {names.get(o.restaurant.id)}</span><span>{timeAgo(o.createdAt)}</span>
                    </p>
                    <ul className="my-2 text-sm">
                      {o.items.map((i) => <li key={i.menuItemId}><b>{i.quantity}×</b> {i.name}</li>)}
                    </ul>
                    {o.note && <p className="mb-2 rounded bg-amber-50 px-2 py-1 text-xs text-amber-900">“{o.note}”</p>}
                    <p className="mb-2 text-sm font-semibold">{money(o.total)}</p>
                    <div className="flex flex-wrap gap-2">
                      {o.allowedTransitions.map((s) => (
                        <Button key={s} variant={s === "REJECTED" ? "danger" : "dark"} className="px-3 py-1.5 text-xs" disabled={move.isPending} onClick={() => move.mutate({ id: o.id, status: s })}>
                          {ACTION_LABEL[s]}
                        </Button>
                      ))}
                    </div>
                  </li>
                ))}
              </ul>
            </section>
          );
        })}
      </div>
    </div>
  );
}
