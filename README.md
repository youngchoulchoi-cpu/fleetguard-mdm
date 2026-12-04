# FleetGuard MDM (원격 제어판)

관리자 폰의 **제어 앱(controller)** 에서 명령을 내리면 **Supabase 서버**를 거쳐
**기기 에이전트 앱(agent)** 이 수신·실행하는 원격 단말관리 시스템입니다.
루팅·취약점·은폐 없이 안드로이드 공식 API와 사용자 동의 권한만 사용합니다.

```
[관리자 폰: controller] --명령--> [Supabase] <--폴링-- [기기: agent]
                        <--상태--              --상태-->
```

## 모듈

| 모듈 | 역할 | 패키지 |
|------|------|--------|
| `:agent` | 기기용. 권한 활성화, 서버 폴링, 명령 실행, 상태 보고 | com.fleetguard.mdm |
| `:controller` | 관리자용. 기기 목록, 원격 명령 전송, 상태 조회 | com.fleetguard.controller |
| `:shared` | Supabase REST 클라이언트/모델 | com.fleetguard.shared |

## 서버

- Supabase 프로젝트: `https://anmnqfhfubbxrxkodhjj.supabase.co`
- 테이블: `devices`(기기/상태/앱목록), `commands`(명령 큐)
- 연결 정보는 `shared/.../Config.kt` 에 있음. 자신의 프로젝트로 바꾸려면 URL/KEY만 교체.

## 원격 명령

| type | payload | 동작 | 필요 권한 |
|------|---------|------|-----------|
| `SET_BLOCKLIST` | `{packages:[...]}` | 차단 목록 교체 | 접근성 |
| `LOCK_NOW` | `{}` | 즉시 화면 잠금 | 기기 관리자 |
| `SET_CAMERA` | `{disabled:bool}` | 카메라 on/off | 기기 관리자 |
| `STRONG_PASSWORD` | `{strong:bool}` | 비밀번호 복잡도 | 기기 관리자 |

## 사용 순서

1. **기기**: `fleetguard-agent.apk` 설치 → 실행 → 기기 관리자/접근성 권한 허용 (탭) → 자동 등록
2. **관리자 폰**: `fleetguard-controller.apk` 설치 → 실행 → 기기 목록에서 해당 기기 선택
3. 차단할 앱 토글 → **적용**, 또는 즉시 잠금/카메라 버튼 → 10초 내 기기에 반영

## 빌드

```bash
./gradlew :agent:assembleDebug :controller:assembleDebug
```
또는 `main` 푸시 시 GitHub Actions가 두 APK를 자동 빌드·릴리스.

## 보안 유의사항

- 현재 RLS 정책은 MVP용으로 publishable 키 소지자면 읽기/쓰기가 가능합니다.
  운영 적용 전 **관리자 인증(Supabase Auth) + RLS 강화**가 필요합니다.
- 소유·동의된 기기에서만 사용하세요. 타인 기기 몰래 설치·감시는 법령 위반이 될 수 있습니다.
