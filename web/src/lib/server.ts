import "server-only";
import { cacheLife, cacheTag } from "next/cache";
import type { Page, RestaurantDetail, RestaurantSummary, Review } from "./types";

// Server Components call Spring directly (no browser, no proxy hop).
const BACKEND = process.env.BACKEND_URL ?? "http://localhost:8080";

async function get<T>(path: string): Promise<T | null> {
  const res = await fetch(`${BACKEND}/api${path}`);
  if (res.status === 404) return null;
  if (!res.ok) throw new Error(`GET ${path} failed: ${res.status}`);
  return res.json();
}

/**
 * Public catalog data is cached by Next.js for a few seconds ("use cache" +
 * cacheLife), on top of Spring's Redis cache: popular pages render without a
 * round trip, and menu edits still show up almost immediately.
 */
export async function listRestaurants(q: string, cuisine: string, page: number) {
  "use cache";
  cacheLife("seconds");
  cacheTag("restaurants");
  const params = new URLSearchParams({ page: String(page) });
  if (q) params.set("q", q);
  if (cuisine) params.set("cuisine", cuisine);
  return (await get<Page<RestaurantSummary>>(`/restaurants?${params}`))!;
}

export async function listCuisines() {
  "use cache";
  cacheLife("minutes");
  return (await get<string[]>("/restaurants/cuisines")) ?? [];
}

export async function getRestaurant(slug: string) {
  "use cache";
  cacheLife("seconds");
  cacheTag(`restaurant:${slug}`);
  return get<RestaurantDetail>(`/restaurants/${encodeURIComponent(slug)}`);
}

export async function getReviews(slug: string) {
  "use cache";
  cacheLife("seconds");
  return (await get<Page<Review>>(`/restaurants/${encodeURIComponent(slug)}/reviews`))?.items ?? [];
}
