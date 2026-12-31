#!/usr/bin/env bash
# AWS 에 서버와 필요한 것을 만들고 비밀값을 SSM 에 넣는다. AWS CloudShell(서울)에서 돌린다. 다시 돌려도 있는 값은 그대로 둔다.
#   bash infra/aws/setup.sh 보내는메일주소
set -euo pipefail
cd "$(dirname "$0")"
MAIL_ADDRESS=${1:?"쓰는 법: bash infra/aws/setup.sh 보내는메일주소"}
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

overrides=()
if ! aws cloudformation describe-stacks --stack-name "$STACK" > /dev/null 2>&1; then
  ami=$(aws ssm get-parameter --name /aws/service/ami-amazon-linux-latest/al2023-ami-kernel-default-arm64 \
    --query Parameter.Value --output text)
  providers=$(aws iam list-open-id-connect-providers --query 'OpenIDConnectProviderList[].Arn' --output text)
  create_oidc=true
  [[ $providers == *token.actions.githubusercontent.com* ]] && create_oidc=false
  # 서버를 바꾸는 값이라 처음에만 정한다. 다음부터는 쓰던 값을 그대로 쓴다
  overrides=("AmiId=$ami" "CreateGitHubOidcProvider=$create_oidc")
fi

echo "AWS 에 만들기 (처음에는 몇 분 걸린다)"
aws cloudformation deploy --stack-name "$STACK" --template-file stack.yaml \
  --capabilities CAPABILITY_IAM --no-fail-on-empty-changeset \
  --parameter-overrides "MailAddress=$MAIL_ADDRESS" "${overrides[@]}"

echo "설정값 넣기"
put IMAGE_REPOSITORY String "$(output ImageRepository)"
put PHOTO_BUCKET String "$(output PhotoBucket)"
put OPS_BUCKET String "$(output OpsBucket)"
put MAIL_ADDRESS String "$MAIL_ADDRESS"
# 도메인이 없는 동안의 주소. sslip.io 는 이름에 적힌 IP 를 그대로 돌려준다
exists SITE_HOST || create SITE_HOST String "$(output PublicIp).sslip.io"
exists POSTGRES_PASSWORD || create POSTGRES_PASSWORD SecureString "$(openssl rand -hex 32)"
exists INTERNAL_API_KEY || create INTERNAL_API_KEY SecureString "$(openssl rand -hex 32)"
# 웹 알림의 키 한 쌍. 바꾸면 모두 알림을 다시 켜야 한다. 공개키는 저장된 개인키에서 구해, 도중에 실패했어도 다시 돌리면 짝이 맞는다
exists VAPID_PRIVATE_KEY || create VAPID_PRIVATE_KEY SecureString "$(openssl rand 32 | base64 | tr -d '\n=' | tr '/+' '_-')"
public=$(aws ssm get-parameter --name "$PREFIX/VAPID_PRIVATE_KEY" --with-decryption --query Parameter.Value --output text | bash vapid-public-key.sh)
put VAPID_PUBLIC_KEY String "$public"

site=$(aws ssm get-parameter --name "$PREFIX/SITE_HOST" --query Parameter.Value --output text)
cat <<DONE

다 만들었습니다. 남은 일:
1. $MAIL_ADDRESS 로 온 AWS 메일의 링크를 누릅니다
2. GitHub 저장소 Settings > Secrets and variables > Actions 에 비밀값을 하나 넣습니다
     이름: AWS_DEPLOY_ROLE_ARN
     값:   $(output DeployRoleArn)
3. GitHub 의 Actions > deploy > Run workflow 를 누릅니다
4. https://$site 를 엽니다
DONE
