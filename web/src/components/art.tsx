import { clsx } from "clsx";

// Demo data ships without photos (no copyrighted images), so dishes and
// restaurants get a generated illustration: an emoji on a cuisine gradient.

const DISH_EMOJI: [RegExp, string][] = [
  [/noodle|ramen|japchae/i, "🍜"], [/dumpling/i, "🥟"], [/tofu|jjigae|stew|soup/i, "🍲"],
  [/rice|bibimbap|bowl/i, "🍚"], [/chicken/i, "🍗"], [/beef|bulgogi|asada|steak/i, "🥩"],
  [/pancake/i, "🥞"], [/tteok|rice cake/i, "🍢"], [/pizza|margherita|pepperoni|funghi/i, "🍕"],
  [/knot|bread|toast/i, "🥖"], [/salad|caesar|quinoa/i, "🥗"], [/tiramisu|cake|pie/i, "🍰"],
  [/burger|smash/i, "🍔"], [/fries/i, "🍟"], [/shake|smoothie|horchata/i, "🥤"], [/taco/i, "🌮"],
  [/burrito/i, "🌯"], [/guac|avocado/i, "🥑"], [/elote|corn/i, "🌽"], [/fish|seafood/i, "🐟"],
  [/tea/i, "🍵"], [/sandwich/i, "🥪"],
];

const CUISINE: Record<string, { emoji: string; from: string; to: string }> = {
  Chinese: { emoji: "🥢", from: "#fb923c", to: "#dc2626" },
  Korean: { emoji: "🍲", from: "#f472b6", to: "#e11d48" },
  Pizza: { emoji: "🍕", from: "#fbbf24", to: "#ea580c" },
  Burgers: { emoji: "🍔", from: "#facc15", to: "#b45309" },
  Mexican: { emoji: "🌮", from: "#a3e635", to: "#15803d" },
  Healthy: { emoji: "🥗", from: "#6ee7b7", to: "#0f766e" },
};
const FALLBACK = { emoji: "🍽️", from: "#cbd5e1", to: "#475569" };

export function dishEmoji(name: string) {
  return DISH_EMOJI.find(([re]) => re.test(name))?.[1] ?? "🍽️";
}

export function CuisineArt({ cuisine, className, size = "text-6xl" }: { cuisine: string; className?: string; size?: string }) {
  const c = CUISINE[cuisine] ?? FALLBACK;
  return (
    <div
      aria-hidden
      className={clsx("flex items-center justify-center", className)}
      style={{ background: `linear-gradient(135deg, ${c.from}, ${c.to})` }}
    >
      <span className={clsx(size, "drop-shadow-lg")}>{c.emoji}</span>
    </div>
  );
}

export function DishArt({ name, cuisine, className }: { name: string; cuisine: string; className?: string }) {
  const c = CUISINE[cuisine] ?? FALLBACK;
  return (
    <div
      aria-hidden
      className={clsx("flex items-center justify-center rounded-xl", className)}
      style={{ background: `linear-gradient(135deg, ${c.from}33, ${c.to}55)` }}
    >
      <span className="text-4xl">{dishEmoji(name)}</span>
    </div>
  );
}
