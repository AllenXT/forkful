import { Clock, MapPin, Star } from "lucide-react";
import type { Metadata } from "next";
import { notFound } from "next/navigation";
import { Suspense } from "react";
import { CuisineArt, DishArt } from "@/components/art";
import { AddToCart } from "@/components/add-to-cart";
import { money, timeAgo } from "@/lib/format";
import { getRestaurant, getReviews } from "@/lib/server";

type Params = Promise<{ slug: string }>;

export async function generateMetadata({ params }: { params: Params }): Promise<Metadata> {
  const detail = await getRestaurant((await params).slug);
  if (!detail) return { title: "Restaurant not found" };
  return { title: detail.restaurant.name, description: detail.restaurant.description };
}

export default function RestaurantPage({ params }: { params: Params }) {
  return (
    <Suspense fallback={<div className="mt-8 h-64 animate-pulse rounded-3xl bg-stone-200" />}>
      <Restaurant params={params} />
    </Suspense>
  );
}

async function Restaurant({ params }: { params: Params }) {
  const { slug } = await params;
  const [detail, reviews] = await Promise.all([getRestaurant(slug), getReviews(slug)]);
  if (!detail) notFound();
  const r = detail.restaurant;

  return (
    <article className="pt-6">
      <header className="overflow-hidden rounded-3xl border border-stone-200 bg-white">
        <CuisineArt cuisine={r.cuisine} className="h-44" size="text-7xl" />
        <div className="p-6">
          <h1 className="text-3xl font-extrabold">{r.name}</h1>
          <p className="mt-1 text-stone-600">{r.description}</p>
          <p className="mt-3 flex flex-wrap items-center gap-4 text-sm text-stone-600">
            {r.rating && (
              <span className="flex items-center gap-1"><Star className="h-4 w-4 fill-amber-400 text-amber-400" /> {r.rating} ({r.ratingCount})</span>
            )}
            <span className="flex items-center gap-1"><Clock className="h-4 w-4" /> {r.prepMinutes} min</span>
            <span className="flex items-center gap-1"><MapPin className="h-4 w-4" /> {detail.address}</span>
            <span>{money(r.deliveryFee)} delivery</span>
            {!r.open && <span className="rounded-full bg-red-100 px-2 py-0.5 font-semibold text-red-700">Closed now</span>}
          </p>
        </div>
      </header>

      {detail.menu.map((section) => (
        <section key={section.category} className="mt-10">
          <h2 className="mb-4 text-xl font-bold">{section.category}</h2>
          <ul className="grid gap-4 md:grid-cols-2">
            {section.items.map((item) => (
              <li key={item.id} className={`flex gap-4 rounded-2xl border border-stone-200 bg-white p-4 ${item.available ? "" : "opacity-50"}`}>
                <div className="min-w-0 flex-1">
                  <h3 className="font-semibold">{item.name}</h3>
                  {item.description && <p className="mt-1 line-clamp-2 text-sm text-stone-500">{item.description}</p>}
                  <p className="mt-2 font-semibold">{money(item.price)}</p>
                  {!item.available && <p className="text-sm text-red-600">Sold out</p>}
                </div>
                <div className="relative shrink-0">
                  <DishArt name={item.name} cuisine={r.cuisine} className="h-24 w-24" />
                  {item.available && r.open && <AddToCart itemId={item.id} itemName={item.name} slug={r.slug} />}
                </div>
              </li>
            ))}
          </ul>
        </section>
      ))}

      <section className="mt-12">
        <h2 className="mb-4 text-xl font-bold">Reviews</h2>
        {reviews.length === 0 ? (
          <p className="text-stone-500">No reviews yet.</p>
        ) : (
          <ul className="space-y-3">
            {reviews.map((rv) => (
              <li key={rv.id} className="rounded-2xl border border-stone-200 bg-white p-4">
                <p className="flex items-center gap-2 text-sm">
                  <span className="font-semibold">{rv.author}</span>
                  <span className="text-amber-500" aria-label={`${rv.rating} out of 5`}>{"★".repeat(rv.rating)}{"☆".repeat(5 - rv.rating)}</span>
                  <span className="text-stone-400">{timeAgo(rv.createdAt)}</span>
                </p>
                {rv.comment && <p className="mt-1 text-stone-700">{rv.comment}</p>}
              </li>
            ))}
          </ul>
        )}
      </section>
    </article>
  );
}
