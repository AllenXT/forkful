"use client";
import { useMutation, useQueryClient } from "@tanstack/react-query";
import { Plus } from "lucide-react";
import { useRouter } from "next/navigation";
import { toast } from "sonner";
import { api, ApiError } from "@/lib/api";
import { useAuth } from "@/lib/auth";
import type { Cart } from "@/lib/types";

export function AddToCart({ itemId, itemName, slug }: { itemId: string; itemName: string; slug: string }) {
  const { user } = useAuth();
  const router = useRouter();
  const qc = useQueryClient();
  const add = useMutation({
    mutationFn: async (replace: boolean) => {
      const cart = qc.getQueryData<Cart>(["cart"]) ?? (await api<Cart>("/cart"));
      const current = cart.lines.find((l) => l.menuItemId === itemId)?.quantity ?? 0;
      return api<Cart>(`/cart/items/${itemId}${replace ? "?replace=true" : ""}`, {
        method: "PUT",
        body: { quantity: current + 1 },
      });
    },
    onSuccess: (cart) => {
      qc.setQueryData(["cart"], cart);
      toast.success(`Added ${itemName}`);
    },
    onError: (err, replace) => {
      if (err instanceof ApiError && err.code === "different_restaurant" && !replace) {
        if (confirm(`${err.message}\nThis will remove the items already in your cart.`)) add.mutate(true);
        return;
      }
      toast.error(err.message);
    },
  });

  if (user && user.role !== "CUSTOMER") return null;
  return (
    <button
      aria-label={`Add ${itemName} to cart`}
      disabled={add.isPending}
      onClick={() => (user ? add.mutate(false) : router.push(`/login?next=/r/${slug}`))}
      className="absolute -right-2 -bottom-2 flex h-9 w-9 items-center justify-center rounded-full bg-white text-stone-900 shadow-md ring-1 ring-stone-200 hover:bg-orange-600 hover:text-white disabled:opacity-50"
    >
      <Plus className="h-5 w-5" />
    </button>
  );
}
