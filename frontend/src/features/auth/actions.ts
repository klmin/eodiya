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
    return { me: await login({ email, password }) };
  } catch (e) {
    return { error: errorMessage(e), values: { email, nickname } };
  }
}

function readForm(formData: FormData) {
  return {
    email: String(formData.get("email") ?? "").trim(),
    password: String(formData.get("password") ?? ""),
    nickname: String(formData.get("nickname") ?? "").trim(),
  };
}
