import { render, screen } from "@testing-library/react";
import { afterEach, expect, test, vi } from "vitest";
import App from "./App";

afterEach(() => vi.unstubAllGlobals());

function answerWith(status: number, body: object) {
  vi.stubGlobal("fetch", vi.fn(async () => new Response(JSON.stringify(body), { status })));
}

async function shown() {
  await vi.waitFor(() => expect(screen.queryByText("checking")).toBeNull());
  return screen.getAllByRole("listitem").map((item) => item.textContent);
}

test("shows each service", async () => {
  answerWith(200, { status: "ok", database: "ok", aiService: "down" });
  render(<App />);
  expect(await shown()).toEqual(["Orchestratorok", "Databaseok", "AI servicedown"]);
});

test("shows what is down when the orchestrator answers 503", async () => {
  answerWith(503, { status: "down", database: "down", aiService: "ok" });
  render(<App />);
  expect(await shown()).toEqual(["Orchestratorok", "Databasedown", "AI serviceok"]);
});

test("shows everything as down when the orchestrator cannot be reached", async () => {
  answerWith(502, {});
  render(<App />);
  expect(await shown()).toEqual(["Orchestratordown", "Databasedown", "AI servicedown"]);
});
