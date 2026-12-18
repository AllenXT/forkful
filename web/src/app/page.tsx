import { Clock, Search, Star } from "lucide-react";
import Link from "next/link";
import { Suspense } from "react";
import { CuisineArt } from "@/components/art";
import { money } from "@/lib/format";
import { listCuisines, listRestaurants } from "@/lib/server";

type SearchParams = Promise<Record<string, string | string[] | undefined>>;
const one = (v: string | string[] | undefined) => (Array.isArray(v) ? v[0] : v) ?? "";

export default function Home({ searchParams }: { searchParams: SearchParams }) {
  return (
    <>
      <section className="py-10 sm:py-14">
        <h1 className="max-w-xl text-4xl font-extrabold tracking-tight sm:text-5xl">
          Good food from <span className="text-orange-600">local kitchens</span>.
        </h1>
        <p className="mt-3 max-w-lg text-stone-600">Order in a few taps and watch your order move through the kitchen live.</p>
        {/* A plain GET form: search works even before JavaScript loads. */}
        <form action="/" className="mt-6 flex max-w-xl items-center gap-2 rounded-full border border-stone-300 bg-white p-1.5 pl-4 shadow-sm">
          <Search className="h-5 w-5 text-stone-400" />
          <Suspense>
            <SearchInput searchParams={searchParams} />
          </Suspense>
          <button className="rounded-full bg-stone-900 px-5 py-2 text-sm font-semibold text-white hover:bg-stone-700">Search</button>
        </form>
      </section>
      {/* Reading searchParams is request-time work: it streams in behind this boundary. */}
      <Suspense fallback={<GridSkeleton />}>
        <Results searchParams={searchParams} />
      </Suspense>
    </>
  );
}

async function SearchInput({ searchParams }: { searchParams: SearchParams }) {
  const q = one((await searchParams).q);
  return <input name="q" defaultValue={q} placeholder="Noodles, tacos, pizza…" aria-label="Search restaurants" className="flex-1 bg-transparent py-2 outline-none" />;
}

async function Results({ searchParams }: { searchParams: SearchParams }) {
  const sp = await searchParams;
  const q = one(sp.q);
  const cuisine = one(sp.cuisine);
  const page = Number(one(sp.page)) || 0;
  const [result, cuisines] = await Promise.all([listRestaurants(q, cuisine, page), listCuisines()]);
  const href = (c: string) => `/?${new URLSearchParams({ ...(q && { q }), ...(c && { cuisine: c }) })}`;

  return (
    <>
      <div className="mb-6 flex flex-wrap gap-2" role="list" aria-label="Cuisines">
        {["", ...cuisines].map((c) => (
          <Link
            key={c || "all"}
            href={href(c)}
            role="listitem"
            aria-current={c === cuisine ? "page" : undefined}
            className={`rounded-full border px-4 py-1.5 text-sm font-medium ${
              c === cuisine ? "border-stone-900 bg-stone-900 text-white" : "border-stone-300 bg-white hover:border-stone-500"
            }`}
          >
            {c || "All"}
          </Link>
        ))}
      </div>
      {result.items.length === 0 ? (
        <p className="py-16 text-center text-stone-500">No restaurants match your search.</p>
      ) : (
        <div className="grid gap-6 sm:grid-cols-2 lg:grid-cols-3">
          {result.items.map((r) => (
            <Link key={r.id} href={`/r/${r.slug}`} className="group overflow-hidden rounded-2xl border border-stone-200 bg-white shadow-sm transition hover:-translate-y-0.5 hover:shadow-md">
              <div className="relative">
                <CuisineArt cuisine={r.cuisine} className="h-40" />
                {!r.open && <span className="absolute inset-0 flex items-center justify-center bg-black/50 font-semibold text-white">Closed</span>}
              </div>
              <div className="p-4">
                <div className="flex items-start justify-between gap-2">
                  <h2 className="font-bold group-hover:text-orange-600">{r.name}</h2>
                  {r.rating && (
                    <span className="flex items-center gap-1 rounded-full bg-stone-100 px-2 py-0.5 text-sm">
                      <Star className="h-3.5 w-3.5 fill-amber-400 text-amber-400" /> {r.rating}
                    </span>
                  )}
                </div>
                <p className="mt-1 line-clamp-1 text-sm text-stone-500">{r.description}</p>
                <p className="mt-3 flex items-center gap-3 text-sm text-stone-600">
                  <span>{r.cuisine}</span>
                  <span className="flex items-center gap-1"><Clock className="h-3.5 w-3.5" /> {r.prepMinutes} min</span>
                  <span>{Number(r.deliveryFee) === 0 ? "Free delivery" : `${money(r.deliveryFee)} delivery`}</span>
                </p>
              </div>
            </Link>
          ))}
        </div>
      )}
      {result.totalPages > 1 && (
        <nav className="mt-8 flex justify-center gap-2">
          {Array.from({ length: result.totalPages }, (_, i) => (
            <Link key={i} href={`${href(cuisine)}&page=${i}`} className={`rounded-full px-3 py-1 ${i === result.page ? "bg-stone-900 text-white" : "bg-white"}`}>
              {i + 1}
            </Link>
          ))}
        </nav>
      )}
    </>
  );
}

function GridSkeleton() {
  return (
    <div className="grid gap-6 sm:grid-cols-2 lg:grid-cols-3">
      {Array.from({ length: 6 }, (_, i) => (
        <div key={i} className="h-64 animate-pulse rounded-2xl bg-stone-200" />
      ))}
    </div>
  );
}
