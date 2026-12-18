"use client";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { useState } from "react";
import { Button, Card, Field } from "@/components/ui";
import { ApiError } from "@/lib/api";
import { useAuth } from "@/lib/auth";

export default function RegisterPage() {
  const { register } = useAuth();
  const router = useRouter();
  const [role, setRole] = useState<"CUSTOMER" | "OWNER">("CUSTOMER");
  const [errors, setErrors] = useState<Record<string, string>>({});
  const [busy, setBusy] = useState(false);

  async function submit(form: FormData) {
    setBusy(true);
    setErrors({});
    try {
      const user = await register({
        email: String(form.get("email")),
        password: String(form.get("password")),
        fullName: String(form.get("fullName")),
        role,
      });
      router.push(user.role === "OWNER" ? "/owner" : "/");
    } catch (e) {
      // Field-level messages from Spring's validation map onto the inputs.
      const err = e as ApiError;
      const byField = Object.fromEntries((err.errors ?? []).map((f) => [f.field, f.message]));
      if (err.code === "email_taken") setErrors({ email: err.message });
      else setErrors(Object.keys(byField).length > 0 ? byField : { form: err.message });
      setBusy(false);
    }
  }

  return (
    <Card className="mx-auto mt-16 max-w-sm">
      <h1 className="mb-6 text-2xl font-bold">Create your account</h1>
      <div className="mb-5 grid grid-cols-2 rounded-full bg-stone-100 p-1 text-sm font-semibold" role="radiogroup" aria-label="Account type">
        {(["CUSTOMER", "OWNER"] as const).map((r) => (
          <button
            key={r}
            type="button"
            role="radio"
            aria-checked={role === r}
            onClick={() => setRole(r)}
            className={`rounded-full py-2 ${role === r ? "bg-white shadow" : "text-stone-500"}`}
          >
            {r === "CUSTOMER" ? "I'm hungry" : "I run a restaurant"}
          </button>
        ))}
      </div>
      <form action={submit} className="space-y-4">
        <Field label="Full name" name="fullName" required error={errors.fullName} />
        <Field label="Email" name="email" type="email" autoComplete="email" required error={errors.email} />
        <Field label="Password" name="password" type="password" autoComplete="new-password" minLength={8} required error={errors.password} />
        {errors.form && <p role="alert" className="text-sm text-red-600">{errors.form}</p>}
        <Button type="submit" disabled={busy} className="w-full">Sign up</Button>
      </form>
      <p className="mt-4 text-center text-sm text-stone-500">
        Have an account? <Link href="/login" className="font-semibold text-orange-600">Log in</Link>
      </p>
    </Card>
  );
}
