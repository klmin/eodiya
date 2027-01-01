import { useInfiniteQuery, useQueryClient } from "@tanstack/react-query";

import { LoadError, Loading } from "@/components/query-state";
import { Button } from "@/components/ui/button";
import { REPORT_REASONS } from "@/features/report/reasons";
import { listReports, operatorKeys, type ReportEntry, reportPhotoUrl } from "@/lib/api/operator";

import { submitClose, submitRemoval, submitSuspension } from "./actions";
import { OperatorButton } from "./operator-button";

const time = new Intl.DateTimeFormat("ko-KR", { dateStyle: "medium", timeStyle: "short" });

/** 처리하지 않은 신고를 오래된 것부터 보인다. */
export function ReportList() {
  const query = useInfiniteQuery({
    queryKey: operatorKeys.reports,
    queryFn: ({ pageParam, signal }) => listReports(pageParam, signal),
    initialPageParam: null as string | null,
    getNextPageParam: (page) => page.nextCursor,
    // 신고된 대화라 닫으면 바로 잊는다
    gcTime: 0,
  });
  if (query.isPending) return <Loading />;
  if (query.error) return <LoadError error={query.error} onRetry={() => void query.refetch()} />;

  const reports = query.data.pages.flatMap((page) => page.reports);
  if (reports.length === 0)
    return <p className="text-sm text-muted-foreground">처리할 신고가 없어요.</p>;
  return (
    <div className="flex flex-col gap-3">
      <ul aria-label="신고" className="flex flex-col gap-3">
        {reports.map((report) => (
          <Report key={report.id} report={report} />
        ))}
      </ul>
      {query.hasNextPage && (
        <Button
          variant="outline"
          disabled={query.isFetchingNextPage}
          onClick={() => void query.fetchNextPage()}
        >
          더 보기
        </Button>
      )}
    </div>
  );
}

function Report({ report }: { report: ReportEntry }) {
  const queryClient = useQueryClient();
  const { id, message, reportedId, reportedNickname } = report;
  return (
    <li className="flex flex-col gap-3 rounded-lg border p-4 text-sm">
      <header className="flex flex-wrap items-baseline justify-between gap-2">
        <h3 className="font-semibold">{REPORT_REASONS[report.reason]}</h3>
        <span className="text-muted-foreground">{time.format(new Date(report.reportedAt))}</span>
      </header>
      <p>
        {report.reporterNickname}님이 {reportedNickname}님을 신고했어요.
      </p>
      {report.detail && <p className="break-words whitespace-pre-wrap">설명: {report.detail}</p>}
      {message && (
        <blockquote className="flex flex-col gap-2 rounded-md bg-muted p-3">
          <span className="text-muted-foreground">
            {time.format(new Date(message.sentAt))}에 보낸 메시지
          </span>
          {message.text && <p className="break-words whitespace-pre-wrap">{message.text}</p>}
          {message.photo && (
            <img
              src={reportPhotoUrl(id)}
              alt="신고된 사진"
              loading="lazy"
              className="max-h-80 self-start rounded-md object-contain"
            />
          )}
        </blockquote>
      )}
      <div className="flex flex-wrap gap-2">
        {message && (
          <OperatorButton
            label="메시지 지우기"
            question="이 메시지를 방의 모두에게서 지울까요? 되돌릴 수 없어요."
            done="메시지를 지웠어요."
            action={() => submitRemoval(id)}
          />
        )}
        <OperatorButton
          label="이용 막기"
          question={`${reportedNickname}님의 이용을 막을까요? 모든 기기에서 로그아웃돼요.`}
          done="이용을 막았어요."
          action={async () => {
            const state = await submitSuspension(reportedId, true);
            await queryClient.invalidateQueries({ queryKey: operatorKeys.suspended });
            return state;
          }}
        />
        <OperatorButton
          label="처리 끝"
          question="처리를 마칠까요? 신고한 내용이 지워져요."
          done="처리했어요."
          action={async () => {
            const state = await submitClose(id);
            await queryClient.invalidateQueries({ queryKey: operatorKeys.reports });
            return state;
          }}
        />
      </div>
    </li>
  );
}
