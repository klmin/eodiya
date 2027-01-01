import { screen } from "@testing-library/react";
import { afterEach, expect, it, vi } from "vitest";

import { renderWithQuery } from "@/test/render";

import { UsageStats } from "./usage-stats";

afterEach(() => vi.unstubAllGlobals());

it("두 서비스의 수를 같은 날끼리 모은다", async () => {
  const bodies: Record<string, object> = {
    "/api/operator/member-stats": {
      members: 1234,
      suspended: 1,
      joined: [
        { date: "2027-01-01", count: 5 },
        { date: "2026-12-31", count: 0 },
      ],
    },
    "/api/operator/chat-stats": {
      days: [
        { date: "2027-01-01", messages: 30, senders: 4, rooms: 2 },
        { date: "2026-12-31", messages: 0, senders: 0, rooms: 0 },
      ],
    },
  };
  vi.stubGlobal("fetch", (url: string) => Promise.resolve(Response.json(bodies[url])));
  renderWithQuery(<UsageStats />);

  expect(await screen.findByText("회원 1,234명, 이용이 막힌 계정 1개")).toBeInTheDocument();
  expect(screen.getByRole("row", { name: "1월 1일 (금) 5 4 2 30" })).toBeInTheDocument();
  expect(screen.getByRole("row", { name: "12월 31일 (목) 0 0 0 0" })).toBeInTheDocument();
});
