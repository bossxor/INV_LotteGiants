# Graph Report - LotteWidget  (2026-11-23)

## Corpus Check
- 179 files · ~150,357 words
- Verdict: corpus is large enough that graph structure adds value.
- Unclassified: 54 file(s) not represented in the graph (top: .xml 46, .properties 2, .mdc 1)
- WARNING: 54 of 233 files seen (23%) have no supported extractor and are missing from this graph entirely. It may look complete while representing only part of the codebase.

## Summary
- 2352 nodes · 7023 edges · 113 communities (76 shown, 37 thin omitted)
- Extraction: 93% EXTRACTED · 7% INFERRED · 0% AMBIGUOUS · INFERRED: 465 edges (avg confidence: 0.85)
- Token cost: 0 input · 0 output

## Community Hubs (Navigation)
- Snapshot Coordination
- Roster & Player Search
- Race & Standings Pulse
- Naver Game DTOs
- Live Event Cursor & Scores
- Live UI Diamond Cards
- App Scaffold & Tabs
- GitHub Update Installer
- Players Entry Board
- SnapshotStore Settings
- Team Icon Generator
- Alert Dispatch Pipeline
- Now Bar Live Cards
- Win Prob & Weather
- Pitch Zone Charts
- Theme & Hero Cards
- Team History & Launcher
- Alerts & Work Journal
- Notification & Live Service
- Player Detail Sheet
- Named Bases Scoring
- KBO Game Helpers
- Game Preview Models
- Widget Team Assets
- Standings Table UI
- Ruta Extras & Weather API
- Player Source Detail
- Score Alert Logic
- CI Publish Secrets
- MainViewModel
- Team Focus Helpers
- Live Display Settings
- Alert Presets Policy
- Win Probability Math
- Repository & Alarm Poll
- KBO Schedule Source
- Player Biography
- Relay Substitutions
- Relay Grouping
- Live Score Service
- KeyPlay
- RutaApi
- NotificationType
- ScoringPlay
- GameSchedulerWorker
- KboBoxScoreResponse
- LotteGameInfo
- GameEventPlan
- RelayText
- TitleRankEntry
- NowBarText
- AlertPolicySnapshot
- TeamSwitcher
- KboOfficialGame
- KboMobileApi
- KeuboApi
- EntryDayResult
- AlertWatchGate
- KboTableParser
- RosterNotifyPlan
- KboOfficialDecodeTest
- notify dashboard yml
- CrashGuard
- AlertPollCoordinator
- AlertPollGate
- PostseasonPeriodFocusTest
- MainActivity
- PostseasonFocusTest
- KboDayTest
- GiantsRepository focus 파라미터화
- SharedFetchCanceledException
- GiantsApp
- RunnerOrderFromRelayTest
- RecordDisplayScope
- GameAlarmReceiver
- ScoreShare
- TeamSeasonOverTest
- KboIntSerializer
- CalendarController
- KboRosterResponse
- PlayerRosterController
- PostseasonNaverGameIdTest
- NowBarArt kt
- KT Wiz
- CHANGWON
- Navy Red White Color
- LiveLeadWindowTest
- Stadium Floodlight Towers
- PostseasonMvpTest
- PostseasonRealLabelTest
- InstallResultReceiver
- GWANGJU
- Baseball Home Plate
- Lotte Giants LT
- Home Plate Emblem
- Gocheok Sky Dome
- StadiumWeather
- DAEJEON
- DAEGU
- CanceledGameTest
- LatestRequestTest
- StandingStreakTest
- Overlay
- State
- LatestRequest kt

## God Nodes (most connected - your core abstractions)
1. `LotteGameInfo` - 144 edges
2. `SnapshotStore` - 119 edges
3. `MainViewModel` - 75 edges
4. `LiveSnapshot` - 55 edges
5. `MiniGame` - 53 edges
6. `kboToday()` - 49 edges
7. `NotificationType` - 46 edges
8. `GameStatus` - 42 edges
9. `KboOfficialGame` - 36 edges
10. `teamCodeToName()` - 36 edges

## Surprising Connections (you probably didn't know these)
- `앱 이름 집관` --semantically_similar_to--> `집관`  [INFERRED] [semantically similar]
  .cursor/plans/백업과_팀별_런처_아이콘_c783c382.plan.md → README.md
