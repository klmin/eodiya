const MAX_SIDE = 1600;
const QUALITY = 0.8;

/**
 * 고른 사진을 화면에서 볼 만큼 줄여 JPEG 로 다시 그린다. 그림만 옮겨 그리므로 찍은 곳 같은 딸린 정보는
 * 기기를 떠나지 않는다. 서버도 한 번 더 지운다. 브라우저가 열 수 없는 파일이면 실패한다.
 */
export async function shrinkPhoto(file: Blob): Promise<Blob> {
  const image = await createImageBitmap(file, { imageOrientation: "from-image" });
  try {
    const scale = Math.min(1, MAX_SIDE / Math.max(image.width, image.height));
    const canvas = document.createElement("canvas");
    canvas.width = Math.max(1, Math.round(image.width * scale));
    canvas.height = Math.max(1, Math.round(image.height * scale));
    const context = canvas.getContext("2d")!;
    // JPEG 에는 투명이 없어 그대로 두면 검게 나온다
    context.fillStyle = "white";
    context.fillRect(0, 0, canvas.width, canvas.height);
    context.drawImage(image, 0, 0, canvas.width, canvas.height);
    return await new Promise<Blob>((resolve, reject) =>
      canvas.toBlob(
        (blob) => (blob ? resolve(blob) : reject(new Error("photo encoding failed"))),
        "image/jpeg",
        QUALITY,
      ),
    );
  } finally {
    image.close();
  }
}
