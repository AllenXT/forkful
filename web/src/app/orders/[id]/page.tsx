"use client";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { Radio } from "lucide-react";
import Link from "next/link";
import { Suspense, use, useState } from "react";
import { toast } from "sonner";
import { RequireRole } from "@/components/require-role";
import { StatusBadge, Timeline } from "@/components/status";
import { Button, Card } from "@/components/ui";
import { api } from "@/lib/api";
import { money, STATUS_LABEL } from "@/lib/format";
import { useOrderEvents } from "@/lib/realtime";
import type { Order } from "@/lib/types";

export default function OrderPage({ params }: { params: Promise<{ id: string }> }) {
  // Route params are request-time data: read them behind a Suspense boundary
  // so the static shell can be prerendered and streamed immediately.
  return (
    <RequireRole role="CUSTOMER">
      <Suspense fallback={<p className="mt-16 text-center text-stone-400">Loading…</p>}>
        <OrderFromParams params={params} />
      </Suspense>
    </RequireRole>
  );
}

function OrderFromParams({ params }: { params: Promise<{ id: string }> }) {
  return <OrderDetail id={use(params).id} />;
}

function OrderDetail({ id }: { id: string }) {
  const qc = useQueryClient();
  const order = useQuery({ queryKey: ["order", id], queryFn: () => api<Order>(`/orders/${id}`) });

  // Live updates: the kitchen's moves arrive over WebSocket within moments.
  useOrderEvents("/user/queue/orders", (e) => {
    if (e.orderId !== id) return;
    qc.invalidateQueries({ queryKey: ["order", id] });
    qc.invalidateQueries({ queryKey: ["orders"] });
    if (e.type === "OrderStatusChanged") toast(STATUS_LABEL[e.status]);
  });

  const cancel = useMutation({
    mutationFn: () => api<Order>(`/orders/${id}/status`, { method: "POST", body: { status: "CANCELLED" } }),
    onSuccess: (o) => qc.setQueryData(["order", id], o),
    onError: (e) => toast.error(e.message),
  });

  if (order.isLoading) return <p className="mt-16 text-center text-stone-400">Loading…</p>;
  if (!order.data) return <p className="mt-16 text-center text-stone-500">Order not found.</p>;
  const o = order.data;

  return (
    <div className="mx-auto mt-8 grid max-w-4xl gap-6 md:grid-cols-[1fr_320px]">
      <Card>
        <div className="mb-6 flex items-center justify-between gap-4">
          <div>
            <h1 className="text-2xl font-bold">Order from <Link href={`/r/${o.restaurant.slug}`} className="hover:underline">{o.restaurant.name}</Link></h1>
            <p className="text-sm text-stone-500">#{o.id.slice(0, 8)} · to {o.deliveryAddress}</p>
          </div>
          <StatusBadge status={o.status} />
        </div>
        <Timeline order={o} />
        <p className="mt-6 flex items-center gap-2 text-xs text-stone-400"><Radio className="h-3.5 w-3.5" /> Updates live</p>
        {o.allowedTransitions.includes("CANCELLED") && (
          <Button variant="danger" className="mt-6" disabled={cancel.isPending} onClick={() => confirm("Cancel this order? You will be refunded.") && cancel.mutate()}>
            Cancel order
          </Button>
        )}
        {o.status === "COMPLETED" && !o.reviewed && <ReviewForm orderId={o.id} />}
      </Card>
      <Card className="h-fit">
        <h2 className="mb-3 font-bold">Receipt</h2>
        <ul className="space-y-2 text-sm">
          {o.items.map((i) => (
            <li key={i.menuItemId} className="flex justify-between gap-2">
              <span>{i.quantity} × {i.name}</span><span className="tabular-nums">{money(i.lineTotal)}</span>
            </li>
          ))}
        </ul>
        <dl className="mt-4 space-y-1 border-t border-stone-100 pt-3 text-sm text-stone-600">
          {[["Subtotal", o.subtotal], ["Delivery", o.deliveryFee], ["Tax", o.tax]].map(([k, v]) => (
            <div key={k} className="flex justify-between"><dt>{k}</dt><dd className="tabular-nums">{money(v)}</dd></div>
          ))}
          <div className="flex justify-between pt-1 text-base font-bold text-stone-900"><dt>Total</dt><dd className="tabular-nums">{money(o.total)}</dd></div>
        </dl>
      </Card>
    </div>
  );
}

function ReviewForm({ orderId }: { orderId: string }) {
  const qc = useQueryClient();
  const [rating, setRating] = useState(5);
  const review = useMutation({
    mutationFn: (comment: string) => api(`/orders/${orderId}/review`, { method: "POST", body: { rating, comment } }),
    onSuccess: () => {
      toast.success("Thanks for your review!");
      qc.invalidateQueries({ queryKey: ["order", orderId] });
    },
    onError: (e) => toast.error(e.message),
  });
  return (
    <form action={(f) => review.mutate(String(f.get("comment") ?? ""))} className="mt-8 border-t border-stone-100 pt-6">
      <h2 className="mb-2 font-bold">How was it?</h2>
      <div className="mb-3 flex gap-1" role="radiogroup" aria-label="Rating">
        {[1, 2, 3, 4, 5].map((n) => (
          <button key={n} type="button" role="radio" aria-checked={rating === n} aria-label={`${n} stars`} onClick={() => setRating(n)} className={`text-3xl ${n <= rating ? "text-amber-400" : "text-stone-300"}`}>★</button>
        ))}
      </div>
      <textarea name="comment" rows={3} maxLength={1000} placeholder="Tell others what you thought (optional)" className="w-full rounded-xl border border-stone-300 p-3 text-sm outline-none focus:border-orange-500" />
      <Button type="submit" disabled={review.isPending} className="mt-3">Post review</Button>
    </form>
  );
}