- `하단 탭 구성` --semantically_similar_to--> `선수 탭`  [INFERRED] [semantically similar]
  README.md → .cursor/plans/알림_ui_선수탭.md
- `2.0.82 알림 마스터 스위치` --semantically_similar_to--> `알림 마스터 masterEnabled`  [INFERRED] [semantically similar]
  작업일지.md → docs/architecture.md
- `2.0.81 FAST_POLL ANR 수정` --semantically_similar_to--> `AlarmPollWorker`  [INFERRED] [semantically similar]
  작업일지.md → docs/architecture.md
- `회귀 금지: 내 팀 기준` --conceptually_related_to--> `내 팀 전환 기능 (2.0.2)`  [INFERRED]
  작업일지.md → .cursor/plans/내_팀_전환_기능_c559c346.plan.md

## Import Cycles
- None detected.

## Hyperedges (group relationships)
- **내 팀 코드 데이터 흐름** — _cursor_plans_내_팀_전환_기능_c559c346_plan_snapshotstore_myteamcode, _cursor_plans_내_팀_전환_기능_c559c346_plan_giantsrepository, _cursor_plans_내_팀_전환_기능_c559c346_plan_livesnapshot_myteamcode, _cursor_plans_내_팀_전환_기능_c559c346_plan_teamswitcher, _cursor_plans_내_팀_전환_기능_c559c346_plan_launchericon [EXTRACTED 1.00]
- **알림 계산·발행 파이프라인** — docs_architecture_eventdetector, docs_architecture_gameeventreducer, docs_architecture_alertdispatcher, docs_architecture_masterenabled [EXTRACTED 1.00]
- **EGM architecture.md 리뷰 스테이지** — docs_egm_review_zoom_out_report_anti_weeds, docs_egm_review_comprehension_report_glossary_gaps, docs_egm_review_critic_report_feature_spec_mismatch, docs_egm_review_intermediate_zoom_out_report_stage5_open, docs_egm_review_implementation_readiness_report_code_drift, docs_egm_review_consolidated_review_report_egm_consolidated [EXTRACTED 1.00]
- **HH Daejeon Stadium Launcher Identity** — app_src_main_res_drawable_nodpi_ic_launcher_art_hh_daejeon, app_src_main_res_drawable_nodpi_ic_launcher_art_hh_stadium_emblem, app_src_main_res_drawable_nodpi_ic_launcher_art_hh_home_plate, app_src_main_res_drawable_nodpi_ic_launcher_art_hh_orange_navy_palette [EXTRACTED 1.00]
- **HT Gwangju Stadium Emblem Composition** — app_src_main_res_drawable_nodpi_ic_launcher_art_ht_stadium_roof, app_src_main_res_drawable_nodpi_ic_launcher_art_ht_gwangju, app_src_main_res_drawable_nodpi_ic_launcher_art_ht_home_plate, app_src_main_res_drawable_nodpi_ic_launcher_art_ht_shield_emblem [EXTRACTED 1.00]
- **Suwon Stadium Branding Motif** — app_src_main_res_drawable_nodpi_ic_launcher_art_kt_suwon_text, app_src_main_res_drawable_nodpi_ic_launcher_art_kt_stadium_shield, app_src_main_res_drawable_nodpi_ic_launcher_art_kt_floodlight_towers, app_src_main_res_drawable_nodpi_ic_launcher_art_kt_home_plate_tip [EXTRACTED 1.00]
- **Jamsil Stadium Emblem Composition** — app_src_main_res_drawable_nodpi_ic_launcher_art_lg_stadium_roof_structure, app_src_main_res_drawable_nodpi_ic_launcher_art_lg_magenta_floodlight_towers, app_src_main_res_drawable_nodpi_ic_launcher_art_lg_jamsil_shield_banner, app_src_main_res_drawable_nodpi_ic_launcher_art_lg_home_plate [EXTRACTED 1.00]
- **LT Sajik Stadium Launcher Identity** — app_src_main_res_drawable_nodpi_ic_launcher_art_lt, app_src_main_res_drawable_nodpi_ic_launcher_art_lt_sajik_stadium, app_src_main_res_drawable_nodpi_ic_launcher_art_lt_sajik_banner, app_src_main_res_drawable_nodpi_ic_launcher_art_lt_home_plate, app_src_main_res_drawable_nodpi_ic_launcher_art_lt_stadium_lights, app_src_main_res_drawable_nodpi_ic_launcher_art_lt_lotte_giants [INFERRED 0.85]
- **NC Changwon Stadium Emblem Composition** — app_src_main_res_drawable_nodpi_ic_launcher_art_nc_stadium_roof, app_src_main_res_drawable_nodpi_ic_launcher_art_nc_changwon, app_src_main_res_drawable_nodpi_ic_launcher_art_nc_home_plate, app_src_main_res_drawable_nodpi_ic_launcher_art_nc_shield_emblem [EXTRACTED 1.00]
- **Jamsil Stadium Badge Motif** — app_src_main_res_drawable_nodpi_ic_launcher_art_ob, app_src_main_res_drawable_nodpi_ic_launcher_art_ob_jamsil_stadium, app_src_main_res_drawable_nodpi_ic_launcher_art_ob_home_plate, app_src_main_res_drawable_nodpi_ic_launcher_art_ob_stadium_floodlights, app_src_main_res_drawable_nodpi_ic_launcher_art_ob_stadium_roof [EXTRACTED 1.00]
- **Incheon Stadium Crest Composition** — app_src_main_res_drawable_nodpi_ic_launcher_art_sk_stadium_roof, app_src_main_res_drawable_nodpi_ic_launcher_art_sk_floodlight_towers, app_src_main_res_drawable_nodpi_ic_launcher_art_sk_incheon_banner, app_src_main_res_drawable_nodpi_ic_launcher_art_sk_home_plate, app_src_main_res_drawable_nodpi_ic_launcher_art_sk_shield_crest [EXTRACTED 1.00]
- **Daegu Stadium Branding Motif** — app_src_main_res_drawable_nodpi_ic_launcher_art_ss_daegu, app_src_main_res_drawable_nodpi_ic_launcher_art_ss_stadium_emblem, app_src_main_res_drawable_nodpi_ic_launcher_art_ss_home_plate, app_src_main_res_drawable_nodpi_ic_launcher_art_ss_floodlights [EXTRACTED 1.00]
- **WO Gocheok stadium brand mark** — app_src_main_res_drawable_nodpi_ic_launcher_art_wo_launcher_art, app_src_main_res_drawable_nodpi_ic_launcher_art_wo_stadium_dome_emblem, app_src_main_res_drawable_nodpi_ic_launcher_art_wo_gocheok_banner, app_src_main_res_drawable_nodpi_ic_launcher_art_wo_home_plate, app_src_main_res_drawable_nodpi_ic_launcher_art_wo_gocheok_sky_dome [EXTRACTED 1.00]
- **Sajik Stadium Badge Visual System** — tools_team_icons_src_sajik_badge_sajik_stadium_badge, tools_team_icons_src_sajik_badge_sajik_wordmark, tools_team_icons_src_sajik_badge_shield_emblem, tools_team_icons_src_sajik_badge_stadium_roof_truss, tools_team_icons_src_sajik_badge_floodlight_towers, tools_team_icons_src_sajik_badge_home_plate_motif [EXTRACTED 1.00]

