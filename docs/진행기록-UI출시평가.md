# 진행 기록: UI 출시 평가 반영 (브랜치 ui/release-eval)

사전 점검: `assembleDebug` 통과(기준선). 에뮬레이터·adb 없음 → 화면 확인은 모두 "코드로만 확인".

## [A1] TalkBack 라벨 — 완료
- 변경: Theme.kt(IconBtn, onOff 추가, Role import), Editor.kt, MainActivity.kt
- 핵심: IconButton{LineIcon} 패턴 Editor 약 30곳·MainActivity 9곳을 IconBtn으로 교체(남은 IconButton 호출 0, grep 확인). 토글(필기 숨기기·북마크·검색·야간·자·손가락 필기·페이지 보기)은 stateDescription 켜짐/꺼짐. `.clickable` 버튼 역할은 role=Button(전체 치환, 사이드바 스크림은 제외). 펜 색 견본에 설명·선택 상태 추가. 라벨은 상태에 따라 바꾸지 않음(다만 검색/설정 메뉴 항목은 기존 문구 유지).
- 확인: assembleDebug 통과. 못 한 것: 실제 TalkBack 낭독, 화면.

## [A2] 터치 영역 48dp — 완료(일부는 프레임워크 보정에 의존)
- 변경: Theme.kt(Dim.touch, IconBtn sizeIn 48, MenuItem 44→48), Editor.kt(BarButton 40→48, 색 견본 2곳, 페이지 패널), MainActivity.kt(폴더 행 44→48, 접기 토글 20×44→32×48)
- 핵심: IconBtn은 호출부 size(32/34/36)와 무관하게 레이아웃 48dp 이상. 색 견본은 원 24dp 유지, 눌리는 높이 48dp(가로는 한 줄 10개라 24dp+간격, 폭 확대 시 480dp라 불가). 페이지 패널 6버튼(34dp)→북마크·페이지 추가·⋯(템플릿 저장/위·아래 이동/삭제는 메뉴). 이동·삭제는 가능한 때만 메뉴에 나타남.
- 부작용(추정): 눈에 보이는 크기가 바뀐 곳 — 사이드바 열기 버튼 42→48, 삭제 오버레이 28→48, 닫기류 28~36→48. 상단 바는 IconButton이 원래 48이라 변화 없음.
- 남김: 도구 팔레트 ToolGlyph(지시대로), 커스텀 펜 추가 상자 32/36dp·글꼴 선택 34dp·굵게/기울임 36dp(Compose 기본 48dp 히트 보정에 의존, 실기기 확인 필요), 검색창 38/44dp 입력란.
- 확인: assembleDebug. 못 한 것: 화면 배치.

## [A3] 글자 확대·상단 바 정리 — 완료(계산으로만 확인)
- 변경: Editor.kt(TopBar 재작성, TopBarMore·topBarNeed·topBarLevel 추가, BarButton showLabel), MainActivity.kt(고정 높이 → heightIn(min))
- 핵심: BoxWithConstraints 폭 + fontScale로 단계 0~3 선택. 0 전부 표시 / 1 버튼 글자 숨김(contentDescription 유지) / 2 읽기·설정·페이지·필기 숨기기를 ⋯로 / 3 야간·북마크·이미지·손가락 필기도 ⋯로. 실행 취소·다시 실행·검색·제목은 항상 노출. 폭 추정은 글자수×14sp×0.95×fontScale(계산이며 실측 아님). 컴팩트(<600dp) 분기는 기존 유지(이미 ⋯ 사용). 제목 부제 1줄 말줄임.
- 조합표(편집 모드, 이전 = 모두 표시했을 때 필요 폭 추정 → 이후 단계):
  - 가로 1줄: fs1.0 600dp 967 넘침→L3 / 840dp 넘침→L1 / 1280dp OK→L0. fs1.3 1044: 600→L3, 840→L1, 1280→L0. fs2.0 1224: 600→L3, 840→L1, 1280→L0(1224<1280, 제목 폭 여유 56dp로 빠듯).
  - 세로 2줄: 670(1.0)/726(1.3)/856(2.0): 600dp→L1, 840dp→1.0·1.3은 L0, 2.0은 L1, 1280dp→L0.
  - 즉 이전에도 가로 840dp 이하는 1.0배에서 이미 넘쳤다(추정).
