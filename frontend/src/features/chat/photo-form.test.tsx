import { QueryClientProvider } from "@tanstack/react-query";
import { screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { MemoryRouter } from "react-router";
import { beforeEach, expect, it, vi } from "vitest";

import { ApiError } from "@/lib/api/client";
import { type Message, sendPhoto } from "@/lib/api/messages";
import { renderWithQuery } from "@/test/render";

import { PhotoForm } from "./photo-form";
import { shrinkPhoto } from "./shrink-photo";

vi.mock("@/lib/api/messages", () => ({ sendPhoto: vi.fn() }));
vi.mock("./shrink-photo", () => ({ shrinkPhoto: vi.fn() }));
const send = vi.mocked(sendPhoto);
const shrink = vi.mocked(shrinkPhoto);

const original = new File(["GPS"], "IMG_1.jpg", { type: "image/jpeg" });
const small = new Blob(["small"], { type: "image/jpeg" });
const onSent = vi.fn();
let rendered: ReturnType<typeof renderWithQuery>;

beforeEach(() => {
  onSent.mockReset();
  send.mockReset().mockResolvedValue({ seq: 3 } as Message);
  shrink.mockReset().mockResolvedValue(small);
  URL.createObjectURL = vi.fn(() => "blob:small");
  URL.revokeObjectURL = vi.fn();
  rendered = renderWithQuery(<PhotoForm roomId="room" messages={[]} onSent={onSent} />);
});

it("고른 사진을 먼저 보여 주고, 확인하면 줄인 것만 보낸다", async () => {
  await userEvent.upload(screen.getByLabelText("보낼 사진"), original);
  expect(await screen.findByRole("img", { name: "보낼 사진" })).toHaveAttribute(
    "src",
    "blob:small",
  );
  expect(send).not.toHaveBeenCalled();

  await userEvent.click(screen.getByRole("button", { name: "사진 보내기" }));

  expect(await screen.findByRole("button", { name: /사진 고르기/ })).toBeInTheDocument();
  expect(send).toHaveBeenCalledExactlyOnceWith("room", small, expect.any(String));
  expect(onSent).toHaveBeenCalledWith({ seq: 3 });
  expect(URL.revokeObjectURL).toHaveBeenCalledWith("blob:small");
});

it("보내지 못하면 고른 사진을 남기고, 취소하면 보내지 않는다", async () => {
  send.mockRejectedValue(new ApiError(503, "지금은 사진을 쓸 수 없습니다."));
  await userEvent.upload(screen.getByLabelText("보낼 사진"), original);
  await userEvent.click(await screen.findByRole("button", { name: "사진 보내기" }));
  expect(await screen.findByText("지금은 사진을 쓸 수 없습니다.")).toBeInTheDocument();

  await userEvent.click(screen.getByRole("button", { name: "취소" }));
  expect(screen.queryByRole("img")).toBeNull();
  expect(send).toHaveBeenCalledTimes(1);
  expect(onSent).not.toHaveBeenCalled();
});

it("다시 보내도 같은 id 를 쓰고, 실패한 줄 알았는데 대화에 와 있으면 보낸 것으로 본다", async () => {
  send.mockRejectedValue(new DOMException("timeout"));
  await userEvent.upload(screen.getByLabelText("보낼 사진"), original);
  for (let n = 1; n <= 2; n++) {
    await userEvent.click(await screen.findByRole("button", { name: "사진 보내기" }));
    expect(await screen.findByText(/사진을 보내지 못했습니다/)).toBeInTheDocument();
  }
  const [first, second] = send.mock.calls.map(([, , requestId]) => requestId);
  expect(second).toBe(first);

  rendered.rerender(
    <QueryClientProvider client={rendered.queryClient}>
      <MemoryRouter>
        <PhotoForm
          roomId="room"
          messages={[{ seq: 3, requestId: first } as Message]}
          onSent={onSent}
        />
        <output />
      </MemoryRouter>
    </QueryClientProvider>,
  );
  expect(await screen.findByRole("button", { name: /사진 고르기/ })).toBeInTheDocument();
});

it("열 수 없는 파일은 보내지 않고 알려 준다", async () => {
  shrink.mockRejectedValue(new DOMException("decode"));
  await userEvent.upload(screen.getByLabelText("보낼 사진"), original);

  expect(await screen.findByText(/이 사진은 열 수 없어요/)).toBeInTheDocument();
  expect(screen.queryByRole("button", { name: "사진 보내기" })).toBeNull();
});