## Communities (113 total, 37 thin omitted)

### Community 0 - "Snapshot Coordination"
Cohesion: 0.06
Nodes (24): SnapshotCoordinator, SnapshotIdentity, SnapshotKind, FULL, LIVE, SnapshotRequest, widgetFooterLine(), dhSuffix() (+16 more)

### Community 1 - "Roster & Player Search"
Cohesion: 0.06
Nodes (11): KboPlayerSearchParser, KboRegisterAllParser, RosterSource, SingleFlight, TimedSourceCache, EntryPlayer, KboPlayerSearchParserTest, KboRegisterAllParserTest (+3 more)

### Community 2 - "Race & Standings Pulse"
Cohesion: 0.07
Nodes (42): formatDateRange(), formatEndedResult(), formatGamesAbs(), formatHomeAwayRemaining(), formatMdDate(), formatRemainingOpponents(), formatRemainingSeries(), formatUpcomingLine() (+34 more)

### Community 3 - "Naver Game DTOs"
Cohesion: 0.07
Nodes (50): EntryDto, EntryPlayerDto, GameDto, GameStateDto, HotColdZoneDto, InningScoreDto, LineupBatterDto, LineupDto (+42 more)

### Community 4 - "Live Event Cursor & Scores"
Cohesion: 0.08
Nodes (14): LegacyCursor, LiveEventCursor, parseCursorStatus(), reconcileScores(), ScoreLedger, ScoreReconciliation, ScoreRecord, ScoreUpdate (+6 more)

