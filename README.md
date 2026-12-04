# FleetGuard MDM

회사 소유 단말을 위한 **Android Device Owner 기반 단말관리(MDM) 에이전트**입니다.
루팅·취약점·은폐 없이, 안드로이드 공식 `DevicePolicyManager` API만 사용합니다.
단말 사용자가 관리 사실을 인지하는 **기업 지급 단말 / 키오스크** 용도 전용입니다.

---

## 1. 포함된 기능

| 영역 | 기능 | 사용 API |
|------|------|----------|
| 관리자 권한 | Device Owner 등록·상태 확인 | `isDeviceOwnerApp` |
| 앱 삭제방지 | 특정 앱/자기 자신 제거 차단 | `setUninstallBlocked` |
| 앱 차단 | 앱 정지(실행 차단)·숨김 | `setPackagesSuspended`, `setApplicationHidden` |
| 앱 검토 | 설치된 사용자 앱 목록·상태 조회 | `PackageManager` |
| 무음 설치/삭제 | 확인창 없이 APK 배포/제거 | `PackageInstaller` |
| 키오스크 | 단일 앱 고정(Lock Task) | `setLockTaskPackages` + `startLockTask` |
| 보안 정책 | 카메라·USB·안전모드·공장초기화·알수없는출처 제한 | `addUserRestriction` |
| 비밀번호 | 복잡도 강제 | `requiredPasswordComplexity` |
| 즉시 동작 | 즉시 잠금·재부팅 | `lockNow`, `reboot` |

---

## 2. 빌드 방법

이 저장소는 소스 전체이며 APK는 포함돼 있지 않습니다. 둘 중 하나로 빌드합니다.

**(A) Android Studio** — `Hedgehog(2023.1.1)` 이상 권장
1. `File → Open` 으로 프로젝트 루트 폴더 열기
2. Gradle Sync 완료 대기 (AGP 8.5.2 / Kotlin 2.0.20 / compileSdk 35 자동 설치)
3. `Build → Build APK(s)` → `app/build/outputs/apk/debug/app-debug.apk`

**(B) 커맨드라인** — JDK 17+ 와 `ANDROID_HOME`(SDK) 설정 필요
```bash
./gradlew assembleDebug     # 디버그 APK
./gradlew assembleRelease   # 릴리스 APK (서명 설정 필요)
```

> 인터넷에서 AGP/SDK/Gradle 배포본을 내려받으므로 네트워크가 열린 환경에서 빌드하세요.

---

## 3. 단말에 Device Owner 등록 (가장 중요)

Device Owner는 **계정이 하나도 등록되지 않은 초기화 상태**에서만 지정할 수 있습니다.

```bash
# 1) APK 설치
adb install app-debug.apk

# 2) Device Owner 지정 (계정 없는 상태여야 성공)
adb shell dpm set-device-owner com.fleetguard.mdm/.AdminReceiver
```

성공 시 앱 첫 화면에 `✅ Device Owner 활성`이 표시되고 모든 정책 토글이 활성화됩니다.
실패(`Not allowed to set the device owner...`) 시 기기를 **공장초기화** 후 로그인/계정 추가 없이 1~2단계를 다시 실행하세요.

대규모 배포는 QR 코드/NFC/Zero-touch 프로비저닝으로 자동화할 수 있습니다(공식 Android Enterprise).

---

## 4. 등록 해제 / 초기화

Device Owner는 보안상 앱에서 임의 해제가 제한됩니다. 관리 해제는 다음으로 수행합니다.
```bash
adb shell dpm remove-active-admin com.fleetguard.mdm/.AdminReceiver
```
또는 기기 공장초기화.

---

## 5. 프로젝트 구조

```
app/src/main/java/com/fleetguard/mdm/
├─ AdminReceiver.kt          # DeviceAdminReceiver (Device Owner 컴포넌트)
├─ PolicyManager.kt          # 모든 정책의 단일 래퍼 (핵심 엔진)
├─ AppInstaller.kt           # PackageInstaller 무음 설치/삭제
├─ InstallResultReceiver.kt  # 설치 결과 콜백
├─ MainActivity.kt           # 관리자 대시보드 (Jetpack Compose)
└─ KioskActivity.kt          # 키오스크(Lock Task) 화면
```

---

## 6. 사용·법적 유의사항

- **단말 소유권/동의 전제**: 본 에이전트는 사용자가 관리 사실을 아는 회사 소유 단말에서만 사용하도록 설계되었습니다.
- 타인 소유 단말에 몰래 설치·감시하는 용도로 사용하면 위치정보·통신비밀 관련 법령(국가별 상이) 위반이 될 수 있습니다.
- 배포 전 조직의 개인정보·단말관리 정책 및 근로자 고지 의무를 확인하세요.
