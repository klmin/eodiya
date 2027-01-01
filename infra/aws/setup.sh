#!/usr/bin/env bash
# AWS 에 서버와 필요한 것을 만들고 비밀값을 SSM 에 넣는다. AWS CloudShell(서울)에서 돌린다. 다시 돌려도 있는 값은 그대로 둔다.
#   bash infra/aws/setup.sh 도메인 [운영자메일주소]
set -euo pipefail
cd "$(dirname "$0")"
SITE_HOST=${1:?"쓰는 법: bash infra/aws/setup.sh 도메인 [운영자메일주소]"}
REPORT_EMAIL=${2:-help@klmin.dev}
export AWS_DEFAULT_REGION=ap-northeast-2 AWS_PAGER=""
STACK=eodiya
PREFIX=/eodiya/prod

output() {
  aws cloudformation describe-stacks --stack-name "$STACK" \
    --query "Stacks[0].Outputs[?OutputKey=='$1'].OutputValue" --output text
}

exists() { aws ssm get-parameter --name "$PREFIX/$1" > /dev/null 2>&1; }

# 이미 있으면 실패하고 멈춘다. 조회가 잠깐 실패했을 때 쓰던 비밀번호를 덮어쓰면 안 된다
create() { aws ssm put-parameter --name "$PREFIX/$1" --type "$2" --value="$3" > /dev/null; }

put() { aws ssm put-parameter --name "$PREFIX/$1" --type "$2" --value="$3" --overwrite > /dev/null; }

overrides=("ReportEmail=$REPORT_EMAIL")
if ! aws cloudformation describe-stacks --stack-name "$STACK" > /dev/null 2>&1; then
  ami=$(aws ssm get-parameter --name /aws/service/ami-amazon-linux-latest/al2023-ami-kernel-default-arm64 \
    --query Parameter.Value --output text)
  providers=$(aws iam list-open-id-connect-providers --query 'OpenIDConnectProviderList[].Arn' --output text)
  create_oidc=true
  [[ $providers == *token.actions.githubusercontent.com* ]] && create_oidc=false
  # 서버를 바꾸는 값이라 처음에만 정한다. 다음부터는 쓰던 값을 그대로 쓴다
  overrides+=("AmiId=$ami" "CreateGitHubOidcProvider=$create_oidc")
fi

echo "AWS 에 만들기 (처음에는 몇 분 걸린다)"
aws cloudformation deploy --stack-name "$STACK" --template-file stack.yaml \
  --capabilities CAPABILITY_IAM --no-fail-on-empty-changeset \
  --parameter-overrides "${overrides[@]}"

echo "설정값 넣기"
put IMAGE_REPOSITORY String "$(output ImageRepository)"
put PHOTO_BUCKET String "$(output PhotoBucket)"
put OPS_BUCKET String "$(output OpsBucket)"
put SITE_HOST String "$SITE_HOST"
put REPORT_EMAIL String "$REPORT_EMAIL"
exists POSTGRES_PASSWORD || create POSTGRES_PASSWORD SecureString "$(openssl rand -hex 32)"
exists INTERNAL_API_KEY || create INTERNAL_API_KEY SecureString "$(openssl rand -hex 32)"
# 로그인 서버에 이 서비스임을 증명하는 키. 로그인 서버는 공개키를 주소로 받아 가므로 알려 줄 것이 없다
exists SSO_CLIENT_KEY || create SSO_CLIENT_KEY SecureString "$(openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:2048 | openssl pkcs8 -topk8 -nocrypt -outform DER | base64 | tr -d '\n')"
# 웹 알림의 키 한 쌍. 바꾸면 모두 알림을 다시 켜야 한다. 공개키는 저장된 개인키에서 구해, 도중에 실패했어도 다시 돌리면 짝이 맞는다
exists VAPID_PRIVATE_KEY || create VAPID_PRIVATE_KEY SecureString "$(openssl rand 32 | base64 | tr -d '\n=' | tr '/+' '_-')"
public=$(aws ssm get-parameter --name "$PREFIX/VAPID_PRIVATE_KEY" --with-decryption --query Parameter.Value --output text | bash vapid-public-key.sh)
put VAPID_PUBLIC_KEY String "$public"

cat <<DONE

다 만들었습니다. 남은 일:
1. DNS 에 A 레코드를 더합니다. Cloudflare 라면 프록시를 끕니다(DNS only)
     $SITE_HOST -> $(output PublicIp)
2. GitHub 저장소 Settings > Secrets and variables > Actions 에 비밀값을 하나 넣습니다
     이름: AWS_DEPLOY_ROLE_ARN
     값:   $(output DeployRoleArn)
3. GitHub 의 Actions > deploy > Run workflow 를 누릅니다
4. $REPORT_EMAIL 로 온 AWS 메일 두 통의 링크를 모두 누릅니다. 하나는 신고, 하나는 장애 알림입니다.
   첫 배포가 끝나기 전에는 사이트가 멈췄다는 메일이 올 수 있습니다
5. https://$SITE_HOST 를 엽니다. 로그인은 로그인 서버에 이 주소가 등록돼 있어야 됩니다 (infra/aws/README.md)
DONE