### Community 5 - "Live UI Diamond Cards"
Cohesion: 0.10
Nodes (45): DiamondView(), PlayerAvatar(), ScoreBoard(), SectionCard(), SectionHeader(), BatterRecordCard(), buildRelayInningKeys(), DetailLoadError() (+37 more)

### Community 6 - "App Scaffold & Tabs"
Cohesion: 0.05
Nodes (7): teamFullName(), teamHomeLabel(), AppScaffold(), BottomTab, CompactBottomBar(), ScreenTitle(), TeamHistoryScreen()

### Community 7 - "GitHub Update Installer"
Cohesion: 0.10
Nodes (14): GithubAsset, GithubRelease, InstallResult, DownloadFailed, Launched, NeedsPermission, UpdateChecker, UpdateCheckResult (+6 more)

### Community 8 - "Players Entry Board"
Cohesion: 0.07
Nodes (9): ChangeBlock(), EntryBoardScreen(), EntryDateChip(), MoveLine(), weekdayKo(), favoriteSeasonLine(), JerseyPlayerRow(), PlayersModeChip() (+1 more)

### Community 10 - "Team Icon Generator"
Cohesion: 0.08
Nodes (5): GenTeamIcons, Team, Map, Probe, Reds

### Community 11 - "Alert Dispatch Pipeline"
Cohesion: 0.08
Nodes (3): AlertBatch, AlertDispatcher, EventDetector

### Community 12 - "Now Bar Live Cards"
Cohesion: 0.09
Nodes (5): destination(), teamAccentColor(), NowBarContent, NowBarSides, nowBarSides()

### Community 13 - "Win Prob & Weather"
Cohesion: 0.10
Nodes (9): buildWinProbFromRelay(), extractRutaHighlight(), RutaHighlightClip, WeatherSource, widgetRaceLine(), estimateLotteWinProb(), matchesTeam(), teamKeuboId() (+1 more)

### Community 14 - "Pitch Zone Charts"
Cohesion: 0.09
Nodes (4): CountDots(), LegendDot(), PitchZoneChart(), SparklineChart()

### Community 15 - "Theme & Hero Cards"
Cohesion: 0.10
Nodes (18): stadiumWatermark(), ThemeMode, DARK, LIGHT, SYSTEM, CompactRefresh(), HeroCard(), OffDayHero() (+10 more)

### Community 16 - "Team History & Launcher"
Cohesion: 0.09
Nodes (6): LotteHistory, TeamHistory, TeamHistorySection, LauncherIcon, MyTeamSwitchTest, LauncherIconTest

### Community 17 - "Alerts & Work Journal"
Cohesion: 0.07
Nodes (30): 앱 이름 집관, 라이브 알림 BSO 세로, 득점권 알림 포맷, 오늘 등말소 변화 없음 알림, 선수 탭, AlarmPollWorker, AlertDispatcher / AlertBatch, EventDetector (+22 more)

### Community 19 - "Player Detail Sheet"
Cohesion: 0.12
Nodes (9): formatAvg(), heatColor(), HotColdZoneChart(), ZoneCell(), formatMeasurement(), PlayerDetailContent(), PlayerDetailSheet(), PlayerFace() (+1 more)

### Community 20 - "Named Bases Scoring"
Cohesion: 0.16
Nodes (10): advanceNamedRunners(), creditedRbi(), onlyOccupied(), resolvedRunnerName(), scoringDetailBody(), scoringPlays(), inferBasesAfterAdvance(), NamedBases (+2 more)

### Community 21 - "KBO Game Helpers"
Cohesion: 0.18
Nodes (25): delayBlob(), involvesTeam(), isPostseason(), isSuspendedGame(), livePriority(), pickKboLotte(), pickNaverLotte(), pickNaverPostseasonOrTeamGame() (+17 more)

