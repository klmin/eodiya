const time = new Intl.DateTimeFormat("ko", { hour: "numeric", minute: "2-digit" });
const day = new Intl.DateTimeFormat("ko", { month: "long", day: "numeric" });
const year = new Intl.DateTimeFormat("ko", { year: "numeric", month: "numeric", day: "numeric" });

/** 방 목록에 보일 마지막 대화 때. 오늘은 시각, 올해는 날짜, 그 전은 연도까지. */
export function activityTime(at: string, now = new Date()): string {
  const date = new Date(at);
  if (date.toDateString() === now.toDateString()) return time.format(date);
  return (date.getFullYear() === now.getFullYear() ? day : year).format(date);
}
