import { useMutation } from "@tanstack/react-query";

import { FormError } from "@/components/form-field";
import { Button } from "@/components/ui/button";
import { errorMessage } from "@/lib/api/client";
import { isApp } from "@/lib/platform";

import { collectMyData } from "./my-data";

export function DownloadData() {
  // 바꾸는 것이 없는 조회다. 대화 내용이라 캐시에 남기지 않는다
  const { mutate, isPending, error } = useMutation({
    mutationFn: async () => save(await collectMyData()),
    gcTime: 0,
  });
  return (
    <div className="flex flex-col gap-4">
      <p className="text-sm text-muted-foreground">
        계정, 들어가 있는 방, 차단한 사람, 보낸 메시지를 파일 하나로 받아요. 사진은 방의 “사진 모아
        보기”에서 저장해 주세요. 위치는 지금 것만 있다가 지워져서 들어 있지 않아요.
      </p>
      <FormError message={error ? errorMessage(error) : undefined} />
      {/* 앱의 화면은 파일을 받지 못한다 */}
      {isApp() ? (
        <p className="text-sm text-muted-foreground">
          앱에서는 받을 수 없어요. 웹에서 받아 주세요.
        </p>
      ) : (
        <Button variant="outline" disabled={isPending} onClick={() => mutate()}>
          {isPending ? "모으는 중..." : "내 정보 내려받기"}
        </Button>
      )}
    </div>
  );
}

function save(json: string) {
  const url = URL.createObjectURL(new Blob([json], { type: "application/json" }));
  const link = document.createElement("a");
  link.href = url;
  link.download = "eodiya-내-정보.json";
  link.click();
  // 바로 거두면 받기 전에 없어지는 브라우저가 있다
  setTimeout(() => URL.revokeObjectURL(url), 60_000);
}
