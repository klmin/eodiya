import { screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { afterEach, beforeEach, expect, it, vi } from "vitest";

import { ApiError } from "@/lib/api/client";
import { logoutOthers, withdraw } from "@/lib/api/members";
import { goTo } from "@/lib/go-to";
import { renderWithQuery } from "@/test/render";

import { LogoutOthers } from "./logout-others";
import { WithdrawForm } from "./withdraw-form";

vi.mock("@/lib/api/members", () => ({
  meKey: ["me"],
  logoutOthers: vi.fn(),
  withdraw: vi.fn(),
}));

vi.mock("@/lib/go-to", () => ({ goTo: vi.fn() }));

beforeEach(() => {
  vi.mocked(goTo).mockReset();
  vi.mocked(logoutOthers).mockReset().mockResolvedValue();
  vi.mocked(withdraw).mockReset().mockResolvedValue();
});
afterEach(() => {
  vi.restoreAllMocks();
});

it("다른 기기만 로그아웃한다", async () => {
  renderWithQuery(<LogoutOthers />);
  await userEvent.click(screen.getByRole("button", { name: "다른 기기 모두 로그아웃" }));

  expect(await screen.findByText("다른 기기를 모두 로그아웃했어요.")).toBeInTheDocument();
  expect(logoutOthers).toHaveBeenCalledTimes(1);
});

it("확인해야만 탈퇴하고, 끝나면 처음 화면을 새로 연다", async () => {
  const confirm = vi.spyOn(window, "confirm").mockReturnValue(false);
  renderWithQuery(<WithdrawForm />, { route: "/account" });
  const button = screen.getByRole("button", { name: "탈퇴하기" });
  await userEvent.click(button);
  expect(withdraw).not.toHaveBeenCalled();
  expect(goTo).not.toHaveBeenCalled();

  confirm.mockReturnValue(true);
  await userEvent.click(button);
  await vi.waitFor(() => expect(goTo).toHaveBeenCalledWith("/"));
});

it("탈퇴하지 못하면 이유를 보여 주고 그대로 있는다", async () => {
  vi.spyOn(window, "confirm").mockReturnValue(true);
  vi.mocked(withdraw).mockRejectedValue(new ApiError(429, "요청이 너무 많습니다."));
  renderWithQuery(<WithdrawForm />, { route: "/account" });
  await userEvent.click(screen.getByRole("button", { name: "탈퇴하기" }));

  expect(await screen.findByText("요청이 너무 많습니다.")).toBeInTheDocument();
  expect(goTo).not.toHaveBeenCalled();
});
