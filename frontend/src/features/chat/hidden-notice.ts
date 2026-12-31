/** 내용을 볼 수 없는 메시지의 자리에 보일 말. 볼 수 있으면 null 이다. */
export function hiddenNotice({ blocked, deleted }: { blocked: boolean; deleted: boolean }) {
  if (blocked) return "차단한 사람의 메시지예요.";
  return deleted ? "지운 메시지예요." : null;
}
