"use client";
import { useQueryClient } from "@tanstack/react-query";
import { createContext, use, useEffect, useState, type ReactNode } from "react";
import { api, refreshSession, setSession, setSessionListener } from "./api";
import type { Role, User } from "./types";

type AuthState = {
  user: User | null;
  ready: boolean; // false until the first silent refresh finished
  login: (email: string, password: string) => Promise<User>;
  register: (input: { email: string; password: string; fullName: string; role: Role }) => Promise<User>;
  logout: () => Promise<void>;
};

const AuthContext = createContext<AuthState | null>(null);

export function AuthProvider({ children }: { children: ReactNode }) {
  const [user, setUser] = useState<User | null>(null);
  const [ready, setReady] = useState(false);
  const qc = useQueryClient();

  useEffect(() => {
    setSessionListener((s) => setUser(s?.user ?? null));
    // On page load the access token is gone (memory only); the refresh
    // cookie silently restores the session.
    refreshSession().finally(() => setReady(true));
  }, []);

  const start = async (path: string, body: unknown) => {
    const s = await api<{ accessToken: string; user: User }>(path, { method: "POST", body });
    setSession(s);
    qc.clear();
    return s.user;
  };

  const value: AuthState = {
    user,
    ready,
    login: (email, password) => start("/auth/login", { email, password }),
    register: (input) => start("/auth/register", input),
    logout: async () => {
      await api("/auth/logout", { method: "POST" }).catch(() => {});
      setSession(null);
      qc.clear();
    },
  };
  return <AuthContext value={value}>{children}</AuthContext>;
}

export function useAuth() {
  const ctx = use(AuthContext);
  if (!ctx) throw new Error("useAuth outside AuthProvider");
  return ctx;
}