### Community 22 - "Game Preview Models"
Cohesion: 0.12
Nodes (26): buildGamePreview(), toDomain(), toPreviewBatter(), toPreviewPitcher(), toRecentForm(), toDomain(), toCell(), GamePreview (+18 more)

### Community 23 - "Widget Team Assets"
Cohesion: 0.17
Nodes (9): isKboInitialLogoUrl(), kboTeamEmblemUrl(), normalizeKboImageUrl(), playerPhotoCandidates(), resolveTeamLogoUrl(), teamCodeFromLogoUrl(), teamLogoCandidates(), teamNameToCode() (+1 more)

### Community 24 - "Standings Table UI"
Cohesion: 0.16
Nodes (17): TeamLogo(), CompactSparkCard(), formatGb(), gamesBehindVsBase(), KeuboStyleCharts(), PostseasonCutLine(), RaceStatusCard(), RecentFormLine() (+9 more)

### Community 25 - "Ruta Extras & Weather API"
Cohesion: 0.14
Nodes (6): clearTeamCaches(), jsonDouble(), jsonString(), parseRutaWinRate(), RutaGameExtras, WeatherApi

### Community 26 - "Player Source Detail"
Cohesion: 0.17
Nodes (9): PlayerSource, isPitcherPosition(), LeaderPlayer, LineupSlot, PitcherLine, PlayerDetail, playerPhotoUrl(), PlayerDetailController (+1 more)

### Community 27 - "Score Alert Logic"
Cohesion: 0.18
Nodes (4): atBatForChance(), leadChangeTitle(), pickPlayerName(), ScoreAlertsTest

### Community 28 - "CI Publish Secrets"
Cohesion: 0.08
Nodes (24): GH_TOKEN, KEY_ALIAS, KEY_PASSWORD, KEYSTORE_BASE64, STORE_PASSWORD, jobs, publish, name (+16 more)

### Community 30 - "Team Focus Helpers"
Cohesion: 0.15
Nodes (21): mergeRunner(), gameCountdownLabel(), focusName(), involvesTeam(), isCanceledGame(), isCanceledGameStatus(), isTeamHome(), isWithinLiveLeadWindow() (+13 more)

### Community 31 - "Live Display Settings"
Cohesion: 0.09
Nodes (9): descriptionFor(), clampLiveLeadMinutes(), LiveDisplayMode, FULL, LOCK_NOW, STATUS_SCORE, liveLeadChipLabel(), liveLeadLabel() (+1 more)

### Community 32 - "Alert Presets Policy"
Cohesion: 0.17
Nodes (10): AlertPreset, ALL, FAVORITES, SCORING, isLiveOnlyExempt(), isQuietHour(), shouldEmitAlert(), toZone() (+2 more)

### Community 34 - "Repository & Alarm Poll"
Cohesion: 0.15
Nodes (3): GiantsRepository, AlertBootstrap, AlarmPollWorker

### Community 35 - "KBO Schedule Source"
Cohesion: 0.17
Nodes (5): KboGameListResponse, KboOfficialApi, ScheduleSource, ScheduleSourceTest, FakeApi

### Community 36 - "Player Biography"
Cohesion: 0.19
Nodes (11): biographyText(), parseKboBiography(), parseNaverBiography(), playerAge(), PlayerBiography, PlayerBiographySource, playerBirthDate(), schoolNames() (+3 more)

### Community 37 - "Relay Substitutions"
Cohesion: 0.16
Nodes (14): isPlateResult(), isRunnerMovement(), isPlateStart(), parseSubstitution(), resolvedAtBat(), Substitution, SubstitutionRole, BATTER (+6 more)

### Community 38 - "Relay Grouping"
Cohesion: 0.16
Nodes (16): classifyRelay(), groupRelayByOut(), isOutMakingPlay(), isOutResult(), nextBatOrder(), outDelta(), RelayBatterBlock, RelayKind (+8 more)

### Community 39 - "Live Score Service"
Cohesion: 0.15
Nodes (4): onBind(), onStartCommand(), pollLoop(), LiveScoreService

### Community 40 - "KeyPlay"
Cohesion: 0.17
Nodes (14): extractKeyPlays(), fillLineupFromPreview(), lineupSlotsFromPreview(), previewPosName(), formatPaceLine(), formatSelfClinchLine(), magicNumber(), racePulse() (+6 more)

