import { screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { afterEach, expect, it, vi } from "vitest";

import { renderWithQuery } from "@/test/render";

import { ReportList } from "./report-list";

afterEach(() => vi.unstubAllGlobals());

const REPORT = {
  id: "0199f0a0-0000-7000-8000-000000000001",
  reporterNickname: "방장",
  reportedId: "0199f0a0-0000-7000-8000-000000000002",
  reportedNickname: "친구",
  reason: "ABUSE",
  detail: "자꾸 그래요",
  reportedAt: "2027-01-01T00:00:00Z",
  message: { text: "나쁜 말", sentAt: "2027-01-01T00:00:00Z", photo: false },
};

it("물어본 뒤에만 처리하고, 마친 신고는 목록에서 사라진다", async () => {
  let reports = [REPORT];
  const changes: string[] = [];
  vi.stubGlobal("fetch", (url: string, init?: RequestInit) => {
    if (!init?.method) return Promise.resolve(Response.json({ reports, nextCursor: null }));
    changes.push(`${init.method} ${url}`);
    if (!url.endsWith("/message")) reports = [];
    return Promise.resolve(new Response(null, { status: 204 }));
  });
  const confirm = vi.fn(() => false);
  vi.stubGlobal("confirm", confirm);
  renderWithQuery(<ReportList />);

  expect(await screen.findByText("나쁜 말")).toBeInTheDocument();
  await userEvent.click(screen.getByRole("button", { name: "메시지 지우기" }));
  expect(confirm).toHaveBeenCalled();
  expect(changes).toEqual([]);

  confirm.mockReturnValue(true);
  await userEvent.click(screen.getByRole("button", { name: "메시지 지우기" }));
  expect(await screen.findByText("메시지를 지웠어요.")).toBeInTheDocument();
  await userEvent.click(screen.getByRole("button", { name: "처리 끝" }));
  await waitFor(() => expect(screen.getByText("처리할 신고가 없어요.")).toBeInTheDocument());
  const path = `DELETE /api/operator/reports/${REPORT.id}`;
  expect(changes).toEqual([`${path}/message`, path]);
});
