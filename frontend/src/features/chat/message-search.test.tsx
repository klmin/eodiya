import { QueryClientProvider } from "@tanstack/react-query";
import { screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { MemoryRouter } from "react-router";
import { beforeEach, expect, it, vi } from "vitest";

import { type Message, searchMessages } from "@/lib/api/messages";
import { newQueryClient, renderWithQuery } from "@/test/render";

import { MessageSearch } from "./message-search";

const NICKNAMES = { all: ["나", "친구"], mine: "나" };

vi.mock("@/lib/api/messages", () => ({ searchMessages: vi.fn() }));
const search = vi.mocked(searchMessages);

const page = (texts: string[], nextCursor: number | null = null) => ({
  messages: texts.map(
    (text, i) =>
      ({
        seq: Number(text),
        senderId: i ? "me" : "friend",
        senderNickname: "친구",
        text,
        sentAt: "2026-12-30T00:00:00Z",
      }) as Message,
  ),
  nextCursor,
  deletedMessageCount: 0,
  reactionChangeCount: 0,
});
const found = () =>
  screen.getAllByRole("listitem").map((item) => item.querySelector("p")?.textContent);
const find = (text: string) => userEvent.type(screen.getByLabelText("찾을 말"), `${text}{Enter}`);

beforeEach(() => {
  search.mockReset();
});

it("최근 것부터 보여 주고 이어서 더 찾는다", async () => {
  search.mockResolvedValueOnce(page(["3", "4"], 3)).mockResolvedValueOnce(page(["1", "2"]));
  const onOpen = vi.fn();
  renderWithQuery(
    <MessageSearch
      roomId="r"
      myId="me"
      nicknames={NICKNAMES}
      deletedMessageCount={0}
      onOpen={onOpen}
    />,
  );
  expect(search).not.toHaveBeenCalled();

  await find(" 커피 ");
  await userEvent.click(await screen.findByRole("button", { name: "더 보기" }));

  await vi.waitFor(() => expect(found()).toEqual(["4", "3", "2", "1"]));
  expect(search.mock.calls.map(([, text, before]) => [text, before])).toEqual([
    ["커피", null],
    ["커피", 3],
  ]);
  expect(screen.queryByRole("button", { name: "더 보기" })).toBeNull();

  await userEvent.click(screen.getAllByRole("button", { name: "대화에서 보기" })[1]!);
  expect(onOpen).toHaveBeenCalledExactlyOnceWith(3);
});

it("누가 메시지를 지우면 다시 찾아 목록에서도 없앤다", async () => {
  search.mockResolvedValueOnce(page(["1"])).mockResolvedValueOnce(page([]));
  const props = { roomId: "r", myId: "me", nicknames: NICKNAMES, onOpen: vi.fn() };
  const queryClient = newQueryClient();
  const { rerender } = renderWithQuery(<MessageSearch {...props} deletedMessageCount={0} />, {
    queryClient,
  });
  await find("커피");
  expect(await screen.findByRole("list", { name: "찾은 대화" })).toBeInTheDocument();

  rerender(
    <QueryClientProvider client={queryClient}>
      <MemoryRouter>
        <MessageSearch {...props} deletedMessageCount={1} />
        <output />
      </MemoryRouter>
    </QueryClientProvider>,
  );

  expect(await screen.findByText("찾는 말이 있는 대화가 없어요.")).toBeInTheDocument();
  expect(search).toHaveBeenCalledTimes(2);
});
