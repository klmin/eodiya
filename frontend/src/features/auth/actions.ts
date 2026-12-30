import { errorMessage } from "@/lib/api/client";
import {
  type EmailCodePurpose,
  login,
  type Me,
  requestEmailCode,
  resetPassword,
  signUp,
} from "@/lib/api/members";

export type AuthFormState = {
  me?: Me;
  error?: string;
  // 실패했을 때 다시 채울 값. 비밀번호는 넣지 않는다
  values?: { email: string; nickname: string; code: string };
};

export async function submitLogin(formData: FormData): Promise<AuthFormState> {
  const { email, password } = readForm(formData);
  return attempt(formData, async () => ({ me: await login({ email, password }) }));
}

export async function submitSignUp(formData: FormData): Promise<AuthFormState> {
  const { email, password, nickname, code } = readForm(formData);
  return thenLogin(formData, "가입은 끝났어요.", () => signUp({ email, password, nickname, code }));
}

export async function submitResetPassword(formData: FormData): Promise<AuthFormState> {
  const { email, password, code } = readForm(formData);
  return thenLogin(formData, "비밀번호를 바꿨어요.", () =>
    resetPassword({ email, code, newPassword: password }),
  );
}

// step 이 code 면 코드를 입력받는다. sent 는 방금 메일을 보냈는지
export type EmailCodeState = {
  step?: "code";
  sent?: boolean;
  email?: string;
  error?: string;
};

export async function submitEmailCode(
  purpose: EmailCodePurpose,
  formData: FormData,
): Promise<EmailCodeState> {
  const { email } = readForm(formData);
  // 앱이 새로 열렸거나 메일이 늦게 왔을 때, 받은 코드를 버리지 않고 바로 입력하게 한다
  if (formData.has("received")) return { step: "code", email };
  try {
    await requestEmailCode(email, purpose);
    return { step: "code", sent: true, email };
  } catch (e) {
    return { email, error: errorMessage(e) };
  }
}

async function thenLogin(
  formData: FormData,
  done: string,
  action: () => Promise<unknown>,
): Promise<AuthFormState> {
  const result = await attempt(formData, async () => {
    await action();
    return {};
  });
  if (result.error) return result;
  const loggedIn = await submitLogin(formData);
  // 앞의 일은 끝났다. 실패한 것처럼 보이면 이미 쓴 코드로 다시 시도하게 된다
  return loggedIn.error
    ? {
        ...loggedIn,
        error: `${done} 로그인 화면에서 로그인해 주세요. (${loggedIn.error})`,
      }
    : loggedIn;
}

async function attempt(
  formData: FormData,
  action: () => Promise<AuthFormState>,
): Promise<AuthFormState> {
  try {
    return await action();
  } catch (e) {
    const { email, nickname, code } = readForm(formData);
    return { error: errorMessage(e), values: { email, nickname, code } };
  }
}

function readForm(formData: FormData) {
  return {
    email: String(formData.get("email") ?? "").trim(),
    password: String(formData.get("password") ?? ""),
    nickname: String(formData.get("nickname") ?? "").trim(),
    code: String(formData.get("code") ?? "").trim(),
  };
}
