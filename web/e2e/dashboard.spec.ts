import { expect, type Page, test } from "@playwright/test";

/** The dev server's control port plays the game's part (see DevApiServer). */
const control = "http://127.0.0.1:25586";

/** Logs in like a player: read the code from the page, "type" /uplink link <code> in game. */
async function logIn(page: Page, player = "Jopo_JP") {
  await page.goto("/");
  const code = page.locator("span.font-mono").first();
  await expect(code).toHaveText(/^[A-Z2-9]{6}$/);
  const response = await page.request.post(`${control}/link?code=${await code.textContent()}&name=${player}`);
  expect(await response.text()).toContain("LinkSucceeded");
  await expect(page.getByRole("heading", { level: 1 })).toHaveText(
    /running smoothly|under strain|struggling/i,
    {
      timeout: 15_000,
    },
  );
}

test("login by code shows the live dashboard and updates without reloading", async ({ page }) => {
  await logIn(page);

  // Data: the health board and numbers from the event stream.
  await expect(page.getByRole("listitem").filter({ hasText: /^Tick/ })).toBeVisible();
  await expect(page.getByText(/TPS · .* ms per tick · \d+ of 20 players online/)).toBeVisible();

  // Live update over SSE: a dimension starts to lag; the next event changes the verdict.
  await page.request.post(`${control}/lag?ms=31.4`);
  await expect(page.getByRole("heading", { level: 1 })).toHaveText("The server is under strain", {
    timeout: 15_000,
  });
  await expect(page.getByText(/31\.4 ms per tick, uses a large part of the tick/)).toBeVisible();
  await page.request.post(`${control}/lag?ms=8.5`);
  await expect(page.getByRole("heading", { level: 1 })).toHaveText("Everything is running smoothly", {
    timeout: 15_000,
  });
});

test("a player joining shows up on the players page", async ({ page }) => {
  await logIn(page);
  await page.getByRole("link", { name: "Players" }).filter({ visible: true }).first().click();
  await expect(page.getByRole("heading", { name: "Players" })).toBeVisible();

  const name = `Guest${Date.now() % 100000}`;
  await page.request.post(`${control}/players?add=${name}`);
  await expect(page.getByRole("cell", { name })).toBeVisible({ timeout: 15_000 });
  await page.request.post(`${control}/players?remove=${name}`);
});

test("logging out returns to the login page", async ({ page }) => {
  await logIn(page);
  await page.getByRole("button", { name: /log out/i }).click();
  await expect(page.getByText("/uplink link")).toBeVisible();
  await page.reload();
  await expect(page.getByText("/uplink link")).toBeVisible();
});

test("the Flux page shows only the networks a player may see, with history charts", async ({ page }) => {
  await logIn(page, "Alex");
  await page.getByRole("link", { name: "Flux" }).filter({ visible: true }).first().click();
  await expect(page.getByRole("heading", { name: "Flux", level: 1 })).toBeVisible();

  // Alex is no member anywhere: only the public network is listed, never the private ones.
  await expect(page.getByRole("button", { name: "Spawn grid" })).toBeVisible();
  await expect(page.getByText("Main base")).toHaveCount(0);
  await expect(page.getByText("Steve's vault")).toHaveCount(0);

  // History of the selected network, with a table view that does not depend on the canvas.
  await expect(page.getByRole("figure", { name: /Energy flow \(FE\/t\)/ })).toBeVisible();
  await page.getByText("Show as table").first().click();
  await expect(page.getByRole("columnheader", { name: "Input" }).last()).toBeVisible();
});

test("Uplink admins see every Flux network, marked as such", async ({ page }) => {
  await logIn(page);
  await page.goto("/flux");
  await expect(page.getByRole("button", { name: "Steve's vault" })).toBeVisible();
  await expect(page.getByText("Visible as Uplink admin").filter({ visible: true }).first()).toBeVisible();
});
