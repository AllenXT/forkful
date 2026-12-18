"use client";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useSearchParams } from "next/navigation";
import { Suspense } from "react";
import { toast } from "sonner";
import { RequireRole } from "@/components/require-role";
import { Button, Card, Field } from "@/components/ui";
import { api } from "@/lib/api";
import { money } from "@/lib/format";
import type { MenuItem } from "@/lib/types";

export default function MenuEditorPage() {
  return (
    <RequireRole role="OWNER">
      <Suspense>
        <MenuEditor />
      </Suspense>
    </RequireRole>
  );
}

function MenuEditor() {
  const restaurantId = useSearchParams().get("r") ?? "";
  const qc = useQueryClient();
  const key = ["owner-menu", restaurantId];
  const menu = useQuery({ queryKey: key, queryFn: () => api<MenuItem[]>(`/owner/restaurants/${restaurantId}/menu`), enabled: !!restaurantId });
  const save = useMutation({
    mutationFn: (item: Omit<MenuItem, "id"> & { id?: string }) =>
      api<MenuItem>(`/owner/restaurants/${restaurantId}/menu${item.id ? `/${item.id}` : ""}`, { method: item.id ? "PUT" : "POST", body: item }),
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: key });
      toast.success("Menu updated");
    },
    onError: (e) => toast.error(e.message),
  });

  return (
    <div className="mx-auto mt-8 max-w-3xl space-y-6">
      <h1 className="text-2xl font-bold">Menu</h1>
      <Card>
        <ul className="divide-y divide-stone-100">
          {(menu.data ?? []).map((m) => (
            <li key={m.id} className="flex items-center gap-4 py-3">
              <div className="flex-1">
                <p className="font-medium">{m.name} <span className="text-xs text-stone-400">{m.category}</span></p>
                <p className="text-sm text-stone-500">{money(m.price)}</p>
              </div>
              <label className="flex items-center gap-2 text-sm">
                <input type="checkbox" checked={m.available} onChange={() => save.mutate({ ...m, available: !m.available })} />
                Available
              </label>
            </li>
          ))}
        </ul>
      </Card>
      <Card>
        <h2 className="mb-4 font-bold">Add a dish</h2>
        <form
          action={(f) => save.mutate({ category: String(f.get("category")), name: String(f.get("name")), description: String(f.get("description") ?? ""), price: String(f.get("price")), imageUrl: null, available: true })}
          className="grid gap-4 sm:grid-cols-2"
        >
          <Field label="Name" name="name" required />
          <Field label="Category" name="category" required placeholder="Mains" />
          <Field label="Price" name="price" type="number" step="0.01" min="0" required />
          <Field label="Description" name="description" />
          <Button type="submit" className="sm:col-span-2">Add to menu</Button>
        </form>
      </Card>
    </div>
  );
}
