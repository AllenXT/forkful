import { expect, test, type Page } from "@playwright/test";

const PASSWORD = "forkful-demo";

async function signUpCustomer(page: Page) {
  const email = `e2e-${Date.now()}-${Math.floor(Math.random() * 1e4)}@example.com`;
  await page.goto("/register");
  await page.getByLabel("Full name").fill("E2E Diner");
  await page.getByLabel("Email").fill(email);
  await page.getByLabel("Password").fill("e2e-password");
  await page.getByRole("button", { name: "Sign up" }).click();
  await expect(page.getByRole("link", { name: /Cart, 0 items/ })).toBeVisible();
}

async function fillCart(page: Page) {
  await page.goto("/r/golden-noodle-house");
  await page.getByRole("button", { name: "Add Dan Dan Noodles to cart" }).click();
  await expect(page.getByRole("link", { name: "Cart, 1 items" })).toBeVisible();
  await page.getByRole("button", { name: "Add Dan Dan Noodles to cart" }).click();
  await page.getByRole("button", { name: "Add Scallion Pancake to cart" }).click();
  await expect(page.getByRole("link", { name: "Cart, 3 items" })).toBeVisible();
}

test("a customer orders and follows the kitchen's progress live", async ({ page, browser }) => {
  await signUpCustomer(page);
  await fillCart(page);

  await page.getByRole("link", { name: /Cart/ }).click();
  // 2 x 13.50 + 7.50 = 34.50; + 2.99 delivery + 3.02 tax (8.75%) = 40.51
  await expect(page.getByTestId("cart-total")).toHaveText("$40.51");
  await page.getByRole("button", { name: /Place order/ }).click();
  await expect(page).toHaveURL(/\/orders\//);
  await expect(page.getByText("Order placed").first()).toBeVisible();
  const orderId = page.url().split("/").pop()!.slice(0, 8);

  // The restaurant owner, in a separate browser, accepts the order...
  const ownerCtx = await browser.newContext();
  const owner = await ownerCtx.newPage();
  await owner.goto("/login?next=/owner");
  await owner.getByLabel("Email").fill("li@forkful.dev");
  await owner.getByLabel("Password").fill(PASSWORD);
  await owner.getByRole("button", { name: "Log in" }).click();
  const card = owner.getByTestId("kitchen-order").filter({ hasText: `#${orderId}` });
  await card.getByRole("button", { name: "Accept" }).click();
  await card.getByRole("button", { name: "Start cooking" }).click();

  // ...and the customer's page updates over WebSocket without a reload.
  const progress = page.getByRole("list", { name: "Order progress" });
  await expect(progress.locator('[aria-current="step"]')).toContainText("Being prepared", { timeout: 15_000 });
  await expect(page.getByRole("button", { name: "Cancel order" })).toBeHidden();
  await ownerCtx.close();
});

test("a declined card keeps the cart and shows the reason", async ({ page }) => {
  await signUpCustomer(page);
  await fillCart(page);
  await page.goto("/cart");
  await page.getByLabel("Card that gets declined").check();
  await page.getByRole("button", { name: /Place order/ }).click();
  await expect(page.getByText("Your card was declined.")).toBeVisible();
  await expect(page).toHaveURL(/\/cart$/);
  await expect(page.getByTestId("cart-total")).toHaveText("$40.51");
});

test("customers can cancel before the kitchen accepts", async ({ page }) => {
  await signUpCustomer(page);
  await fillCart(page);
  await page.goto("/cart");
  await page.getByRole("button", { name: /Place order/ }).click();
  page.once("dialog", (d) => d.accept());
  await page.getByRole("button", { name: "Cancel order" }).click();
  await expect(page.getByText("Cancelled").first()).toBeVisible();
});

test("the session survives a page reload", async ({ page }) => {
  await signUpCustomer(page);
  await page.reload();
  await expect(page.getByText("E2E Diner")).toBeVisible();
});
