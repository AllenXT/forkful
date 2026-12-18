"use client";
import { useRouter } from "next/navigation";
import { useEffect, type ReactNode } from "react";
import { useAuth } from "@/lib/auth";
import type { Role } from "@/lib/types";

/** Client-side guard for UX only; the API enforces every rule on its own. */
export function RequireRole({ role, children }: { role: Role; children: ReactNode }) {
  const { user, ready } = useAuth();
  const router = useRouter();
  useEffect(() => {
    if (ready && !user) router.replace(`/login?next=${encodeURIComponent(location.pathname)}`);
  }, [ready, user, router]);
  if (!ready || !user) return <div className="mt-16 text-center text-stone-400">Loading…</div>;
  if (user.role !== role) return <p className="mt-16 text-center text-stone-500">This page is for {role.toLowerCase()}s.</p>;
  return <>{children}</>;
}
