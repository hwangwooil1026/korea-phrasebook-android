# Korea Hidden Language Guide (`com.openhandworld.koreaphrasebook`)

Korea Hidden Language Guide · Android WebView 앱 + AdMob 배너·전면·보상형 광고 + GitHub Actions 자동 `.aab` 빌드

| 항목 | 값 |
| --- | --- |
| 패키지 | `com.openhandworld.koreaphrasebook` |
| 앱 이름 | Korea Hidden Language Guide |
| 버전 | 1.0.1 (versionCode 2) |
| minSdk / targetSdk | 24 / 36 |
| 광고 | Google Mobile Ads 25.6.0 — 하단 배너 · 전면(카테고리 전환 3회마다/90초 쿨다운/세션당 2회) · 보상형(Auto-Listen·Cheat Sheet 잠금 해제) |
| 화면 | `app/src/main/assets/index.html` (단일 파일, 오프라인 동작). v1.0.1: 검로드 링크 제거, 📚 Korean Storybooks 탭(Google Play Books·무료 웹 가이드 외부 브라우저 연결), 보상형 편의 기능 |

## 폴더 구조

```
KoreaPhrasebookApp/
├─ .github/workflows/build-aab.yml   # push/수동 실행 시 .aab 생성
├─ app/
│  ├─ build.gradle.kts               # 앱 설정·서명·의존성
│  ├─ proguard-rules.pro
│  └─ src/main/
│     ├─ AndroidManifest.xml
│     ├─ assets/index.html           # 웹 도구 원본과 동일한 파일
│     ├─ java/com/openhandworld/koreaphrasebook/MainActivity.kt
│     └─ res/ (layout·values·mipmap·drawable)
├─ build.gradle.kts
├─ settings.gradle.kts
├─ gradle.properties
└─ gradle/wrapper/gradle-wrapper.properties
```

## 1) GitHub에 올리기

```bash
cd KoreaPhrasebookApp
git init -b main
git add .
git commit -m "feat: Korea Hidden Language Guide v1.0.0"
gh repo create KoreaPhrasebookApp --private --source=. --push
# 또는 GitHub에서 새 저장소를 만든 뒤
# git remote add origin https://github.com/<아이디>/KoreaPhrasebookApp.git && git push -u origin main
```

## 2) `.aab` 자동 빌드

- `main`에 push → 워크플로가 자동 실행됩니다.
- 수동 실행: 저장소 → **Actions** → **Build AAB** → **Run workflow** → `release` 선택.
- 끝나면 실행 화면 아래 **Artifacts**에서 `KoreaPhrasebookApp-aab-<번호>.zip`을 내려받고, 압축을 풀면 `app-release.aab`가 나옵니다.
- 첫 실행은 Gradle·SDK를 내려받느라 5~10분, 이후에는 3분 안팎입니다.

워크플로가 하는 일: JDK 17 + Android SDK 설치 → `gradle wrapper` 생성 → `./gradlew bundleRelease` → 아티팩트 업로드.

## 3) 업로드 키(서명) 만들기 — Play 업로드에 필요

디버그 키로 만든 `.aab`는 Play Console이 거부합니다. 한 번만 키를 만들어 Secrets에 넣으면 이후 빌드부터 자동 서명됩니다.

```bash
keytool -genkeypair -v -keystore upload-keystore.jks -alias upload \
  -keyalg RSA -keysize 2048 -validity 10000
# 비밀번호·이름·조직을 입력하면 upload-keystore.jks 생성
base64 -w 0 upload-keystore.jks > keystore.b64   # macOS: base64 -i upload-keystore.jks -o keystore.b64
```

저장소 → **Settings → Secrets and variables → Actions → New repository secret** 에 4개를 등록:

| Secret | 값 |
| --- | --- |
| `KEYSTORE_BASE64` | `keystore.b64` 파일 내용 전체 |
| `KEYSTORE_PASSWORD` | 키스토어 비밀번호 |
| `KEY_ALIAS` | `upload` |
| `KEY_PASSWORD` | 키 비밀번호(보통 키스토어와 동일) |

> `upload-keystore.jks` 원본은 절대 저장소에 커밋하지 마세요(`.gitignore`에 이미 포함). 분실하면 같은 키로 업데이트를 올릴 수 없어, Google Play 앱 서명 키 재설정을 요청해야 합니다.

## 4) AdMob ID 넣기

`app/src/main/res/values/strings.xml`의 값에 실제 값을 넣습니다. **2026-12-17 배너, 2026-12-19 전면·보상형 발급·반영 완료**(AdMob 계정 `hwangwooil203@gmail.com`, 게시자 ID `pub-2976640665747851`).

