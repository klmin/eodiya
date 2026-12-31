import { render, screen } from "@testing-library/react";
import { expect, it } from "vitest";

import { MessageText } from "./message-text";
import { splitLinks } from "./split-links";

const links = (text: string) =>
  splitLinks(text)
    .filter((part) => part.link)
    .map((part) => part.value);

it.each([
  ["여기 https://a.kr/x?y=1#z 봐", ["https://a.kr/x?y=1#z"]],
  ["https://a.kr에서 만나", ["https://a.kr"]],
  ["(https://a.kr/b). 그리고 http://c.kr!", ["https://a.kr/b", "http://c.kr"]],
  ["https://ko.wikipedia.org/wiki/A_(B)", ["https://ko.wikipedia.org/wiki/A_(B)"]],
  ["(https://ko.wikipedia.org/wiki/A_(B)).", ["https://ko.wikipedia.org/wiki/A_(B)"]],
  ["javascript:alert(1) data:text/html,x a.kr https://", []],
])("%s", (text, expected) => {
  expect(links(text)).toEqual(expected);
  // 글자는 하나도 잃지 않는다
  expect(
    splitLinks(text)
      .map((part) => part.value)
      .join(""),
  ).toBe(text);
});

it("주소는 새 창으로 열고, 어느 방에서 왔는지 알리지 않는다", () => {
  render(<MessageText text="<b>여기</b> https://a.kr" nicknames={{ all: [], mine: "" }} />);
  const link = screen.getByRole("link", { name: "https://a.kr" });
  expect(link).toHaveAttribute("href", "https://a.kr");
  expect(link).toHaveAttribute("target", "_blank");
  expect(link.getAttribute("rel")).toContain("noreferrer");
  expect(screen.getByText(/<b>여기<\/b>/)).toBeInTheDocument();
});

it("부른 이름을 표시하고, 나를 부른 것은 따로 보인다", () => {
  const nicknames = { all: ["민", "민수"], mine: "민" };
  render(<MessageText text="@민 @민수야 https://a.kr/@민 봐" nicknames={nicknames} />);
  expect(screen.getByText("@민").tagName).toBe("MARK");
  expect(screen.getByText("@민수").tagName).toBe("STRONG");
  expect(screen.getByRole("link")).toHaveTextContent("https://a.kr/@");
});
