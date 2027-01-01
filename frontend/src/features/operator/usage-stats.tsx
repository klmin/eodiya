import { useQuery } from "@tanstack/react-query";

import { LoadError, Loading } from "@/components/query-state";
import { getStats, operatorKeys } from "@/lib/api/operator";

const number = new Intl.NumberFormat("ko-KR");
// 날짜만 온다. 보는 곳의 시간대로 바꾸면 하루가 어긋난다
const day = new Intl.DateTimeFormat("ko-KR", {
  month: "long",
  day: "numeric",
  weekday: "short",
  timeZone: "UTC",
});

export function UsageStats() {
  const { data, isPending, error, refetch } = useQuery({
    queryKey: operatorKeys.stats,
    queryFn: ({ signal }) => getStats(signal),
  });
  if (isPending) return <Loading />;
  if (error) return <LoadError error={error} onRetry={() => void refetch()} />;
  return (
    <div className="flex flex-col gap-3 text-sm">
      <p>
        회원 {number.format(data.members)}명, 이용이 막힌 계정 {number.format(data.suspended)}개
      </p>
      <div className="overflow-x-auto rounded-lg border">
        <table className="w-full text-right tabular-nums">
          <caption className="sr-only">최근 2주 동안 날마다의 이용</caption>
          <thead className="bg-muted">
            <tr>
              {["날", "가입", "말한 사람", "대화한 방", "메시지"].map((title) => (
                <th
                  key={title}
                  scope="col"
                  className="p-2 font-medium whitespace-nowrap first:text-left"
                >
                  {title}
                </th>
              ))}
            </tr>
          </thead>
          <tbody>
            {data.days.map(({ date, joined, senders, rooms, messages }) => (
              <tr key={date} className="border-t">
                <th scope="row" className="p-2 text-left font-normal whitespace-nowrap">
                  {day.format(new Date(date))}
                </th>
                <td className="p-2">{number.format(joined)}</td>
                <td className="p-2">{number.format(senders)}</td>
                <td className="p-2">{number.format(rooms)}</td>
                <td className="p-2">{number.format(messages)}</td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </div>
  );
}
