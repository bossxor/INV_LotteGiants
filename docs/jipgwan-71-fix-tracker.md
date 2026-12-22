# 집관 결함 71건 수정 추적

기준: 2026-12-19 결함 찾기에서 채택한 71건, 앱 기준 `a3440db`. 검토 후보이며 정식 배포가 아닙니다. 목록의 로컬·합성 검사와 GitHub 통합 검사를 구분합니다.

| ID | 구역 | 이슈 | 수정 후보 | 로컬 확인 범위 |
|---|---|---|---|---|
| C1 | 달력 | 다른 팀의 일부 시즌 응답이 선택 팀의 월간 경기까지 숨김 | c1354b8 | portable regression 13 green, including C9/C10 real controller controls |
| C2 | 달력 | 오전 5시 넘겨도 달력의 오늘 표시가 이전 날짜로 남음 | c1354b8 | portable regression 13 green, including C9/C10 real controller controls |
| C3 | 달력 | 다른 팀 경기만 있는 날에 점을 찍고 선택 팀 화면에는 무경기로 표시 | c1354b8 | portable regression 13 green, including C9/C10 real controller controls |
| D1 | 데이터 | 날씨 current가 빠졌는데 0°C·맑음, 15분 캐시 | a2972a8 | Kotlin policy candidate; integrated native pending |
| D2 | 데이터 | 이전 구장의 늦은 응답이 현재 구장 날씨 및 저장소를 덮음 | a2972a8 | Kotlin policy candidate; integrated native pending |
| D3 | 데이터 | 모르는 구장 이름에 응원팀 홈구장 좌표를 붙여 조회 | a2972a8 | Kotlin policy candidate; integrated native pending |
| D4 | 데이터 | 성공이 아닌 순위 응답을 무기록 처리해 기존 순위 삭제 | 62732b1 | source candidate and intended JVM tests |
| D5 | 데이터 | 수동 순위 새로고침도 5분 캐시만 반환 | 62732b1 | source candidate and intended JVM tests |
| W1 | 알림·위젯 | 오래된 LIVE 경기가 오늘 예정 경기보다 우선되어 게시 | 93afa6d | date/session selector candidate, direct JVM pending |
| W2 | 알림·위젯 | 미리보기 카드가 실제 알림 ID를 덮고 원상 복구 없음 | e55a2f8 | isolated preview ID/open/dismiss/expiry, all three acceptance, no real device |
| W5 | 알림·위젯 | 점수 갱신이 일어나면 날씨 TTL이 계속 연장되어 다른 구장까지 이전 값 표시 | cd9fab9 | integration retained D missing weather guard, independent weather fetchedAt+venue |
| W6 | 알림·위젯 | 위젯 현재 타자 사진이 공식 코드 대신 양 팀 첫 이름 일치로 붙음 | c115b8f | exact player identity candidate, local synthetic pending |
| L1 | 경기 화면 | 원정 승률 80%만 오면 홈 승률도 80% 표시 | 83d00fb | exact Kotlin 6 matching RED and six Green, Compose/native pending |
| L2 | 경기 화면 | 더블헤더 2차전에 1차전 승률 그래프를 노출 | 975d5f4 | actual same/cross-game live fixture, 3 matched RED then GREEN; data independently reran |
| L3 | 경기 화면 | 미상 구종 때문에 다음 공들 라벨이 한 칸씩 밀림 | f1107e1 | 7 presentation fixture RED then GREEN; UTC KBO countdown source wired |
| L4 | 경기 화면 | 득점 필터가 득점 실패를 포함하고 실제 홈인을 숨김 | f1107e1 | 7 presentation fixture RED then GREEN; UTC KBO countdown source wired |
| L5 | 경기 화면 | 시작 카운트다운이 고정돼 시간 지나도 바뀌지 않음 | f1107e1 | 7 presentation fixture RED then GREEN; UTC KBO countdown source wired |
| R1 | 선수 | 팀 전환 후 오프라인이면 이전 팀 명단이 새 팀 이름 아래 표시 | 71bb04a | actual roster controller/LatestRequest 2 green |
| R2 | 선수 | 등번호 검색 결과 0건을 명단 없음·새로고침으로 표시 | 60fa778 | roster search helper tests 4 green; refresh/profile work source wiring; Compose pending |
| R3 | 선수 | 공식 전체 명단 오류 뒤 1군 응답으로 캐시 덮어써 퓨처스 소실 | a2f6469 | policy 2 RED/3 GREEN |
| R4 | 선수 | 당겨서 새로고침이 즐겨찾기 성적은 갱신하지 않음 | 60fa778 | roster search helper tests 4 green; refresh/profile work source wiring; Compose pending |
| R5 | 선수 | 즐겨찾기 추가 검색은 응원팀 타이틀 순위 선수만 검색 | 60fa778 | roster search helper tests 4 green; refresh/profile work source wiring; Compose pending |
| A1 | 접근성·설정 | 전체 알림 꺼진 채 다시 표시가 성공 토스트+설정 켬, 실제 게시 없음 | 538abb7 + 667e4d3 | service+UI source; pending integrated build |
| A2 | 접근성·설정 | 위젯 배경 투명도 100%가 실제로는 완전 불투명 | 9b8f8ea | source wiring; Android build pending |
| A3 | 접근성·설정 | 합성 백업 가져오기 미리보기에서 회전하면 확인 화면 소실 | 9b8f8ea | source wiring; Android build pending |
| A4 | 접근성·설정 | 흰색 대 라이브 이닝 초록 배지 대비 2.11:1 | 6ad938a | source and contrast arithmetic; native pending |
| A5 | 접근성·설정 | OS 정확한 알람 허용 후 화면 진단 상태가 예전 값 | 9b8f8ea | source wiring; Android build pending |
| L6 | 경기 화면 | 더블헤더 2차전 사전알림이 진행 중 1차전 대신 2차전을 선호 | bf54e8a | scheduled notification removes override preferred game, source pending |
| L7 | 경기 화면 | 종료 경기 최종 승리가 남은 취소 코드 때문에 취소 처리 | 83d00fb | exact Kotlin 6 matching RED and six Green, Compose/native pending |
| W8 | 알림·위젯 | 소형 위젯에서 상대 로고를 끄면 상대 이름을 식별할 수 없음 | 6fef161 | compact label source; Android UI pending |
| D6 | 데이터 | 한 이닝만 조회 실패해도 전체 문자중계를 완료 처리하고 재시도 차단 | beec9b0 | source candidate; wait reviewer confirmation |
| D7 | 데이터 | 이닝이 3에서 2로 뒤늦게 되돌아와도 캐시 미래 이닝 표시 | beec9b0 | source candidate; wait reviewer confirmation |
| D8 | 데이터 | 중계 정정이 있어도 이미 저장된 과거 이닝을 다시 조회하지 않음 | beec9b0 | source candidate; wait reviewer confirmation |
| C5 | 달력 | 명단이 있는 상태에서 당겨 새로고침해도 표시할 진행 상태가 없음 | c1354b8 | portable regression 13 green, including C9/C10 real controller controls |
| L8 | 경기 화면 | 현재·이닝별 중계가 겹치면 같은 플레이 두 줄 표시 | beec9b0 | source candidate; wait reviewer confirmation |
| L9 | 경기 화면 | 과거 한 이닝 조회 실패가 정상 현재 점수의 라이브 반영까지 막음 | beec9b0 | source candidate; wait reviewer confirmation |
| L10 | 경기 화면 | 2아웃부터 수신된 중계의 첫 플레이를 0아웃으로 표시 | f1107e1 | 7 presentation fixture RED then GREEN; UTC KBO countdown source wired |
| R6 | 선수 | 팀 히스토리 로딩·실패가 모두 카드 없음으로 같은 상태 | 6ee0b82 | offline TeamHistory controller 1 RED / 3 GREEN; Compose pending |
| R7 | 선수 | 즐겨찾기의 최신 성적 옆에 이적 전 팀명 계속 표시 | 60fa778 | roster search helper tests 4 green; refresh/profile work source wiring; Compose pending |
| A6 | 접근성·설정 | 다른 응원팀 백업 복원 뒤 새 조회 실패하면 위젯에서 이전 팀 경기 열림 | ea048b9 | exact synthetic settings-store comparison; Native pending |
| A7 | 접근성·설정 | 응원팀 변경 저장 실패에도 확인창이 오류 없이 닫힘 | 9b8f8ea | source wiring; Android build pending |
| D9 | 데이터 | 순위·연승 필드가 없으면 정상 수신한 주간 타격·투구 추이도 숨김 | f5f29d1 | partial trend should be visible when meaningful values exist; portable fixture |
| C9 | 달력 | 등록·말소 공시가 빈 목록으로 정정돼도 달력 점이 남음 | c1354b8 | portable regression 13 green, including C9/C10 real controller controls |
| D10 | 데이터 | 과거 경기 선수 상세에 현재 시즌 성적 일부를 섞음 | c7736fc | source candidate; verify internal boundary and Gradle |
| L11 | 경기 화면 | 안타·실책·볼넷이 생략된 부분 중계가 공식 누적 수치를 0으로 덮음 | 83d00fb | exact Kotlin 6 matching RED and six Green, Compose/native pending |
| L12 | 경기 화면 | 포스트시즌 앱의 승률 제목이 상대 팀인데 그래프는 내 쪽 수치 | f1107e1 | 7 presentation fixture RED then GREEN; UTC KBO countdown source wired |
| L13 | 경기 화면 | 아직 치르지 않은 이닝을 화면 읽기가 ‘9회 점’으로 읽을 수 있음 | f1107e1 | 7 presentation fixture RED then GREEN; UTC KBO countdown source wired |
| R8 | 선수 | 실패 모양인 비어 있지 않은 KBO 등록 응답을 정상 ‘공시 없음’ 처리 | 3cf3301 | malformed rows actual Kotlin 5 green |
| W10 | 알림·위젯 | 시스템 앱 종료 후 특정 경기로 연 위젯 딥링크 목적지가 복원되지 않음 | fce2524 | 5 pure JVM route policy tests twice; actual cold start/system restore pending |
| W11 | 알림·위젯 | 서비스 시작 실패가 무제한 재시작 순환·실패 로그 증가로 이어짐 | bc1206f | bounded circular call source regression and test intent |
| A8 | 접근성·설정 | 선수 상세 시트가 화면 회전으로 사라짐 | df31b66 | source state and semantics; Android build pending |
| A9 | 접근성·설정 | 상대팀 라인업·타격 기록 화면을 돌리면 내 팀으로 바뀜 | 6ad938a | source and contrast arithmetic; native pending |
| A10 | 접근성·설정 | 선수 명단 팀 칩이 스크린 리더에 선택 상태를 전달하지 않음 | df31b66 | source state and semantics; Android build pending |
| D11 | 데이터 | 실제 타수 있는 .000 타율을 누락으로 보고 다른 값으로 덮거나 ‘—’ 표시 | c7736fc | source candidate; verify internal boundary and Gradle |
| L14 | 경기 화면 | 같은 날 위젯의 2차전 종료 점수 유지가 끝나면 1차전 점수로 되돌아감 | d5cd8e5 | widget latest final selection candidate, local synthetic pending |
| D12 | 데이터 | 선수 성적 조회 실패 시 알 수 없는 안타·홈런을 0으로 표시 | c7736fc | source candidate; verify internal boundary and Gradle |
| R10 | 선수 | 늦은 최근 공시 결과가 상세와 같은 화면 공시 상태를 다르게 만듦 | e2cbf17 + 71ac51e | controller async duplicate RED / 6 GREEN; merged with C9 evidence gates |
| L15 | 경기 화면 | 같은 타순의 대타에게 교체 전 선수의 시즌 타율이 붙음 | 83d00fb | exact Kotlin 6 matching RED and six Green, Compose/native pending |
| L16 | 경기 화면 | 라인업을 생략한 정상 점수 응답이 알려진 선수 명단/기록을 빈 목록으로 덮음 | 83d00fb | exact Kotlin 6 matching RED and six Green, Compose/native pending |
| L17 | 경기 화면 | 이닝별 타석 결과에서 초·말을 같이 묶어 0아웃(말)이 2아웃(초)보다 먼저 보임 | f1107e1 | 7 presentation fixture RED then GREEN; UTC KBO countdown source wired |
| R11 | 선수 | 경기와 무관한 로스터/즐겨찾기 선수 상세에 ‘오늘 0/0’ 표시 | a2900f7 | old actual fallback fixture RED / 2 GREEN |
| W12 | 알림·위젯 | 첫 스냅샷 전 위젯 딥링크로 연 더블헤더 2차전이 스냅샷 도착 후 1차전으로 바뀜 | fce2524 | 5 pure JVM route policy tests twice; actual cold start/system restore pending |
| A11 | 접근성·설정 | 공유 수신자가 A경기 이미지를 늦게 읽으면 B경기 이미지로 바뀜 | 29ff8cd + 0064c3c | actual Java file cache JUnit 3/3; native external sharing untested |
| A12 | 접근성·설정 | 영상 열기 실패 시 결과를 무시해 무반응 | 6ad938a | source and contrast arithmetic; native pending |
| A13 | 접근성·설정 | 현재 타자가 라인업 배경색으로만 표시되어 화면 읽기로 알 수 없음 | 6ad938a | source and contrast arithmetic; native pending |
| C10 | 달력 | 월간 새로고침에서 일부 날짜를 확인하지 못한 것뿐인데 그 날의 기존 결과가 사라짐 | c1354b8 | portable regression 13 green, including C9/C10 real controller controls |
| L18 | 경기 화면 | 초·말이 빠진 중계가 공식 9회말·홈 공격을 9회초·원정 공격으로 덮음 | 83d00fb | exact Kotlin 6 matching RED and six Green, Compose/native pending |
| D13 | 데이터 | KBO 점수만 정상 갱신되고 문자 API 응답이 없으면 같은 경기의 이전 중계 전체가 화면·저장에서 사라짐 | 975d5f4 | actual same/cross-game live fixture, 3 matched RED then GREEN; data independently reran |
| R12 | 선수 | 프로필 생년월일의 월·일 앞에 0이 없으면 같은 날짜인데 나이·학력 정보가 누락될 수 있음 | 4a0e4f1 | 1 RED and 6 GREEN candidate; integration pending |
| D14 | 데이터 | 수동 경기 새로고침 실패도 예전 점수를 최신처럼 처리하고 오프라인 경고를 지움 | 62732b1 | source candidate and intended JVM tests |
| L19 | 경기 화면 | 같은 투수 기록에는 85구가 있지만 라이브 빠른 갱신 후 요약에는 ‘—’ 표시 | 975d5f4 | actual same/cross-game live fixture, 3 matched RED then GREEN; data independently reran |

과거 별도 제보 중 공식 종료 점수가 오래된 중계에 덮이는 문제와, 서로 다른 공식 선수 ID에서 등번호를 이름만으로 복사하는 문제는 추가 수정했습니다. 두 건은 위 71건 집계에 포함하지 않습니다.

실기기 TalkBack, 삼성 Now Bar 상태, 실시간 외부 경기 데이터·공유 앱, 정식 서명 및 자동 업데이트는 별도 제품 확인 항목입니다.
