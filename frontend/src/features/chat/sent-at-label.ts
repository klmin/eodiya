const format = new Intl.DateTimeFormat("ko", {
  month: "numeric",
  day: "numeric",
  hour: "numeric",
  minute: "2-digit",
});

export function sentAtLabel({ sentAt }: { sentAt: string }) {
  return format.format(new Date(sentAt));
}
