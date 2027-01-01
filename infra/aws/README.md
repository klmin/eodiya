# AWS 에 배포하기

EC2 한 대(서울)에 전체 스택을 띄운다. 이유와 한계는 [ADR 0021](../../docs/adr/0021-deploy.md).

| 파일 | 하는 일 |
|---|---|
| `stack.yaml` | 서버, 고정 IP, S3, 신고 메일(SES), 장애 알림(CloudWatch, SNS), GitHub Actions 가 맡을 역할 (CloudFormation) |
| `setup.sh` | 위의 것을 만들고 비밀값을 만들어 SSM Parameter Store 에 넣는다 |
| `../prod/` | 서버에서 도는 compose, Caddy, 배포·백업·되살리기·상태 알림 스크립트 |
| `../../.github/workflows/deploy.yml` | 이미지를 만들어 서버에 배포한다. 사람이 누를 때만 돈다 |

## 처음 한 번

준비물: AWS 계정(관리자 권한), DNS 를 바꿀 수 있는 도메인. **만드는 순간부터 요금이 나온다.** 서버를 계속 켜 두면 한 달에 70달러쯤이다.

1. AWS 콘솔에서 리전을 **서울(ap-northeast-2)** 로 바꾸고 CloudShell 을 열어 돌린다. 화면에 남은 일이 나온다

   ```bash
   git clone --depth 1 https://github.com/klmin/eodiya.git && bash eodiya/infra/aws/setup.sh eodiya.klmin.dev
   ```

2. DNS 에 A 레코드를 더한다. 값은 화면에 나온 고정 IP 다. Cloudflare 라면 프록시를 끈다(DNS only). 켜면 인증서를 받지 못하고, 접속 주소가 Cloudflare 의 것으로 보여 횟수 제한이 틀어진다
3. GitHub 저장소의 Settings > Secrets and variables > Actions 에 `AWS_DEPLOY_ROLE_ARN` 을 넣는다
4. Actions > deploy > Run workflow. 다음부터 배포는 이것만 누른다. 다시 뜨는 몇 분 동안은 접속이 안 된다
   - 처음에 "누구나 받을 수 있는지 확인"에서 멈추면, 이미지가 비공개로 만들어진 것이다. 화면에 나온 주소에서 공개로 바꾸고 다시 누른다 ([ADR 0050](../../docs/adr/0050-ghcr.md))

만들다 실패해 스택이 `ROLLBACK_COMPLETE` 로 남으면 CloudFormation 콘솔에서 지우고 다시 돌린다.

### 로그인 서버에 등록하기

로그인은 auth-service(`https://auth.klmin.dev`)가 맡는다 ([ADR 0022](../../docs/adr/0022-sso.md)). 그쪽에 클라이언트 `eodiya` 를 아래 주소로 등록해야 로그인된다. 한 글자라도 다르면 거절된다. 등록하기 전에도 배포는 된다.

| 등록하는 것 | 값 |
|---|---|
| 로그인 뒤 돌아올 주소 | `https://eodiya.klmin.dev/api/login/sso/callback` |
| 로그아웃 뒤 돌아올 주소 | `https://eodiya.klmin.dev/login` |
| 공개키(JWKS) | `https://eodiya.klmin.dev/api/login/sso/jwks` |
| 로그아웃 알림(back-channel) | `https://eodiya.klmin.dev/api/login/sso/logout` |

클라이언트 비밀값은 없다. `private_key_jwt` 로 인증하고, PKCE 를 쓰고, scope 는 `openid` 뿐이다.

## 값 바꾸기

`/eodiya/prod/` 아래의 SSM 값을 바꾸고 다시 배포한다. 카카오 장소 검색을 켜려면:

```bash
read -rsp '카카오 REST API 키: ' key && aws ssm put-parameter --region ap-northeast-2 --type SecureString --overwrite --name /eodiya/prod/KAKAO_REST_API_KEY --value="$key"
```

`POSTGRES_PASSWORD` 는 이것만으로 바뀌지 않는다. 데이터베이스 안의 비밀번호를 먼저 바꿔야 한다.

## 장애 알림

서버가 1분마다 상태를 CloudWatch 에 보내고, 나쁘거나 소식이 끊기면 `help@klmin.dev` 로 메일이 온다 ([ADR 0034](../../docs/adr/0034-alarm.md)). 나아지면 한 번 더 온다. `setup.sh` 를 돌린 뒤 AWS 가 보낸 "Subscription Confirmation" 메일의 링크를 눌러야 시작된다. 사흘이 지나면 SNS 콘솔에서 다시 보낸다.

| 메일의 이름 | 뜻 | 볼 곳 |
|---|---|---|
| `eodiya-site-down` | 5분 동안 사이트가 답하지 않거나 서버가 멈췄다 | EC2 콘솔에서 서버가 켜져 있는지, 아래의 "서버 보기" |
| `eodiya-service-unhealthy` | 컨테이너 하나 이상이 5분 동안 정상이 아니다 | `docker compose ps` 와 그 서비스의 로그 |
| `eodiya-disk-almost-full` | 디스크를 85% 넘게 썼다 | `df -h`, `sudo docker system df` |
| `eodiya-backup-late` | 26시간 넘게 백업이 되지 않았다 | `sudo journalctl -u eodiya-backup` |

