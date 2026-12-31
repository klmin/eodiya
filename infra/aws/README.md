# AWS 에 배포하기

EC2 한 대(서울)에 전체 스택을 띄운다. 이유와 한계는 [ADR 0021](../../docs/adr/0021-deploy.md).

| 파일 | 하는 일 |
|---|---|
| `stack.yaml` | 서버, 고정 IP, S3, ECR, SES, GitHub Actions 가 맡을 역할 (CloudFormation) |
| `setup.sh` | 위의 것을 만들고 비밀값을 만들어 SSM Parameter Store 에 넣는다 |
| `../prod/` | 서버에서 도는 compose, Caddy, 배포와 백업 스크립트 |
| `../../.github/workflows/deploy.yml` | 이미지를 만들어 서버에 배포한다. 사람이 누를 때만 돈다 |

## 처음 한 번

준비물: AWS 계정(관리자 권한), 메일을 보낼 주소. **만드는 순간부터 요금이 나온다.** 서버를 계속 켜 두면 한 달에 70달러쯤이다.

1. AWS 콘솔에서 리전을 **서울(ap-northeast-2)** 로 바꾸고 CloudShell 을 열어 돌린다. 화면에 남은 일이 나온다

   ```bash
   git clone --depth 1 https://github.com/klmin/eodiya.git && bash eodiya/infra/aws/setup.sh 보내는메일주소
   ```

2. 그 주소로 온 AWS 메일의 링크를 누른다
3. GitHub 저장소의 Settings > Secrets and variables > Actions 에 `AWS_DEPLOY_ROLE_ARN` 을 넣는다
4. Actions > deploy > Run workflow. 다음부터 배포는 이것만 누른다. 다시 뜨는 몇 분 동안은 접속이 안 된다

만들다 실패해 스택이 `ROLLBACK_COMPLETE` 로 남으면 CloudFormation 콘솔에서 지우고 다시 돌린다.

### 메일 받을 사람 더하기

SES 는 처음에 **확인한 주소에만** 보낸다(샌드박스). 같이 써 볼 사람의 주소를 등록하면 그 사람에게 확인 메일이 간다. 링크를 눌러야 가입 코드를 받는다.

```bash
aws sesv2 create-email-identity --region ap-northeast-2 --email-identity 친구메일주소
```

## 값 바꾸기

`/eodiya/prod/` 아래의 SSM 값을 바꾸고 다시 배포한다. 카카오 장소 검색을 켜려면:

```bash
read -rsp '카카오 REST API 키: ' key && aws ssm put-parameter --region ap-northeast-2 --type SecureString --overwrite --name /eodiya/prod/KAKAO_REST_API_KEY --value="$key"
```

`POSTGRES_PASSWORD` 는 이것만으로 바뀌지 않는다. 데이터베이스 안의 비밀번호를 먼저 바꿔야 한다.

## 도메인이 생기면

1. 도메인의 A 레코드를 고정 IP(스택 출력 `PublicIp`)로 건다
2. `/eodiya/prod/SITE_HOST` 를 그 도메인으로 바꾸고 다시 배포한다. 인증서는 Caddy 가 받는다
3. SES 에 도메인을 인증하고 샌드박스 해제를 신청한다. `MAIL_ADDRESS` 를 그 도메인의 주소로 바꾼다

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

매일 새벽 4시에 데이터베이스마다 S3 `backup/` 에 두고 14일 뒤에 지운다. 되살릴 때는 서버에서 서비스를 멈추고 하나씩 넣는다. 지금 있는 데이터를 덮어쓴다.

```bash
sudo docker stop eodiya-room-1 eodiya-debezium-room-1
```

```bash
sudo aws s3 cp s3://버킷/backup/날짜/room.dump - | sudo docker exec -i eodiya-postgres-1 pg_restore -U app -d room --clean --if-exists --single-transaction
```

```bash
sudo docker start eodiya-room-1 eodiya-debezium-room-1
```

## 모두 없애기

서버는 지우지 못하게 잠겨 있다. EC2 콘솔에서 종료 방지를 끈 뒤 CloudFormation 스택 `eodiya` 를 지운다. 서버의 디스크와 S3 버킷 두 개는 일부러 남기므로, 필요 없으면 따로 지워야 요금이 멈춘다.