- 높이: 상단 바 줄 높이는 IconButton 48dp가 이미 결정하므로 변화 없음(추정). 필기 영역 크기 변화 없음.
- 고정 높이 → heightIn(min): Editor 8곳, MainActivity 9곳(OutlinedTextField 1곳은 기본 56dp와 충돌해 고정 유지).
- 못 한 것: 실기기 확인, 실제 글자 폭 측정.

## [A4] 야간 모드 색 — 부분 완료
- 변경: Editor.kt(야간 종이 테두리, 흰 견본 안내·테두리, 주황 견본), Store.kt(기본 펜 "강조 마커" 주황)
- 한 것:
  - 종이 경계: 야간 edgePaint 0x33FFFFFF/1px → 0x70FFFFFF/2.5px(화면 전용, 내보내기 코드 무관). 약 1.1:1이던 경계가 흰 40% 선으로 보임(계산 추정).
  - 흰 견본: 야간에 종이와 같아지는 것은 NIGHT_MATRIX 설계(흰 종이→#1C1C1E)의 결과. 펜 설정에 야간 모드일 때만 한 줄 안내, 견본 테두리 muted, TalkBack 설명 추가.
  - 주황 견본 #D9772B → #C86214. 야간 표시 #BD6F33(4.4:1) → 약 5.5:1, 낮 대비도 3.2 → 4.0. 기본 펜 "강조 마커"도 같은 값(신규 노트 기본값만, 저장된 획은 그대로).
- 못 한 것(노랑): 야간 필기 레이어는 NIGHT_MATRIX(선형 4×5)를 필터로 씌워 그린다. 선형 변환으로는 "밝은 노랑만 밝게"가 불가능(노랑=흰−파랑 이라 밝기 반전하면 어두워짐). 노랑 보정을 완성 획에도 똑같이 적용하려면 야간 필기 레이어의 그리기 방식(획별 색 대체 또는 셰이더)을 바꿔야 하는데, 렌더링 변경 금지 규칙이라 건드리지 않음. nightColor만 고치면 그리는 중 획과 완성 획이 달라져 오히려 나빠짐.
  - 대안(사람이 결정): (a) 노랑 견본을 어두운 황금색 #967800으로 교체(야간 5.1:1, 낮 4.2:1, 하지만 색감이 올리브에 가까움), (b) 야간 레이어를 획별 색 대체 방식으로 바꾸고 UI 확인.
- 대비표(계산, 종이 #1C1C1E 기준, 변경 전후 동일 항목은 생략): 검정 11.0, 파랑 8.8/7.5, 빨강 7.2, 초록 5.2, 보라 5.5, 회색 4.6 변화 없음 / 주황 4.4→5.5 / 노랑 2.0 그대로 / 흰색 1.0 그대로(설계).
- 확인: assembleDebug. 못 한 것: 화면.

## [A5] 이름 통일·하드코딩 색·비활성 아이콘 — 완료
- 이름: README 제목, AndroidManifest label, 목록 화면 제목 모두 "NoteforME" → 환영 노트의 "Note for ME"를 "NoteforME"로 통일(근거: 3곳 중 3곳이 붙여 쓴 형태). 이미 만들어진 노트는 그대로.
- 토큰: Palette에 dangerSoft(라이트 #FBEAE8 / 다크 #3A2220), onAccent 추가, `pal.disabled`(muted 38%). PDF 배지는 pal.danger + dangerSoft(라이트 A1261B/FBEAE8, 다크 FF8A80/3A2220). 대비는 계산상 라이트 약 6:1, 다크 약 7:1 이상(추정).
- 하드코딩: 옮김 = MainActivity PDF 배지 2곳·FAB 아이콘색, Editor 자 패널 배경/테두리, 돋보기(확대 원) 배경 → pal 토큰. 남김(의도된 색) = 도구 그림 toolGlyph(2821~2867, 3209~3210), 자르기 어둡힘 3337·3426, 지우개 원 3640, 자 눈금 tick, 글상자 핸들(야간/낮 구분, 종이 위), PaperInk.
- 비활성 아이콘: 실행 취소/다시 실행(4곳), 검색 이전/다음(2곳) pal.line → pal.disabled. 페이지 패널 이동/삭제 버튼은 A2에서 메뉴로 옮겨 비활성 대신 숨김.
- 확인: assembleDebug. 못 한 것: 화면 색 확인.

## [A6] 스토어 스크린샷용 샘플 데이터 — 완료(생성 결과는 실행 못 해 미확인)
- 변경: 새 파일 app/src/debug/.../SampleData.kt(실제 구현), app/src/release/.../SampleData.kt(빈 스텁, available=false), Store.kt(createForSample internal 래퍼), MainActivity.kt(FAB 메뉴에 "샘플 데이터 만들기 (디버그)" — SampleData.available일 때만)
- 구성: 폴더 3(수업·업무·아이디어), 노트 9, 노랑 펜·이모지 없음. 형광펜은 연두. 손글씨 느낌 곡선은 고리진 사인 곡선 코드 생성.
- 스크린샷 용도 표: 가로 필기=「국어 필기: 현대시」(줄노트+곡선 획+형광펜+글상자, 2쪽) / 야간=「독서 메모: 야간」(night_ 설정 켜짐, 노랑 없음) / 목록=전체(9개, 쪽수 1~5·폴더 다양) / PDF 주석=「미적분 교재 (PDF)」(코드로 만든 2쪽 PDF에 형광펜·펜 주석) / 도구 설정용=「수학 노트: 도형과 좌표」(모눈 도형, 펜 색 견본 화면 배경으로).
- 릴리스 제외 확인: `assembleRelease` 성공(서명 없는 unsigned APK). 두 APK의 dex에서 샘플 문구 "현대시 감상" 검색 → debug 1건 / release 0건, 메뉴 라벨 "샘플 데이터 만들기"도 release 0건. SampleData.class는 release에 1390바이트 스텁만.
- 썸네일: 각 노트 생성 직후 store.writeThumb를 호출하는 코드. 실제 PNG 생성은 앱을 실행해야 확인 가능(미확인). 같은 FAB 항목을 여러 번 누르면 중복 생성됨(디버그 전용이라 방지 안 함).

## [B1] 디자인 토큰 — 완료(2커밋: Theme+MainActivity, Editor)
- 집계(치환 전, 합계): 글자 N.sp 103곳(13sp 38·14sp 17·12sp 14·15sp 12·16sp 3 등, Editor 63·MainActivity 34·Theme 6), RoundedCornerShape(N.dp) 93곳(10dp 33·8dp 13·12dp 17·16dp 9·18dp 5 등), 아이콘 size=N.dp 80곳.
- 토큰(Theme.kt): `Type` caption12/body14/bodyLarge16/title20/display24, `Radius` small8/medium12/large18, `Dim` touch48·iconSmall16·iconMedium18·icon20·iconLarge22. MaterialTheme에 typography(bodyLarge/Medium/Small·labelLarge/Medium을 토큰 값으로, 줄 높이는 M3 기본 유지)와 shapes(small/medium/large) 연결.
- 매핑: 11·12→caption, 13·14→body(13sp 38곳이 +1sp), 15·16·17→bodyLarge, 18·20·21·22→title, 24→display / 6·8→small, 10·12·14→medium(10dp 33곳이 +2dp), 16·18·20→large / 아이콘은 16·18·20·22만 정확히 매칭.
- 전→후(literal 남은 수): sp 103→3, RoundedCornerShape 93→6, 아이콘 size 80→5 (Theme의 토큰 정의 5개 sp 제외).
- 예외(그대로): `fontSize=9.sp`(접기 ▶ 글리프), 10.sp(회전 라벨), MainActivity 436행 28.sp(빈 화면 제목류 큰 글자), RoundedCornerShape 2·4·24dp(썸네일/핸들/둥근 필), 아이콘 14·17·19·24·36·40dp 등 비표준 크기. 글상자의 사용자 글자 크기(t.size.sp)는 변수라 대상 아님.
- 눈에 띄는 변화(추정): 13sp 글자가 14sp로, 10dp 모서리가 12dp로 약간 커짐. 패널 폭이 좁은 곳에서 줄바꿈이 늘 수 있음(화면 미확인).
- 확인: assembleDebug 2회 통과. 못 한 것: 화면.

## [B2] 되돌리기 + 실제 저장 상태 — 완료(폴더 휴지통은 해당 없음)
- 변경: Theme.kt(Snacker·SnackVisuals·AppSnackHost·LocalSnacker, Ico.WARN), Store.kt(SaveStatus, saveStatus/lastSavedAt/retrySave, writeNoteAndIndexAsync에 결과 기록만 추가), MainActivity.kt(Library를 래퍼+LibraryContent로 분리, 스낵바 호스트), Editor.kt(EditorScreen 래퍼+EditorScreenContent, TopBar/PageProgressLabel, deletePage→Change?, undoIfLast)
- Toast 교체 15곳 전부: MainActivity 7(문서 열기 실패, 백업 성공/실패, 복원 성공/실패, 휴지통 이동, 복사 실패), Editor 8(PDF 내보내기 성공/실패 2, 이미지 열기 실패 2, 템플릿 저장, 템플릿 페이지 추가, 복사). "실패/열 수 없음"은 error=true(위험색 + 경고 아이콘 + 글자), 성공은 체크 아이콘 + 글자.
- 되돌리기: 노트 휴지통 이동 → "휴지통으로 이동했습니다 (N일 보관) [되돌리기]" 약 5초, 누르면 store.restore. 페이지 삭제(페이지 패널 ⋯ 메뉴) → "[되돌리기]"는 방금 한 삭제가 실행 취소 스택 맨 위일 때만 undo(그 사이 다른 편집이 있으면 거짓 undo를 막고 안내). 영구 삭제는 기존 확인 다이얼로그 그대로.
- 폴더: 이 앱의 폴더 삭제는 휴지통이 없고 즉시 삭제(내용은 위로 이동)라 되돌리기를 만들지 않음(복원 로직 추가는 범위 밖). 남은 일 후보.
- 저장 상태 흐름: 편집 → 800ms 뒤 saveNowAsync → writeNoteAndIndexAsync가 saveStatus=Saving, IO 큐에서 노트·인덱스 저장 결과를 runCatching으로 받아 성공이면 Saved+시각, 하나라도 실패면 Failed(+재시도용 스냅샷 보관). 대기 중 저장이 모두 끝났을 때만 상태를 확정. 라벨: "저장 중…" / "저장됨 HH:mm" / "저장 실패(탭하여 재시도)"(경고 아이콘+위험색+탭 재시도). 실패 시 스낵바에도 "다시 시도". 저장 로직 본체는 변경 없음.
- 한계: 편집 직후 800ms 디바운스 동안은 아직 "저장됨"으로 보임(composition에서 ed.version을 읽으면 전체 리컴포지션이 생겨 일부러 관찰하지 않음). 썸네일 저장·즉시 저장 경로(onStopSave는 같은 함수 사용)는 동일하게 반영.
- 확인: assembleDebug. 못 한 것: 화면, 실제 저장 실패 재현.

## [B3] 움직임 정리 + 색 의존 제거 — 완료(체감은 실기기 필요)
- 변경: Editor.kt(팔레트 물리값, reduceMotion 상태·설정 행·한 줄 설명, BarButton 점), Theme.kt(IconBtn on= 점 배지), MainActivity.kt(화면 전환 scale 폭)
- 팔레트(DraggableToolPaletteOverlay) 수치 전→후: 놓은 뒤 관성 속도 계수 0.14→0.08, 감쇠비 0.48→0.75; 기울기 회전 초속 ±110→±50(최소 28→14), 감쇠 0.36→0.65; 젤리 초속 1.0~2.4→0.6~1.2, 감쇠 0.40→0.70, 스케일 변형 0.045/0.035→0.02/0.015; 끌 때 기울기 ±14°→±7°·감쇠 0.55→0.8, 흔들림 ±5.5→±3·감쇠 0.50→0.8; 도킹 변경 시 회전 34→16·젤리 1.1→0.6. 필기 입력 경로는 건드리지 않음(그리기 레이어의 graphicsLayer 값만 변경).
- 움직임 줄이기: 설정 패널에 스위치(앱 공통, SharedPreferences "reduceMotion"). 켜지거나 시스템 ANIMATOR_DURATION_SCALE==0이면 놓은 뒤 관성·흔들림·젤리와 끌 때 기울기·흔들림을 모두 끔(접힘·메뉴 슬라이드 등 기능적 모션은 유지).
- 색 의존 제거: 야간·필기 숨기기·북마크·검색·자(IconBtn)와 손가락 필기(BarButton)가 켜지면 아이콘 모서리에 작은 채운 점 + 기존 stateDescription. 필기 숨기기는 눈/눈 가림 아이콘 교체, 읽기 모드는 버튼 글자(편집/읽기) 교체로 이미 색 외 단서 있음.
- 화면 전환: scale 0.88→0.95(열기), 1.06→1.03(퇴장), 닫기 쪽도 대칭으로 줄임. 길이(260/220ms)는 그대로.
- 설정 한 줄: "앱 화면 색은 기기의 다크 모드를 따라가고, 야간 모드는 노트마다…".
- 확인: assembleDebug. 못 한 것: 팔레트를 놓을 때의 실제 느낌, 점 위치.

## [B7] 손바닥 오터치 점검 — 완료(문서만, 구현 안 함)
- 산출: docs/손바닥-오터치-검토.md. 입력 처리 코드 수정 없음.
- 요지: 필기 중 손가락 무시(penId 검사)는 있음, 호버·접촉 면적·펜 직후 보류는 없음. 손가락 필기 ON이면 손바닥이 곧 필기. 휴대폰 기본 하단 도킹은 오터치 가능 위치(추정). 환영 노트 3쪽 손잡이(⠿) 설명은 실제와 일치, "던져보세요"·"야간 모드 스위치" 표현은 수정 제안만.
- 못 한 것: 실기기 확인 전부.

## [B6] 글꼴 용량 — 완료(문서만, 구현 안 함)
- 산출: docs/글꼴-용량-검토.md.
- 핵심 발견: ① 글꼴 8개는 원본 20.1MB지만 APK 안에서는 압축되어 약 7.6MB. ② 글꼴은 UI가 아니라 노트 글상자·PDF 내보내기·문서 변환에서만 사용. ③ 주아체는 이미 한글 2,367자만 포함. ④ fontTools로 KS X 1001 2,350자 서브셋을 계산하면 압축 기준 7.8→2.6MB(약 5.2MB 절감). ⑤ APK의 진짜 큰 덩어리는 classes.dex 합 24.7MB(R8 꺼짐). 추천: 서브셋(확장형)이되 R8과 PDF 폴백 확인을 먼저.
- 못 한 것: 서브셋 적용·APK 실측·누락 테스트(3,000자 빈도표 없음).

## [B4] 문자열 리소스 분리 + 영어 — 부분 완료(코드 기준)
- 완료: MainActivity 102곳, Editor 220곳, Store 37곳(펜 이름·기본 템플릿·환영 노트·오류 문구 일부)을 strings.xml(values / values-en, 약 259개)로 이동. 비컴포저블은 S.get 사용. BACKGROUNDS·DEFAULT_PENS·BUILTIN_TEMPLATES는 로케일 반영을 위해 getter로 변경.
- 의도적으로 한글 유지: 파서용 "쪽" 접미사 제거, Log 문구, 디버그 전용 "샘플 데이터" 항목, Store의 error("…") 내부 예외 5건, 주석.
- 남은 것: Theme.kt 글꼴 이름 라벨 8개(APP_FONTS), Export.kt 1곳, DocumentConverter.kt 4곳, 미사용 리소스 ed_p 정리. 영어 글꼴 폴백(나눔 계열은 한글 중심)은 코드로만 점검, 실기기 확인 필요.
- 확인: assembleDebug 통과. 못 한 것: 영어 UI 화면, 문구 길이로 인한 줄바꿈·잘림.
- 커밋: 57374b6, 1acaff9, a366dd6

## [B5] 큰 화면 — 부분 완료
- 변경: build.gradle.kts에 material3-window-size-class 추가(BOM 관리, 동기화 성공), MainActivity 라이브러리의 사이드바 판단을 방향(isPortrait)에서 WindowWidthSizeClass.Expanded(≥840dp)로 변경.
- 폭 등급별: Compact(<600dp) 폰 레이아웃 유지 / Medium(600~839dp) 사이드바 토글 오버레이 / Expanded 상시 사이드바 + 그리드. 노트 열기는 전체 화면 그대로(2분할 편집 없음).
- 도구 팔레트 barPos는 화면 비율(0~1)로 저장·coerceIn 되어 창 폭이 바뀌어도 화면 안에 머무는 것으로 코드 확인. 폴더블 전환 시 상태 보존은 configChanges에 screenLayout이 이미 있어 재생성이 없는 것으로 코드만 확인.
- 알려진 한계: 실험적 API(@OptIn) 사용. 에디터의 compact(<600dp) 기준은 그대로.
- 확인: assembleDebug, testDebugUnitTest 통과. 못 한 것: 태블릿·분할 화면·폴더블 화면 전체.
- 커밋: d615b46
