import { errorMessage } from "@/lib/api/client";
import { login, type Me, signUp } from "@/lib/api/members";

export type AuthFormState = {
  me?: Me;
  error?: string;
  // 실패했을 때 다시 채울 값. 비밀번호는 넣지 않는다
  values?: { email: string; nickname: string };
};

export async function submitLogin(formData: FormData): Promise<AuthFormState> {
  const { email, password, nickname } = readForm(formData);
  try {
    return { me: await login({ email, password }) };
  } catch (e) {
    return { error: errorMessage(e), values: { email, nickname } };
  }
}

export async function submitSignUp(formData: FormData): Promise<AuthFormState> {
  const { email, password, nickname } = readForm(formData);
  try {
    await signUp({ email, password, nickname });
  } catch (e) {
    return { error: errorMessage(e), values: { email, nickname } };
  }
  const result = await submitLogin(formData);
  // 가입은 끝났다. 가입 오류처럼 보이면 다시 가입하려다 "이미 가입한 이메일"을 만난다
  return result.error
    ? { ...result, error: `가입은 끝났어요. 로그인 화면에서 로그인해 주세요. (${result.error})` }
    : result;
}

function readForm(formData: FormData) {
  return {
    email: String(formData.get("email") ?? "").trim(),
    password: String(formData.get("password") ?? ""),
    nickname: String(formData.get("nickname") ?? "").trim(),
  };
}
