# 집관: KBO 스코어 앱 | 사용자 관점 검수

기준: 기본 브랜치 main · [9e1645d0](https://github.com/bossxor/INV_LotteGiants/commit/9e1645d008565f9a7a014c822f63a4a5364c3510) · 2026-12-19

## 먼저 고칠 것: 잘못 선택한 JSON이 기존 즐겨찾기를 덮을 수 있음

**P1 · 코드 경로 확인, 기기 재현 대기.** 설정 복원은 선택한 JSON을 바로 역직렬화해 저장한다. 모든 백업 필드에 기본값이 있고, 버전 검사를 거치지 않으며, 가져온 즐겨찾기로 현재 목록을 교체한다. 따라서 빈 JSON 객체도 정상 백업처럼 취급되어 기존 목록을 비울 수 있다. [백업 형식](https://github.com/bossxor/INV_LotteGiants/blob/9e1645d008565f9a7a014c822f63a4a5364c3510/app/src/main/java/com/bossxor/lottegiants/data/UserSettingsBackup.kt#L6-L25) · [목록 교체](https://github.com/bossxor/INV_LotteGiants/blob/9e1645d008565f9a7a014c822f63a4a5364c3510/app/src/main/java/com/bossxor/lottegiants/data/SnapshotStore.kt#L625-L650) · [파일 선택→복원](https://github.com/bossxor/INV_LotteGiants/blob/9e1645d008565f9a7a014c822f63a4a5364c3510/app/src/main/java/com/bossxor/lottegiants/ui/screens/SettingsScreen.kt#L706-L722)

- 안전한 재현 절차: 테스트 기기에 가상의 즐겨찾기를 넣고 빈 객체 파일을 설정 복원에서 선택. 사용자 실데이터에서는 시험하지 않는다. **완료 기준:** 형식 누락·미지원 버전이면 기존 설정을 그대로 두고, 정상 백업이면 팀과 즐겨찾기 개수를 미리 보여 준 뒤 적용한다.
- **P2 · 저장 결과 오안내.** 문서 제공자가 출력 스트림을 null로 반환하면 파일 쓰기는 생략되지만 성공 메시지가 표시되는 분기가 있다. null을 실패로 처리하고 비어 있는 파일을 성공으로 안내하지 않는 테스트를 추가하자. [파일 쓰기와 성공 메시지](https://github.com/bossxor/INV_LotteGiants/blob/9e1645d008565f9a7a014c822f63a4a5364c3510/app/src/main/java/com/bossxor/lottegiants/ui/screens/SettingsScreen.kt#L694-L703)
- **P2 · 초보자 안내.** 첫 화면 문서에는 기능과 개발 검증 이력이 섞여 있다. 설치 조건(Android 12 이상), 응원팀 선택, 알림 권한, 첫 위젯 추가를 첫 네 단계로 모으고 상세 버전 이력은 분리할 만하다. [개요](https://github.com/bossxor/INV_LotteGiants/blob/9e1645d008565f9a7a014c822f63a4a5364c3510/README.md#L3-L16) · [설정 목록](https://github.com/bossxor/INV_LotteGiants/blob/9e1645d008565f9a7a014c822f63a4a5364c3510/README.md#L81-L89) · [지원 OS](https://github.com/bossxor/INV_LotteGiants/blob/9e1645d008565f9a7a014c822f63a4a5364c3510/app/build.gradle.kts#L12-L19)

## 이번 검증과 한계

저장소 루트에서 아래 읽기 전용 검사를 실행해 Android XML **46개 파싱 성공**. 이는 Android 빌드 또는 사용자 설정 복원 성공을 뜻하지 않는다.

```sh
python3 -c "import pathlib,xml.etree.ElementTree as E; f=list(pathlib.Path('app/src/main').rglob('*.xml')); [E.parse(p) for p in f]; print(len(f),'XML OK')"
```

Android SDK·adb 및 캐시된 Gradle 배포본이 확인되지 않아 `./gradlew --offline :app:testDebugUnitTest`와 실기 테스트는 실행하지 않았다. README의 단위 테스트 261건은 저장소의 과거 기록이다. 실제 경기 서버·알림·자동 업데이트에는 접속하지 않았다.
