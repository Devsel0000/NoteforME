# NoteforME

태블릿에서 스타일러스로 쓰는 개인용 필기 노트 앱. 안드로이드 네이티브(Kotlin + Jetpack Compose)이고, 필기 반응 속도와 PDF 원본 화질을 가장 우선으로 만들었다.

> 개인 프로젝트다. 실사용 기기는 Lenovo TB373FU(Android 15)와 스타일러스.

## 기능

**필기**
- 스타일러스로 필기, 한 손가락으로 이동, 두 손가락으로 확대·이동. 필기 중 손바닥 터치는 무시
- 펜 프리셋 7개 + 커스텀 펜(종류, 색, 굵기, 투명도). 필압 브러시, 볼펜, 형광펜
- 지우개: 획 지우개 / 부분 지우개, 크기 조절, 지우는 범위를 보여 주는 커서
- 도형 보정: 직선·타원을 그린 뒤 펜을 멈춘 채 떼면 반듯하게
- 올가미 선택(이동·크기 조절·삭제), 글상자, 이미지 삽입, 무제한 되돌리기

**PDF**
- 원본을 그대로 보관하고 확대할 때마다 다시 그려 확대해도 선명
- 두 쪽 보기, 읽기 모드(필기 잠금), 북마크
- 필기를 포함해 PDF로 내보내기 (필기·글상자·종이 무늬는 벡터, 연필 획은 질감을 살려 그림)

**노트 관리**
- 폴더·하위 폴더(길게 눌러 끌어서 정리), 검색, 첫 페이지 썸네일
- 페이지 추가·삭제·순서 변경, 배경(무지·줄·모눈·점), 무한 스크롤 페이지
- 노트 이동·복사, 휴지통(30일 보관 후 영구 삭제)
- 노트마다 마지막에 본 쪽·보기 설정 기억, 자동 저장
- 라이트/다크 모드, 태블릿·휴대폰 세로 화면

## 설치

[Releases](../../releases)에서 APK를 받아 설치한다. 개발용(debug) 서명 빌드이고 Android 10(API 29) 이상이 필요하다.

## 빌드

JDK 21과 Android SDK가 필요하다.

```
cd android
gradlew.bat assembleDebug
gradlew.bat installDebug          # 연결된 기기에 설치
gradlew.bat testDebugUnitTest lintDebug
gradlew.bat connectedItestAndroidTest   # 저장·복구 테스트. 기기나 에뮬레이터 필요. 이름이 다른 앱(com.noteforme.itest)으로 돌아 내 노트는 그대로
```

APK는 `android/app/build/outputs/apk/debug/`에 생긴다.

## 구조

`android/app/src/main/java/com/noteforme/`

| 파일 | 내용 |
|---|---|
| `Editor.kt` | 편집 상태, 터치 입력, 그리기, 도구 막대, 펜·지우개 설정, 페이지 창, 글상자 |
| `MainActivity.kt` | 라이브러리(태블릿/휴대폰), 폴더 정리, 휴지통, 노트 카드 |
| `Store.kt` | 데이터 모델, 저장·불러오기, 브러시, 부분 지우개·도형 보정, 이미지 가져오기 |
| `Theme.kt` | 색 팔레트, 아이콘, 애니메이션 메뉴 |
| `Export.kt` | 페이지 배경·글상자·이미지 그리기, PDF 내보내기 |

- 필기: [`androidx.ink`](https://developer.android.com/jetpack/androidx/releases/ink) (저지연 렌더링, 위치 예측)
- PDF: 안드로이드 기본 `PdfRenderer`
- 저장: 앱 전용 저장소의 JSON 파일(`AtomicFile`). 좌표는 PDF 포인트 단위

자세한 설계 결정과 해결한 버그는 [`docs/작업정리.md`](docs/작업정리.md)에 있다.

## 알려진 한계

- 필압 브러시와 PDF 벡터 내보내기는 `androidx.ink`의 내부용 API를 쓴다. 라이브러리를 올릴 때 먼저 확인할 것
- 내보낸 PDF의 원본 페이지와 연필 획은 그림(216dpi, 긴 변 4096px 상한)으로 들어간다. 연필 획은 다른 펜 획 위에 올라가므로 겹친 곳의 앞뒤가 화면과 다를 수 있다
- PDF 목차는 읽지 못한다(`PdfRenderer`가 제공하지 않음). 대신 북마크를 쓴다
- 클라우드 동기화는 아직 없다

## 로드맵

PDF 목차 점프 · 레이저 포인터 · 최근 쓴 색 · 공유 시트로 PDF·이미지 받기 · 클라우드 동기화