### Community 41 - "RutaApi"
Cohesion: 0.18
Nodes (6): resolvedAccessToken(), RutaApi, RutaAuthData, RutaAuthRequest, RutaAuthResponse, RutaRefreshRequest

### Community 42 - "NotificationType"
Cohesion: 0.10
Nodes (20): NotificationType, CANCELED, CONCEDING, EIGHTH_INNING, EXTRA_INNINGS, FAVORITE_AT_BAT, FAVORITE_PITCHING, FAVORITE_ROSTER (+12 more)

### Community 43 - "ScoringPlay"
Cohesion: 0.20
Nodes (7): homerunRuns(), ScoringPlay, formatConcedeTitle(), formatHomerunTitle(), formatLotteScoreTitle(), runsKnown(), ScoreTitleRunsTest

### Community 45 - "KboBoxScoreResponse"
Cohesion: 0.17
Nodes (5): KboBoxScoreResponse, KboGridCell, KboGridRow, KboGridTableResponse, KboScoreBoardResponse

### Community 46 - "LotteGameInfo"
Cohesion: 0.19
Nodes (14): hotColdCellsFor(), LotteGameInfo, awayStarter(), basesLabel(), buildLiveCompactViews(), buildLiveRemoteViews(), buildScoreOnlyViews(), CardSides (+6 more)

### Community 47 - "GameEventPlan"
Cohesion: 0.18
Nodes (5): GameEventPlan, GameEventReducer, GameEventReduction, PlannedAlert, describePlayHow()

### Community 48 - "RelayText"
Cohesion: 0.15
Nodes (15): RelayText, outCountLabel(), basesKey(), ChanceAlert, detailTabIndex(), formatScoringChanceAlert(), leadOf(), looksLikePitch() (+7 more)

### Community 49 - "TitleRankEntry"
Cohesion: 0.16
Nodes (7): TitleRankEntry, buildTitleRanks(), LeadersScreen(), TitleCategory, TitlePlayerRow(), TitleSectionCard(), TitleTabChip()

### Community 51 - "AlertPolicySnapshot"
Cohesion: 0.15
Nodes (4): AlertPolicySnapshot, AlertHistoryItem, UserSettingsBackup, FavoritePlayer

### Community 52 - "TeamSwitcher"
Cohesion: 0.17
Nodes (7): TeamSwitcher, AppSwitch(), ModeChip(), openSamsungSleepSettings(), SettingsScreen(), ThemeOption(), WidgetUpdater

### Community 53 - "KboOfficialGame"
Cohesion: 0.27
Nodes (3): forKboDate(), KboOfficialGame, kboCancelReasonById()

### Community 54 - "KboMobileApi"
Cohesion: 0.16
Nodes (4): KboMobileApi, KboRosterParser, KboRosterRequest, ParsedRosterPlayer

### Community 55 - "KeuboApi"
Cohesion: 0.25
Nodes (11): KeuboApi, KeuboMoveDto, KeuboRankPointDto, KeuboRosterMovesResponse, KeuboStandingDto, KeuboStatDto, KeuboStatsResponse, KeuboTeamCardResponse (+3 more)

### Community 56 - "EntryDayResult"
Cohesion: 0.29
Nodes (3): EntryDayResult, EntryController, EntryControllerTest

### Community 58 - "KboTableParser"
Cohesion: 0.25
Nodes (6): KboTableParser, InningBoard, KboGridCellDto, KboGridDto, KboGridRowDto, ParsedGrid

### Community 59 - "RosterNotifyPlan"
Cohesion: 0.28
Nodes (6): planRosterNotifications(), rosterIdentity(), rosterNotifyKey(), RosterNotifyPlan, shouldSendRosterNoneAlert(), RosterAlertTest

### Community 61 - "notify dashboard yml"
Cohesion: 0.12
Nodes (15): GH_TOKEN, jobs, refresh, name, on, release, workflow_dispatch, workflow_run (+7 more)

### Community 63 - "AlertPollCoordinator"
Cohesion: 0.21
Nodes (6): AlertPollCoordinator, AlertQueryResult, Failed, Skipped, Success, AlertPollCoordinatorTest

### Community 65 - "PostseasonPeriodFocusTest"
Cohesion: 0.44
Nodes (3): isKoreanSeries(), postseasonPeriodFocus(), PostseasonPeriodFocusTest

