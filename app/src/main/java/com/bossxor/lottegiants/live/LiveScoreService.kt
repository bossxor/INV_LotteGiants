package com.bossxor.lottegiants.live

import android.app.Service
import android.app.NotificationManager
import android.os.Build
import androidx.core.app.NotificationManagerCompat
import android.content.Context
import android.content.Intent
import android.os.IBinder
import androidx.core.app.ServiceCompat
import com.bossxor.lottegiants.data.GiantsRepository
import com.bossxor.lottegiants.domain.GameStatus
import com.bossxor.lottegiants.domain.LiveSnapshot
import com.bossxor.lottegiants.domain.LotteGameInfo
import com.bossxor.lottegiants.domain.shouldPostLiveNotification
import com.bossxor.lottegiants.widget.WidgetUpdater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import android.util.Log
import kotlin.coroutines.cancellation.CancellationException

/**
 * 경기 **중** 5초 간격으로 폴링해 위젯·알림·이벤트를 갱신한다.
 * 경기 전 알림은 FGS 없이 [NotificationHelper.refreshLiveNotificationIfNeeded]만 쓴다.
 */
class LiveScoreService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var pollJob: Job? = null
    private var ignoreLeadWindow = false
    private var foregroundStarted = false
    private val detector by lazy { EventDetector(GiantsRepository.get(this).store) }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.getBooleanExtra(EXTRA_FORCE_SHOW, false) == true) {
            ignoreLeadWindow = true
        }
        NotificationHelper.createChannels(this)
        // 스냅샷·RemoteViews보다 먼저 FGS를 올려 타임아웃 강제종료를 막는다
        if (!foregroundStarted) {
            val ok = runCatching {
                ServiceCompat.startForeground(
                    this,
                    NotificationHelper.LIVE_NOTIFICATION_ID,
                    NotificationHelper.buildLiveBootstrapNotification(this),
                    // dataSync는 Android 15+ 하루 6시간 한도 → 연이틀·더블헤더면 onTimeout 크래시. specialUse는 한도 없음.
                    AlertWatchService.foregroundType(),
                )
                true
            }.getOrElse { t ->
                Log.e(TAG, "startForeground failed", t)
                CrashGuard.recordCrash(this, t)
                false
            }
            if (!ok) {
                // suspend 알림 갱신은 IO에서; 여기서는 FGS만 즉시 내린다
                scope.launch {
                    runCatching { NotificationHelper.refreshLiveNotificationIfNeeded(applicationContext) }
                }
                stopSelf()
                return START_NOT_STICKY
            }
            foregroundStarted = true
        }
        // DataStore await는 메인 스레드 runBlocking 금지 — IO에서 검사 후 LIVE가 아니면 stopSelf
        scope.launch {
            val repo = GiantsRepository.get(this@LiveScoreService)
            val enabled = repo.store.isAlertsMasterEnabled() && repo.store.isLiveScoreEnabled()
            if (!enabled) {
                stopSelfSafely(removeNotification = true)
                return@launch
            }
            val snap = repo.store.loadSnapshot()
            val mode = repo.store.liveDisplayMode()
            val lead = repo.store.liveLeadMinutes()
            val game = liveGame(snap, lead)

            // LIVE가 아니면 FGS를 쓰지 않는다. startForegroundService 타임아웃·깜빡임 방지.
            if (game?.status != GameStatus.LIVE) {
                val show = shouldShowLive(game, lead)
                if (show) {
                    NotificationHelper.refreshLiveNotificationIfNeeded(applicationContext)
                }
                // 알림을 남길 때는 DETACH, 아니면 REMOVE
                stopSelfSafely(removeNotification = !show)
                return@launch
            }
            if (!shouldShowLive(game, lead)) {
                stopSelfSafely(removeNotification = true)
                return@launch
            }

            NotificationHelper.warmLiveLogos(applicationContext, game)
            val notification = NotificationHelper.buildLiveNotification(
                this@LiveScoreService,
                game,
                mode,
                snap?.winProbSeries.orEmpty(),
                snap?.nextLotteGame,
            )
            val notifyKey = NotificationHelper.liveNotificationKey(this@LiveScoreService, game, mode, snap?.nextLotteGame)
            if (pollJob?.isActive == true) {
                NotificationHelper.notifyLive(this@LiveScoreService, notification, notifyKey)
                return@launch
            }
            NotificationHelper.notifyLive(this@LiveScoreService, notification, notifyKey, force = true)
            if (game.status == GameStatus.ENDED || game.status == GameStatus.CANCELED) {
                detachFinished(notification, game)
                return@launch
            }
            startPolling()
        }
        return START_STICKY
    }

    private fun startPolling() {
        if (pollJob?.isActive == true) return
        pollJob = scope.launch {
            val repo = GiantsRepository.get(this@LiveScoreService)
            while (isActive) {
                try {
                    if (!repo.store.isAlertsMasterEnabled() || !repo.store.isLiveScoreEnabled()) {
                        stopSelfSafely(removeNotification = true)
                        break
                    }
                    val mode = repo.store.liveDisplayMode()
                    val lead = repo.store.liveLeadMinutes()
                    val snap = runCatching { repo.refreshLiveSnapshot() }.getOrNull()
                        ?: repo.store.loadSnapshot()
                    if (snap == null) {
                        delay(8_000L)
                        continue
                    }
                    val game = liveGame(snap, lead)
                    NotificationHelper.warmLiveLogos(applicationContext, game)
                    val live = NotificationHelper.buildLiveNotification(
                        this@LiveScoreService,
                        game,
                        mode,
                        snap?.winProbSeries.orEmpty(),
                        snap?.nextLotteGame,
                    )
                    val notifyKey = NotificationHelper.liveNotificationKey(this@LiveScoreService, game, mode, snap?.nextLotteGame)
                    // 마지막 득점과 종료 이벤트를 처리한 뒤 서비스를 멈춘다.
                    if (game?.status == GameStatus.ENDED || game?.status == GameStatus.CANCELED) {
                        runCatching { detector.process(this@LiveScoreService, game) }
                        WidgetUpdater.updateAll(this@LiveScoreService)
                        if (game.status == GameStatus.ENDED) {
                            runCatching {
                                detector.processRace(this@LiveScoreService, repo.fetchStandings(),
                                    com.bossxor.lottegiants.domain.raceRelevantGames(snap))
                            }
                        }
                        if (shouldShowLive(game, lead)) {
                            NotificationHelper.notifyLive(this@LiveScoreService, live, notifyKey)
                            detachFinished(live, game)
                        } else stopSelfSafely(removeNotification = true)
                        break
                    }
                    if (game?.status != GameStatus.LIVE || !shouldShowLive(game, lead)) {
                        val pinned = repo.store.isLiveNotificationPinned()
                        if (pinned) {
                            NotificationHelper.notifyLive(this@LiveScoreService, live, notifyKey)
                            ServiceCompat.stopForeground(
                                this@LiveScoreService,
                                ServiceCompat.STOP_FOREGROUND_DETACH,
                            )
                            foregroundStarted = false
                        }
                        stopSelf()
                        break
                    }
                    if (game.status == GameStatus.LIVE) {
                        repo.store.clearDismissedFinishedLiveGameId()
                    }
                    NotificationHelper.notifyLive(this@LiveScoreService, live, notifyKey)
                    WidgetUpdater.updateAll(this@LiveScoreService)
                    runCatching { detector.process(this@LiveScoreService, game) }
                    if (game.status == GameStatus.ENDED) {
                        val st = runCatching { repo.fetchStandings() }.getOrDefault(emptyList())
                        runCatching {
                            detector.processRace(
                                this@LiveScoreService,
                                st,
                                com.bossxor.lottegiants.domain.raceRelevantGames(snap),
                            )
                        }
                    }

                    when (game.status) {
                        GameStatus.LIVE -> delay(if (game.isSuspended) 20_000L else 5_000L)
                        GameStatus.ENDED, GameStatus.CANCELED -> {
                            delay(3_000L)
                            detachFinished(live, game)
                            break
                        }
                        else -> {
                            stopSelfSafely(removeNotification = true)
                            break
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (t: Throwable) {
                    Log.e(TAG, "live poll failed", t)
                    delay(8_000L)
                }
            }
        }
    }

    private fun stopSelfSafely(removeNotification: Boolean) {
        if (foregroundStarted) {
            runCatching {
                ServiceCompat.stopForeground(
                    this,
                    if (removeNotification) ServiceCompat.STOP_FOREGROUND_REMOVE
                    else ServiceCompat.STOP_FOREGROUND_DETACH,
                )
            }
            foregroundStarted = false
        }
        stopSelf()
    }

    private fun liveGame(snap: LiveSnapshot?, lead: Int) =
        NotificationHelper.liveNotificationGame(
            snap,
            allowUpcoming = true,
            leadMinutes = lead,
            ignoreLeadWindow = ignoreLeadWindow,
        )

    private suspend fun shouldShowLive(game: LotteGameInfo?, lead: Int): Boolean {
        if (ignoreLeadWindow) return true
        val pinned = GiantsRepository.get(this).store.isLiveNotificationPinned()
        if (pinned) return true
        return shouldPostLiveNotification(game, lead)
    }

    private suspend fun detachFinished(
        notification: android.app.Notification,
        game: LotteGameInfo?,
    ) {
        val nm = getSystemService(NOTIFICATION_SERVICE) as android.app.NotificationManager
        // 종료 직후 사용자가 먼저 지웠으면 3초 뒤 다시 올리지 않는다.
        if (game != null) {
            val dismissed = GiantsRepository.get(this).store.dismissedFinishedLiveGameId()
            if (dismissed.isNotBlank() &&
                dismissed == NotificationHelper.finishedLiveKey(game)
            ) {
                ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
                foregroundStarted = false
                NotificationHelper.cancelLive(this)
                stopSelf()
                return
            }
        }
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_DETACH)
        foregroundStarted = false
        nm.notify(NotificationHelper.LIVE_NOTIFICATION_ID, notification)
        stopSelf()
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        super.onTaskRemoved(rootIntent)
        // 최근 앱 스와이프 후에도 알람·워커는 남겨 둔다 (OEM이 FGS를 같이 죽일 수 있음).
        runCatching {
            GameSchedulerWorker.enqueue(applicationContext)
            GameSchedulerWorker.scheduleKboDayRollover(applicationContext)
            GameSchedulerWorker.scheduleRosterPoll(applicationContext)
        }
    }

    override fun onDestroy() {
        pollJob?.cancel()
        scope.cancel()
        if (foregroundStarted) {
            runCatching {
                ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            }
            foregroundStarted = false
        }
        super.onDestroy()
    }

    companion object {
        private const val TAG = "LiveScoreService"
        private const val EXTRA_FORCE_SHOW = "force_show"

        /** LIVE일 때만 FGS를 켠다. 경기 전은 알림만 갱신한다. 호출 스레드는 막지 않는다. */
        fun start(context: Context, forceShow: Boolean = false) {
            val app = context.applicationContext
            val i = Intent(app, LiveScoreService::class.java)
            if (forceShow) i.putExtra(EXTRA_FORCE_SHOW, true)
            CoroutineScope(Dispatchers.IO).launch {
                val isLive = runCatching {
                    val repo = GiantsRepository.get(app)
                    val snap = repo.store.loadSnapshot()
                    val lead = repo.store.liveLeadMinutes()
                    val pinned = repo.store.isLiveNotificationPinned()
                    val game = NotificationHelper.liveNotificationGame(
                        snap,
                        allowUpcoming = true,
                        leadMinutes = lead,
                        ignoreLeadWindow = forceShow || pinned,
                    )
                    game?.status == GameStatus.LIVE
                }.getOrElse {
                    // 스냅샷 판별 실패 시 FGS를 억지로 켜면 타임아웃·깜빡임만 난다. 알림만 갱신.
                    Log.w(TAG, "live check failed; skip FGS", it)
                    false
                }
                if (!isLive) {
                    runCatching { NotificationHelper.refreshLiveNotificationIfNeeded(app, allowServiceStart = false) }
                    return@launch
                }
                runCatching { app.startForegroundService(i) }
                    .onFailure { t ->
                        Log.e(TAG, "startForegroundService failed", t)
                        CrashGuard.recordCrash(app, t)
                        runCatching { NotificationHelper.refreshLiveNotificationIfNeeded(app, allowServiceStart = false) }
                    }
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, LiveScoreService::class.java))
        }

        fun restart(context: Context) {
            start(context)
        }

        enum class ReshowResult { DISPLAYED, DISABLED, NO_GAME, FAILED }

        /** Only pin a score once posting is allowed and the target game is known. */
        suspend fun reshow(context: Context): ReshowResult {
            val app = context.applicationContext
            val repo = GiantsRepository.get(app)
            suspend fun allowed() = repo.store.isAlertsMasterEnabled() &&
                repo.store.isLiveScoreEnabled() && NotificationManagerCompat.from(app).areNotificationsEnabled()
            return try {
                if (!allowed()) return ReshowResult.DISABLED
                val snap = try {
                    repo.refreshSnapshot(force = true)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    repo.store.loadSnapshot()
                }
                val game = NotificationHelper.liveNotificationGame(snap, ignoreLeadWindow = true)
                    ?: return ReshowResult.NO_GAME
                val mode = repo.store.liveDisplayMode()
                NotificationHelper.createChannels(app)
                NotificationHelper.warmLiveLogos(app, game)
                val notification = NotificationHelper.buildLiveNotification(
                    app, game, mode, snap?.winProbSeries.orEmpty(), snap?.nextLotteGame,
                )
                if (!allowed()) return ReshowResult.DISABLED
                val manager = app.getSystemService(NotificationManager::class.java)
                if (Build.VERSION.SDK_INT >= 26 &&
                    manager.getNotificationChannel(notification.channelId)?.importance == NotificationManager.IMPORTANCE_NONE
                ) return ReshowResult.DISABLED
                NotificationHelper.notifyLive(
                    app, notification, NotificationHelper.liveNotificationKey(app, game, mode, snap?.nextLotteGame), force = true,
                )
                repo.store.setLiveNotificationPinned(true)
                repo.store.clearDismissedFinishedLiveGameId()
                if (game.status == GameStatus.LIVE) start(app)
                ReshowResult.DISPLAYED
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                ReshowResult.FAILED
            }
        }

    }
}
