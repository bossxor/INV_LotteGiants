# 일정·경기 상세 회귀 확인

- Android에서 같은 날짜를 열고 점수 변경 후 당겨서 새로고침하면 날짜 캐시를 우회한다. 자동 조회의 캐시는 유지한다. Fake API 회귀 테스트는 `ScheduleSourceTest.manualRefreshReplacesCachedScoreForTheSelectedDay`.
- Android에서 경기 A의 응답을 지연시키고 경기 B를 연 뒤 A 응답을 완료한다. B만 표시해야 한다. 상세를 닫거나 같은 경기를 다시 연 경우도 이전 화면으로 되돌아오지 않아야 한다.
- Android SDK 및 실기 없이 실행하지 못한 검증을 위에 구분해 적었다. 실제 경기 서버에는 접속하지 않았다.