### Community 69 - "GiantsRepository focus 파라미터화"
Cohesion: 0.20
Nodes (9): GiantsRepository focus 파라미터화, LauncherIcon, LiveSnapshot.myTeamCode, SnapshotStore.myTeamCode, TeamSwitcher, 내 팀 전환 기능 (2.0.2), GenTeamIcons, backup/pre-multi-team-1.3.87 (+1 more)

### Community 70 - "SharedFetchCanceledException"
Cohesion: 0.18
Nodes (3): SharedFetchCanceledException, DayEntryChanges, teamKeuboSlug()

### Community 71 - "GiantsApp"
Cohesion: 0.25
Nodes (3): imageRefererForHost(), shouldPostLiveNotification(), GiantsApp

### Community 73 - "RecordDisplayScope"
Cohesion: 0.35
Nodes (3): RecordDisplayScope, recordDisplayScope(), RecordDisplayScopeTest

### Community 82 - "PostseasonNaverGameIdTest"
Cohesion: 0.43
Nodes (4): parseNaverGameIdDate(), naverGameIdFor(), naverGameIdYmd(), PostseasonNaverGameIdTest

### Community 84 - "NowBarArt kt"
Cohesion: 0.57
Nodes (4): drawDiamond(), drawLogo(), logoPair(), paint()

### Community 85 - "KT Wiz"
Cohesion: 0.32
Nodes (8): Stadium Floodlight Towers, Home Plate Shield Tip, KT Wiz, KT Wiz Launcher Icon Art, Navy Squircle Background, Stadium Shield Emblem, Suwon, SUWON Text Banner

### Community 86 - "CHANGWON"
Cohesion: 0.39
Nodes (8): CHANGWON, Changwon NC Park, Navy Blue White Palette, Home Plate Motif, NC Launcher Art (Changwon Stadium Emblem), NC Dinos, Shield Emblem with Blue Banner, Baseball Stadium Roof and Floodlights

### Community 87 - "Navy Red White Color"
Cohesion: 0.36
Nodes (8): Stadium Floodlight Towers, Baseball Home Plate Motif, INCHEON Banner Text, Incheon Crest Launcher Art (SK), Navy Red White Color Palette, Shield Crest Outline, SSG Landers / SK Wyverns, Stadium Roof Canopy

### Community 89 - "Stadium Floodlight Towers"
Cohesion: 0.32
Nodes (8): Stadium Floodlight Towers, Home Plate Motif, Navy Red White Palette, Sajik Baseball Stadium, Sajik Stadium Badge, SAJIK Wordmark, Shield Emblem Frame, Stadium Roof Truss

### Community 93 - "GWANGJU"
Cohesion: 0.48
Nodes (7): Navy Red White Palette, GWANGJU, Home Plate Motif, HT / KIA Tigers (Haitai lineage), HT Launcher Art (Gwangju Stadium Emblem), Shield Emblem with Red Banner, Baseball Stadium Roof and Floodlights

### Community 94 - "Baseball Home Plate"
Cohesion: 0.43
Nodes (7): Baseball Home Plate, Jamsil Baseball Stadium, JAMSIL Shield Banner, LG Twins Brand Colors, LG Twins Launcher Icon, Magenta Floodlight Towers, Stadium Roof Structure

### Community 95 - "Lotte Giants LT"
Cohesion: 0.52
Nodes (7): LT Launcher Art (ic_launcher_art_lt), Home Plate Motif, Lotte Giants (LT), SAJIK Banner, Sajik Baseball Stadium (사직야구장), Stadium Floodlight Towers, Navy Red White Brand Palette

### Community 96 - "Home Plate Emblem"
Cohesion: 0.43
Nodes (7): OB/Doosan Jamsil Launcher Art, Home Plate Emblem, Jamsil Baseball Stadium, OB Bears / Doosan Bears, Shield Stadium Badge Layout, Stadium Floodlight Towers, Stadium Roof Structure

### Community 97 - "Gocheok Sky Dome"
Cohesion: 0.43
Nodes (7): GOCHEOK text banner, Gocheok Sky Dome, Home plate mark, Kiwoom Heroes (WO), Kiwoom WO launcher art (Gocheok crest), Maroon and navy brand palette, Stadium dome crest emblem

