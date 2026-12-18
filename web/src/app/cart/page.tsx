"use client";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { Minus, Plus, ShoppingBag } from "lucide-react";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { useState } from "react";
import { toast } from "sonner";
import { RequireRole } from "@/components/require-role";
import { Button, Card, Field } from "@/components/ui";
import { api, ApiError } from "@/lib/api";
import { money } from "@/lib/format";
import type { Cart, Order } from "@/lib/types";

export default function CartPage() {
  return (
    <RequireRole role="CUSTOMER">
      <CartView />
    </RequireRole>
  );
}

function CartView() {
  const qc = useQueryClient();
  const router = useRouter();
  const cart = useQuery({ queryKey: ["cart"], queryFn: () => api<Cart>("/cart") });
  // One key per checkout attempt: a network retry reuses it, so the server
  // returns the same order instead of charging twice.
  const [idempotencyKey, setKey] = useState(() => crypto.randomUUID());
  const [card, setCard] = useState("tok_visa");

  const setQty = useMutation({
    mutationFn: ({ id, quantity }: { id: string; quantity: number }) =>
      api<Cart>(`/cart/items/${id}`, { method: "PUT", body: { quantity } }),
    onSuccess: (c) => qc.setQueryData(["cart"], c),
    onError: (e) => toast.error(e.message),
  });

  const checkout = useMutation({
    mutationFn: (form: FormData) =>
      api<Order>("/orders", {
        method: "POST",
        headers: { "Idempotency-Key": idempotencyKey },
        body: { deliveryAddress: form.get("address"), note: form.get("note"), paymentToken: card },
      }),
    onSuccess: (order) => {
      qc.invalidateQueries({ queryKey: ["cart"] });
      qc.invalidateQueries({ queryKey: ["orders"] });
      toast.success("Order placed!");
      router.push(`/orders/${order.id}`);
    },
    onError: (e) => {
      toast.error(e.message);
      // The attempt definitely failed (e.g. declined card): the next try is a new attempt.
      if (e instanceof ApiError && e.status < 500) setKey(crypto.randomUUID());
      qc.invalidateQueries({ queryKey: ["cart"] });
    },
  });

  if (cart.isLoading) return <p className="mt-16 text-center text-stone-400">Loading…</p>;
  const c = cart.data;
  if (!c || c.lines.length === 0) {
    return (
      <div className="mt-24 flex flex-col items-center gap-3 text-center">
        <ShoppingBag className="h-12 w-12 text-stone-300" />
        <h1 className="text-xl font-bold">Your cart is empty</h1>
        <Link href="/" className="font-semibold text-orange-600">Find something delicious</Link>
      </div>
    );
  }

  return (
    <div className="mt-8 grid gap-8 lg:grid-cols-[1fr_380px]">
      <Card>
        <h1 className="text-2xl font-bold">Your order</h1>
        <p className="mb-4 text-stone-500">
          from <Link href={`/r/${c.restaurant!.slug}`} className="font-semibold text-stone-800 hover:underline">{c.restaurant!.name}</Link>
        </p>
        <ul className="divide-y divide-stone-100">
          {c.lines.map((l) => (
            <li key={l.menuItemId} className="flex items-center gap-4 py-3">
              <div className="flex-1">
                <p className="font-medium">{l.name}</p>
                <p className="text-sm text-stone-500">{money(l.unitPrice)}{!l.available && <span className="ml-2 text-red-600">Sold out</span>}</p>
              </div>
              <div className="flex items-center gap-2 rounded-full border border-stone-200 p-1">
                <button aria-label={`Remove one ${l.name}`} onClick={() => setQty.mutate({ id: l.menuItemId, quantity: l.quantity - 1 })} className="rounded-full p-1 hover:bg-stone-100"><Minus className="h-4 w-4" /></button>
                <span className="w-6 text-center tabular-nums" aria-label="Quantity">{l.quantity}</span>
                <button aria-label={`Add one ${l.name}`} onClick={() => setQty.mutate({ id: l.menuItemId, quantity: l.quantity + 1 })} className="rounded-full p-1 hover:bg-stone-100"><Plus className="h-4 w-4" /></button>
              </div>
              <p className="w-20 text-right font-medium tabular-nums">{money(l.lineTotal)}</p>
            </li>
          ))}
        </ul>
        <dl className="mt-4 space-y-1 border-t border-stone-100 pt-4 text-sm">
          {[["Subtotal", c.subtotal], ["Delivery", c.deliveryFee], ["Tax", c.tax]].map(([k, v]) => (
            <div key={k} className="flex justify-between text-stone-600"><dt>{k}</dt><dd className="tabular-nums">{money(v)}</dd></div>
          ))}
          <div className="flex justify-between pt-2 text-base font-bold"><dt>Total</dt><dd className="tabular-nums" data-testid="cart-total">{money(c.total)}</dd></div>
        </dl>
      </Card>

      <Card className="h-fit">
        <h2 className="mb-4 text-lg font-bold">Checkout</h2>
        <form action={(f) => checkout.mutate(f)} className="space-y-4">
          <Field label="Delivery address" name="address" required defaultValue="1 Market St, Apt 4" />
          <Field label="Note for the kitchen (optional)" name="note" maxLength={300} />
          <fieldset className="text-sm">
            <legend className="mb-1 font-medium text-stone-700">Payment (demo)</legend>
            {[["tok_visa", "Visa •••• 4242 (approves)"], ["tok_declined", "Card that gets declined"]].map(([v, label]) => (
              <label key={v} className="flex items-center gap-2 py-1">
                <input type="radio" name="card" checked={card === v} onChange={() => setCard(v)} /> {label}
              </label>
            ))}
          </fieldset>
          <Button type="submit" disabled={checkout.isPending || !c.restaurant!.open} className="w-full">
            {c.restaurant!.open ? `Place order · ${money(c.total)}` : "Restaurant is closed"}
          </Button>
        </form>
      </Card>
    </div>
  );
}