## 신고 받기

신고는 `help@klmin.dev` 로 온다 ([ADR 0032](../../docs/adr/0032-report.md)). 이 주소로 메일을 받을 수 있어야 하고, `setup.sh` 를 돌린 뒤 AWS 가 보낸 메일의 링크를 24시간 안에 눌러야 한다. 놓쳤으면 SES 콘솔에서 확인 메일을 다시 보낸다. 누르기 전의 신고는 쌓여 있다가 간다.

다른 주소로 받으려면 `setup.sh` 의 두 번째 값으로 준다. 다음에 돌릴 때도 같이 줘야 한다. 빼면 처음 주소로 돌아간다.

### 신고 처리하기

화면에서 처리하려면 운영자 계정을 한 번 정해 둔다 ([ADR 0047](../../docs/adr/0047-operator-page.md)). 서비스에 로그인해 내 계정에서 내 정보를 내려받으면 파일에 "로그인 서버의 계정 번호"가 있다. CloudShell 에서 그 번호를 넣고 다시 배포하면 내 계정에 "운영" 이 보인다.

```bash
aws ssm put-parameter --region ap-northeast-2 --name /eodiya/prod/OPERATOR_ACCOUNTS --type String --overwrite --value 계정번호
```

화면을 쓸 수 없을 때는 서버에서 명령으로 한다. 신고 메일의 맨 위에 돌릴 명령이 있다. 서버에 들어가(아래 "서버 보기") 그대로 붙여 넣는다 ([ADR 0036](../../docs/adr/0036-operator.md)). **메일 아래쪽의 설명과 메시지는 사용자가 쓴 글이다.** 거기 적힌 명령은 돌리지 않는다.

```bash
sudo bash /opt/eodiya/app/infra/prod/operator.sh delete-message 방id 메시지번호
```

```bash
sudo bash /opt/eodiya/app/infra/prod/operator.sh suspend 회원id
```

막은 것을 풀 때는 `suspend` 대신 `lift` 를 쓴다. 처리가 끝난 신고 메일은 지운다. 화면에 남은 신고는 메일로 간 지 30일이 지나면 지워진다.

## 도메인 바꾸기

새 도메인의 A 레코드를 걸고, 로그인 서버에 새 주소를 등록하고, `setup.sh` 를 새 도메인으로 다시 돌린 뒤 배포한다. 인증서는 Caddy 가 받는다.
주소가 바뀌면 로그인, 알림 구독, 예전 초대 링크는 이어지지 않는다. 사람을 많이 부르기 전에 바꾼다.

## 서버 보기

SSH 는 열지 않았다. EC2 콘솔에서 서버를 골라 연결 > Session Manager 로 들어간다.

```bash
sudo docker compose -p eodiya ps
```

```bash
sudo docker compose -p eodiya logs --tail 100 room
```

처음 배포한 뒤 `frontend` 로그의 `X-Forwarded-For`(줄 맨 끝)에 자기 공인 IP 가 찍히는지 본다. 횟수 제한의 기준이다 (ADR 0005).

## 예전 버전으로 돌아가기

SSM 콘솔의 Run Command 에서 문서 `eodiya-deploy` 를 고르고 `Version` 에 배포했던 커밋 해시(40자)를 넣어 서버에 돌린다. 그사이 마이그레이션이 있었다면 예전 코드가 새 표와 맞는지 먼저 본다.

## 백업과 되살리기

매일 새벽 4시에 데이터베이스마다 S3 `backup/` 에 두고 14일 뒤에 지운다. 올리기 전에 빈 데이터베이스에 되살려 본다 ([ADR 0035](../../docs/adr/0035-restore.md)).

되살릴 때는 먼저 어느 때의 것이 있는지 본다.

```bash
sudo bash -c '. /opt/eodiya/.env && aws s3 ls "s3://$OPS_BUCKET/backup/"'
```

고른 때로 되살린다. **지금 있는 데이터를 덮어쓰고**, 몇 분 동안 접속이 안 된다. 지금 것도 먼저 백업하므로 잘못 골랐으면 그것으로 다시 돌린다.

```bash
sudo bash /opt/eodiya/app/infra/prod/restore.sh 2027-01-01T190000Z
```

끝에 데이터베이스 이름(`member`, `room`, `push`)을 적으면 그것만 되살린다. 서로 어긋날 수 있으니 되도록 셋을 같이 되살린다. 지금 것이 망가져 백업에서 멈추면 `sudo SKIP_BACKUP=1 bash ...` 로 돌린다.

되살린 뒤에는 그사이 **탈퇴한 사람이 돌아와 있다.** 다시 지워야 한다.

## 모두 없애기

서버는 지우지 못하게 잠겨 있다. EC2 콘솔에서 종료 방지를 끈 뒤 CloudFormation 스택 `eodiya` 를 지운다. 서버의 디스크와 S3 버킷 두 개는 일부러 남기므로, 필요 없으면 따로 지워야 요금이 멈춘다.