### Community 99 - "StadiumWeather"
Cohesion: 0.47
Nodes (4): StadiumWeather, resolveStadiumCoord(), StadiumCoord, weatherSummaryKo()

### Community 101 - "DAEJEON"
Cohesion: 0.53
Nodes (6): HH Launcher Art (ic_launcher_art_hh), DAEJEON, Hanwha Eagles (HH / 한화), Home Plate Shield Motif, Orange Navy White Palette, Stadium Roof and Floodlight Emblem

### Community 102 - "DAEGU"
Cohesion: 0.47
Nodes (6): DAEGU, Stadium Floodlights, Home Plate Icon, SS Samsung Lions Launcher Art, Samsung Lions (SS), Baseball Stadium Emblem

### Community 106 - "Overlay"
Cohesion: 0.40
Nodes (5): Overlay, EntryBoard, Leaders, None, TeamHistory

### Community 107 - "State"
Cohesion: 0.50
Nodes (4): State, BEFORE, ENDED, LIVE

## Knowledge Gaps
- **87 isolated node(s):** `None`, `TeamHistory`, `EntryBoard`, `Leaders`, `FULL` (+82 more)
  These have ≤1 connection - possible missing edges or undocumented components. (Counts symbols only; 337 node(s) total have ≤1 connection when file, concept and rationale nodes are included.)
- **37 thin communities (<3 nodes) omitted from report** — run `graphify query` to explore isolated nodes.

## Suggested Questions
_Questions this graph is uniquely positioned to answer:_

- **Why does `LotteGameInfo` connect `LotteGameInfo` to `Snapshot Coordination`, `Naver Game DTOs`, `Live Event Cursor & Scores`, `Live UI Diamond Cards`, `App Scaffold & Tabs`, `Alert Dispatch Pipeline`, `Now Bar Live Cards`, `Win Prob & Weather`, `Theme & Hero Cards`, `Team History & Launcher`, `Notification & Live Service`, `KBO Game Helpers`, `Game Preview Models`, `Player Source Detail`, `MainViewModel`, `Team Focus Helpers`, `Win Probability Math`, `Repository & Alarm Poll`, `Relay Substitutions`, `Live Score Service`, `KeyPlay`, `GameSchedulerWorker`, `KboBoxScoreResponse`, `GameEventPlan`, `RelayText`, `NowBarText`, `KboOfficialGame`, `AlertWatchGate`, `KboDayTest`, `SharedFetchCanceledException`, `GiantsApp`, `GameAlarmReceiver`, `ScoreShare`, `NowBarArt kt`, `LiveLeadWindowTest`, `PostseasonMvpTest`, `CanceledGameTest`?**
  _High betweenness centrality (0.187) - this node is a cross-community bridge._
- **Are the 17 inferred relationships involving `LotteGameInfo` (e.g. with `RelayMergeStateTest` and `.snapshot()`) actually correct?**
  _`LotteGameInfo` has 17 INFERRED edges - model-reasoned connections that need verification._
- **What connects `None`, `TeamHistory`, `EntryBoard` to the rest of the system?**
  _87 weakly-connected nodes found - possible documentation gaps or missing edges._
- **Should `Snapshot Coordination` be split into smaller, more focused modules?**
  _Cohesion score 0.05917721518987342 - nodes in this community are weakly interconnected._
- **Why does `SnapshotStore` connect `SnapshotStore Settings` to `Alert Presets Policy`, `Roster & Player Search`, `Snapshot Coordination`, `GitHub Update Installer`, `KeyPlay`, `NotificationType`, `Alert Dispatch Pipeline`, `Win Prob & Weather`, `Team History & Launcher`, `AlertPolicySnapshot`, `com`, `Player Source Detail`, `Live Display Settings`?**
  _High betweenness centrality (0.074) - this node is a cross-community bridge._
- **Are the 4 inferred relationships involving `MainViewModel` (e.g. with `CalendarController` and `EntryController`) actually correct?**
  _`MainViewModel` has 4 INFERRED edges - model-reasoned connections that need verification._
- **Should `Roster & Player Search` be split into smaller, more focused modules?**
  _Cohesion score 0.06034801925212884 - nodes in this community are weakly interconnected._