```xml
<string name="admob_app_id" translatable="false">ca-app-pub-2976640665747851~6207097803</string>
<string name="banner_ad_unit_id" translatable="false">ca-app-pub-2976640665747851/6571940210</string>
<string name="interstitial_ad_unit_id" translatable="false">ca-app-pub-2976640665747851/4419338027</string>
<string name="rewarded_ad_unit_id" translatable="false">ca-app-pub-2976640665747851/6145839892</string>
```

전면(`korea_phrasebook_interstitial_category`)·보상형(`korea_phrasebook_rewarded_unlock`) 광고 단위는 2026-12-19에 추가 발급했습니다.

1. <https://admob.google.com> → **앱 → 앱 추가 → Android** → 앱 이름·패키지 `com.openhandworld.koreaphrasebook` 입력 → **앱 ID**(`ca-app-pub-…~…`) 복사.
2. 앱 안에서 **광고 단위 → 배너** 생성 → **광고 단위 ID**(`ca-app-pub-…/…`) 복사.
3. 위 두 값을 교체하고 커밋 → Actions가 새 `.aab`를 만듭니다.

> 2026-12-17에 위 값을 실제 ID로 교체했습니다. 테스트 시에는 Google 공식 테스트 ID(`ca-app-pub-3940256099942544~3347511713` / `ca-app-pub-3940256099942544/6300978111`)를 쓰고, 실제 ID로 만든 광고를 눌러 무효 트래픽이 되지 않게 하세요.

## 5) Play Console 업로드 (계정 `OpenHandworld`)

1. Play Console → **앱 만들기** → 앱 이름 `Korea Hidden Language Guide`, 기본 언어 **한국어**, 앱/게임 **앱**, 무료.
2. **프로덕션 → 국가/지역**에서 대한민국 포함, **앱 번들** 탭에서 위에서 받은 `.aab` 업로드.
3. 스토어 등록정보: 앱 이름(30자), 짧은 설명(80자), 자세한 설명(4000자), **512×512 아이콘**, **1024×500 그래픽 이미지**, 휴대전화 스크린샷 2장 이상.
   - 아이콘·그래픽은 `store-assets/`에 들어 있습니다. 스크린샷은 실제 기기/에뮬레이터에서 캡처해 주세요.
4. **개인정보처리방침 URL**: `privacy-policy.html`을 GitHub Pages 등에 올린 주소를 입력합니다(아래 참고).
5. **앱 콘텐츠**: 광고 포함 **예**, 데이터 안전성(앱은 직접 개인정보를 수집하지 않지만 AdMob이 광고 ID·기기 정보를 처리한다고 신고), 콘텐츠 등급 설문, 타깃 연령(만 13세 이상 권장), 뉴스 앱 아님.
6. **테스트**: 개인 개발자 계정은 프로덕션 출시 전 비공개 테스트(테스터 12명·14일) 요건이 적용될 수 있습니다. 콘솔 안내를 따르세요.
7. 심사 제출 → 승인 후 출시.

## 6) 개인정보처리방침 호스팅

`docs/index.html`에 두 앱 공용 개인정보처리방침이 들어 있습니다. 저장소 → **Settings → Pages → Branch: main / docs → Save** 만 하면 공개됩니다.

- URL 예: `https://<아이디>.github.io/KoreaPhrasebookApp/`
- Play Console → 앱 콘텐츠 → 개인정보처리방침에 위 주소를 넣으세요.
- 문의 이메일·개발자명은 `docs/index.html`에서 바로 고칠 수 있습니다.

## 7) 로컬에서 빌드

```bash
# Android Studio: File → Open → KoreaPhrasebookApp 폴더 선택 (JDK 17 필요)
# 또는 터미널에서
gradle wrapper --gradle-version 8.11.1
./gradlew bundleRelease     # app/build/outputs/bundle/release/app-release.aab
./gradlew assembleDebug     # 테스트용 APK
```

`keystore.properties`(루트, 커밋 금지)를 만들면 로컬에서도 릴리스 서명이 됩니다.

```properties
KEYSTORE_FILE=/절대경로/upload-keystore.jks
KEYSTORE_PASSWORD=...
KEY_ALIAS=upload
KEY_PASSWORD=...
```

## 8) 자주 막히는 곳

- **`compileSdk 36` 오류** → AGP 8.10.1 이상인지 확인(이 프로젝트는 설정됨). Android Studio를 최신으로 업데이트.
- **Play가 “디버그 인증서”라며 거부** → 3)의 업로드 키 Secrets를 등록하고 다시 빌드.
- **광고가 안 나옴** → 테스트 ID면 정상(테스트 광고가 늦게 뜰 수 있음). 실제 ID로 바꾼 뒤에도 안 나오면 AdMob 앱 심사·결제 정보·광고 단위 상태를 확인.
- **앱이 하얗게 뜸** → `app/src/main/assets/index.html` 존재 여부 확인, `assets` 폴더명 오타 확인.
- **`./gradlew: Permission denied`** → `chmod +x gradlew`.
