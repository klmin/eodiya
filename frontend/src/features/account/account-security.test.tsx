import { screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { beforeEach, expect, it, vi } from "vitest";

import { ApiError } from "@/lib/api/client";
import { changePassword, logoutOthers } from "@/lib/api/members";
import { renderWithQuery } from "@/test/render";

import { LogoutOthers } from "./logout-others";
import { PasswordForm } from "./password-form";

vi.mock("@/features/auth/use-me", () => ({ useMe: () => ({ id: "me", email: "me@example.com" }) }));
vi.mock("@/lib/api/members", () => ({ changePassword: vi.fn(), logoutOthers: vi.fn() }));
const change = vi.mocked(changePassword);
const logout = vi.mocked(logoutOthers);

beforeEach(() => {
  change.mockReset().mockResolvedValue();
  logout.mockReset().mockResolvedValue();
});

async function submit() {
  await userEvent.type(screen.getByLabelText("지금 비밀번호"), "old-password");
  await userEvent.type(screen.getByLabelText("새 비밀번호"), "new-password");
  await userEvent.click(screen.getByRole("button", { name: "비밀번호 바꾸기" }));
}

it("비밀번호를 바꾸면 다른 기기가 로그아웃된 것을 알려 준다", async () => {
  renderWithQuery(<PasswordForm />);
  await submit();

  expect(await screen.findByText(/다른 기기는 모두 로그아웃했어요/)).toBeInTheDocument();
  expect(change).toHaveBeenCalledExactlyOnceWith({
    currentPassword: "old-password",
    newPassword: "new-password",
  });
});

it("지금 비밀번호가 틀리면 이유를 보여 준다", async () => {
  change.mockRejectedValue(new ApiError(400, "비밀번호가 맞지 않습니다."));
  renderWithQuery(<PasswordForm />);
  await submit();

  expect(await screen.findByText("비밀번호가 맞지 않습니다.")).toBeInTheDocument();
  expect(screen.queryByText(/비밀번호를 바꿨어요/)).toBeNull();
});

it("비밀번호를 바꾸지 않고도 다른 기기만 로그아웃한다", async () => {
  renderWithQuery(<LogoutOthers />);
  await userEvent.click(screen.getByRole("button", { name: "다른 기기 모두 로그아웃" }));

  expect(await screen.findByText("다른 기기를 모두 로그아웃했어요.")).toBeInTheDocument();
  expect(logout).toHaveBeenCalledTimes(1);
});
