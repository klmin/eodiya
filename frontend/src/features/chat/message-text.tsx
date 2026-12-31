import { type Nicknames, splitMentions } from "./mention";
import { splitLinks } from "./split-links";

/** 메시지의 주소를 누를 수 있게 하고, 부른 이름을 눈에 띄게 한다. 보이는 글자가 곧 가는 곳이라 다른 주소로 속일 수 없다. */
export function MessageText({ text, nicknames }: { text: string; nicknames: Nicknames }) {
  return splitLinks(text).map(({ value, link }, index) =>
    link ? (
      <a
        key={index}
        href={value}
        target="_blank"
        rel="noopener noreferrer nofollow"
        className="underline underline-offset-2"
      >
        {value}
      </a>
    ) : (
      <Mentions key={index} text={value} nicknames={nicknames} />
    ),
  );
}

function Mentions({ text, nicknames }: { text: string; nicknames: Nicknames }) {
  return splitMentions(text, nicknames.all).map(({ value, nickname }, index) => {
    if (nickname === undefined) return value;
    return nickname === nicknames.mine ? (
      <mark key={index} className="rounded bg-yellow-200 px-0.5 font-semibold text-black">
        {value}
      </mark>
    ) : (
      <strong key={index} className="font-semibold">
        {value}
      </strong>
    );
  });
}
