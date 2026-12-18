"use client";
import { useQuery } from "@tanstack/react-query";
import { ChefHat, LogOut, ReceiptText, ShoppingBag, UtensilsCrossed } from "lucide-react";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { api } from "@/lib/api";
import { useAuth } from "@/lib/auth";
import type { Cart } from "@/lib/types";

export function Header() {
  const { user, ready, logout } = useAuth();
  const router = useRouter();
  const cart = useQuery({
    queryKey: ["cart"],
    queryFn: () => api<Cart>("/cart"),
    enabled: user?.role === "CUSTOMER",
  });
  const count = cart.data?.itemCount ?? 0;

  return (
    <header className="sticky top-0 z-30 border-b border-stone-200 bg-white/90 backdrop-blur">
      <div className="mx-auto flex h-16 max-w-6xl items-center gap-4 px-4">
        <Link href="/" className="flex items-center gap-2 text-xl font-extrabold tracking-tight text-orange-600">
          <UtensilsCrossed className="h-6 w-6" /> Forkful
        </Link>
        <nav className="ml-auto flex items-center gap-2 text-sm font-medium">
          {!ready ? null : !user ? (
            <>
              <Link href="/login" className="rounded-full px-4 py-2 hover:bg-stone-100">Log in</Link>
              <Link href="/register" className="rounded-full bg-stone-900 px-4 py-2 text-white hover:bg-stone-700">Sign up</Link>
            </>
          ) : (
            <>
              {user.role === "OWNER" && (
                <Link href="/owner" className="flex items-center gap-1.5 rounded-full px-3 py-2 hover:bg-stone-100">
                  <ChefHat className="h-4 w-4" /> Kitchen
                </Link>
              )}
              {user.role === "CUSTOMER" && (
                <>
                  <Link href="/orders" className="flex items-center gap-1.5 rounded-full px-3 py-2 hover:bg-stone-100">
                    <ReceiptText className="h-4 w-4" /> Orders
                  </Link>
                  <Link
                    href="/cart"
                    aria-label={`Cart, ${count} items`}
                    className="flex items-center gap-1.5 rounded-full bg-orange-600 px-4 py-2 text-white hover:bg-orange-700"
                  >
                    <ShoppingBag className="h-4 w-4" /> {count}
                  </Link>
                </>
              )}
              <span className="hidden px-2 text-stone-500 sm:inline">{user.fullName}</span>
              <button
                aria-label="Log out"
                onClick={async () => {
                  await logout();
                  router.push("/");
                }}
                className="rounded-full p-2 hover:bg-stone-100"
              >
                <LogOut className="h-4 w-4" />
              </button>
            </>
          )}
        </nav>
      </div>
    </header>
  );
}
