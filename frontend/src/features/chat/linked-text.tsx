import { splitLinks } from "./split-links";

/** 메시지의 주소를 누를 수 있게 한다. 보이는 글자가 곧 가는 곳이라 다른 주소로 속일 수 없다. */
export function LinkedText({ text }: { text: string }) {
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
      value
    ),
  );
}
