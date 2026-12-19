package com.bossxor.lottegiants.widget

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionSendBroadcast
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.currentState
import androidx.glance.state.GlanceStateDefinition
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ColumnScope
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.bossxor.lottegiants.MainActivity
import com.bossxor.lottegiants.R
import com.bossxor.lottegiants.data.GiantsRepository
import com.bossxor.lottegiants.domain.GameStatus
import com.bossxor.lottegiants.domain.LOTTE_TEAM_CODE
import com.bossxor.lottegiants.domain.focusName
import com.bossxor.lottegiants.domain.LiveSnapshot
import com.bossxor.lottegiants.domain.LotteGameInfo
import com.bossxor.lottegiants.domain.cancelLabel
import com.bossxor.lottegiants.domain.inningLabel
import com.bossxor.lottegiants.domain.suspendLabel
import com.bossxor.lottegiants.domain.playerPhotoUrl
import com.bossxor.lottegiants.domain.teamLogoUrl
import com.bossxor.lottegiants.domain.teamNameToCode
import com.bossxor.lottegiants.domain.parseKboStartMillis
import com.bossxor.lottegiants.domain.belongsToKboToday
import com.bossxor.lottegiants.domain.dhSuffix
import com.bossxor.lottegiants.domain.gameCountdownLabel
import com.bossxor.lottegiants.domain.widgetFooterLine
import com.bossxor.lottegiants.live.GameSchedulerWorker
import kotlinx.coroutines.withTimeoutOrNull

private val Red = Color(0xFFC8102E)
private val Pink = Color(0xFFFF6B7A)
private val Gold = Color(0xFFC9A227)
private val Muted = Color(0xFFAAB4CB)
private val Green = Color(0xFF2EA35C)
private val widgetRefreshingKey = booleanPreferencesKey("widget_refreshing")
private val widgetRefreshInFlight = java.util.concurrent.atomic.AtomicBoolean(false)
private const val ENDED_HOLD_MS = 4L * 60L * 60L * 1000L

/** 오늘 LIVE/BEFORE 우선. ENDED는 홀드 창만. 홀드 지나면 DH 다음(BEFORE) 선호. */
private fun pickWidgetGame(
    snap: LiveSnapshot?,
    endedHoldId: String = "",
    endedHoldAt: Long = 0L,
    now: Long = System.currentTimeMillis(),
): LotteGameInfo? {
    fun withinEndedHold(gameId: String): Boolean {
        if (endedHoldAt <= 0L) return true
        if (endedHoldId.isNotBlank() && endedHoldId != gameId) return true
        return now - endedHoldAt < ENDED_HOLD_MS
    }

    val today = snap?.lotteGame?.takeIf { it.belongsToKboToday() }
    if (today != null) {
        when (today.status) {
            GameStatus.LIVE, GameStatus.BEFORE -> return today
            GameStatus.ENDED -> if (withinEndedHold(today.gameId)) return today
            GameStatus.CANCELED -> return today
        }
    }
    val next = snap?.nextLotteGame
    if (next != null && next.status == GameStatus.BEFORE) return next

    val endedToday = sequenceOf(today, snap?.lastLotteGame)
        .plus(snap?.recentLotteGames.orEmpty().asSequence())
        .filterNotNull()
        .firstOrNull { it.status == GameStatus.ENDED && it.belongsToKboToday() }
        ?: return null
    if (withinEndedHold(endedToday.gameId)) return endedToday
    return null
}

class LotteWidget : GlanceAppWidget() {

    override val stateDefinition: GlanceStateDefinition<*> = PreferencesGlanceStateDefinition

    override val sizeMode: SizeMode = SizeMode.Responsive(
        setOf(
            DpSize(110.dp, 110.dp),
            DpSize(250.dp, 110.dp),
            DpSize(250.dp, 180.dp),
        ),
    )

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val openFallback = Intent(context, MainActivity::class.java)
            .putExtra(MainActivity.EXTRA_OPEN_TAB, "live")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        try {
            val repo = GiantsRepository.get(context)
            val current = repo.store.loadSnapshot()
            val snap = current
            val opacityPct = repo.store.widgetOpacity()
            val showOppLogo = repo.store.widgetShowOppLogo()
            val endedHoldId = repo.store.widgetEndedHoldGameId()
            val endedHoldAt = repo.store.widgetEndedHoldAt()
            val game = pickWidgetGame(snap, endedHoldId, endedHoldAt) ?: snap?.nextLotteGame
            val myCode = game?.focusTeamCode?.ifBlank { snap?.myTeamCode }.orEmpty()
                .ifBlank { snap?.myTeamCode.orEmpty() }.ifBlank { LOTTE_TEAM_CODE }
            // 로고 다운로드가 Glance 제한 시간을 넘기면 initialLayout(경기 로딩 중)에 고착된다.
            val lotteLogo = withTimeoutOrNull(12_000L) {
                WidgetAssets.logoProvider(
                    context,
                    myCode,
                    game?.lotteLogoUrl?.ifBlank { teamLogoUrl(myCode) } ?: teamLogoUrl(myCode),
                )
            } ?: ImageProvider(R.drawable.ic_notification)
            val oppLogo = if (showOppLogo && game != null) {
                val oppCode = game.opponentCode.ifBlank { teamNameToCode(game.opponentName) }
                withTimeoutOrNull(12_000L) {
                    WidgetAssets.logoProvider(
                        context,
                        oppCode,
                        game.opponentLogoUrl.ifBlank { teamLogoUrl(oppCode) },
                        game.opponentName,
                    )
                } ?: ImageProvider(R.drawable.ic_notification)
            } else {
                ImageProvider(
                    android.graphics.Bitmap.createBitmap(1, 1, android.graphics.Bitmap.Config.ARGB_8888),
                )
            }
            val pitcherPhoto = if (game != null && game.status == GameStatus.LIVE) {
                withTimeoutOrNull(8_000L) {
                    WidgetAssets.playerProvider(
                        context,
                        game.currentPitcherCode,
                        playerPhotoUrl(game.currentPitcherCode),
                    )
                } ?: ImageProvider(R.drawable.ic_notification)
            } else {
                ImageProvider(R.drawable.ic_notification)
            }
            val batterCode = game?.let { g ->
                (g.lotteLineup + g.opponentLineup + g.lotteBenchBatters + g.opponentBenchBatters)
                    .firstOrNull { it.name == g.currentBatterName }?.playerCode.orEmpty()
            }.orEmpty()
            val batterPhoto = if (game != null && game.status == GameStatus.LIVE && batterCode.isNotBlank()) {
                withTimeoutOrNull(8_000L) {
                    WidgetAssets.playerProvider(context, batterCode, playerPhotoUrl(batterCode))
                } ?: ImageProvider(R.drawable.ic_notification)
            } else {
                ImageProvider(R.drawable.ic_notification)
            }
            val openIntent = Intent(context, MainActivity::class.java)
                .putExtra(MainActivity.EXTRA_OPEN_TAB, "live")
                .putExtra(
                    MainActivity.EXTRA_GAME_ID,
                    game?.gameId.orEmpty(),
                )
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            provideContent {
                val refreshing = widgetRefreshInFlight.get() && currentState<Preferences>()[widgetRefreshingKey] == true
                GlanceTheme {
                    WidgetRoot(
                        snap,
                        lotteLogo,
                        oppLogo,
                        pitcherPhoto,
                        batterPhoto,
                        openIntent,
                        opacityPct,
                        refreshing,
                        endedHoldId,
                        endedHoldAt,
                    )
                }
            }
        } catch (t: Throwable) {
            Log.e(TAG, "provideGlance failed", t)
            provideContent {
                GlanceTheme {
                    Box(
                        modifier = GlanceModifier
                            .fillMaxSize()
                            .background(ImageProvider(R.drawable.widget_card_bg))
                            .cornerRadius(22.dp)
                            .clickable(actionStartActivity(openFallback)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            "탭하여 새로고침",
                            style = TextStyle(
                                color = ColorProvider(Color.White, Color.White),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                        )
                    }
                }
            }
        }
    }

    companion object {
        private const val TAG = "LotteWidget"
    }
}

@Composable
private fun WidgetRoot(
    snap: LiveSnapshot?,
    lotteLogo: ImageProvider,
    oppLogo: ImageProvider,
    pitcherPhoto: ImageProvider,
    batterPhoto: ImageProvider,
    openIntent: Intent,
    opacityPct: Int = 100,
    refreshing: Boolean = false,
    endedHoldId: String = "",
    endedHoldAt: Long = 0L,
) {
    val size = LocalSize.current
    val compact = size.width < 180.dp
    val bgAlpha = (opacityPct.coerceIn(20, 100) / 100f)
    val bgColor = Color(0xFF18243A).copy(alpha = bgAlpha)
    val appContext = LocalContext.current
    Box(
        modifier = GlanceModifier
            .fillMaxSize()
            .let { m ->
                if (opacityPct >= 100) {
                    m.background(ImageProvider(R.drawable.widget_card_bg))
                } else {
                    m.background(ColorProvider(bgColor, bgColor))
                }
            }
            .cornerRadius(22.dp),
    ) {
        Column(
            modifier = GlanceModifier
                .fillMaxSize()
                .padding(if (compact) 8.dp else 10.dp)
                .clickable(actionStartActivity(openIntent)),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalAlignment = Alignment.Top,
        ) {
            val game = pickWidgetGame(snap, endedHoldId, endedHoldAt)
            val highlightActive = !snap?.highlightText.isNullOrBlank() &&
                (snap?.highlightUntilMillis ?: 0L) > System.currentTimeMillis()
            when {
                game != null && game.status == GameStatus.LIVE -> {
                    if (compact) CompactLive(game, lotteLogo, oppLogo, snap)
                    else LiveWide(game, snap, lotteLogo, oppLogo, pitcherPhoto, batterPhoto, highlightActive)
                }
                game != null && game.status == GameStatus.ENDED -> {
                    if (compact) CompactScore(game, "종료${dhSuffix(game.doubleHeaderNo)}", lotteLogo, oppLogo)
                    else EndedWide(game, lotteLogo, oppLogo, snap)
                }
                game != null && game.status == GameStatus.CANCELED -> {
                    if (compact) CompactScore(game, game.cancelLabel, lotteLogo, oppLogo)
                    else CanceledWide(game, lotteLogo, oppLogo)
                }
                game != null && game.status == GameStatus.BEFORE -> {
                    if (compact) CompactBefore(game, lotteLogo, oppLogo, snap)
                    else BeforeWide(game, snap, lotteLogo, oppLogo)
                }
                snap?.nextLotteGame != null -> {
                    val next = snap.nextLotteGame!!
                    if (compact) CompactBefore(next, lotteLogo, oppLogo, snap)
                    else BeforeWide(next, snap, lotteLogo, oppLogo)
                }
                else -> Text(
                    "경기 없음",
                    style = TextStyle(color = ColorProvider(Muted, Muted), fontSize = 14.sp),
                )
            }
        }
        // 본문과 분리한 오버레이 — 외곽 Box에 BottomEnd를 주면 Glance가 initialLayout에 고착될 수 있음
        Box(
            modifier = GlanceModifier.fillMaxSize(),
            contentAlignment = if (compact) Alignment.BottomEnd else Alignment.TopEnd,
        ) {
            Box(
                modifier = GlanceModifier.padding(6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = GlanceModifier
                        .size(if (compact) 32.dp else 36.dp)
                        .cornerRadius(10.dp)
                        .background(
                            ColorProvider(
                                if (refreshing) Gold else Color(0x66000000),
                                if (refreshing) Gold else Color(0x66000000),
                            ),
                        )
                        .clickable(
                            actionSendBroadcast(
                                LotteWidgetReceiver.ACTION_REFRESH,
                                ComponentName(appContext, LotteWidgetReceiver::class.java),
                            ),
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Image(
                        provider = ImageProvider(R.drawable.ic_widget_refresh),
                        contentDescription = "새로고침",
                        modifier = GlanceModifier.size(if (compact) 16.dp else 18.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun CompactLive(
    g: LotteGameInfo,
    lotteLogo: ImageProvider,
    oppLogo: ImageProvider,
    snap: LiveSnapshot?,
) {
    val awayLogo = if (g.isHome) oppLogo else lotteLogo
    val homeLogo = if (g.isHome) lotteLogo else oppLogo
    val awayScore = if (g.isHome) g.opponentScore else g.lotteScore
    val homeScore = if (g.isHome) g.lotteScore else g.opponentScore
    CompactFrame {
        CompactScoreboard(
            awayLogo, homeLogo, awayScore, homeScore,
            awayRank = awayRank(g, snap),
            homeRank = homeRank(g, snap),
            logoSize = 40,
        )
        Spacer(GlanceModifier.height(8.dp))
        StatusPill(if (g.isSuspended) g.suspendLabel else "LIVE  ${g.inningLabel}${dhSuffix(g.doubleHeaderNo)}", fontSize = 12)
        if (g.stadium.isNotBlank()) {
            Spacer(GlanceModifier.height(3.dp))
            Text(g.stadium, style = TextStyle(color = ColorProvider(Muted, Muted), fontSize = 12.sp), maxLines = 1)
        }
        val footer = widgetFooterLine(snap?.lotteRemainingGames ?: 0)
        if (footer.isNotBlank()) {
            Text(footer, style = TextStyle(color = ColorProvider(Muted, Muted), fontSize = 12.sp), maxLines = 1)
        }
    }
}

@Composable
private fun CompactScore(
    g: LotteGameInfo,
    label: String,
    lotteLogo: ImageProvider,
    oppLogo: ImageProvider,
) {
    val awayLogo = if (g.isHome) oppLogo else lotteLogo
    val homeLogo = if (g.isHome) lotteLogo else oppLogo
    val awayScore = if (g.isHome) g.opponentScore else g.lotteScore
    val homeScore = if (g.isHome) g.lotteScore else g.opponentScore
    CompactFrame {
        CompactScoreboard(
            awayLogo, homeLogo, awayScore, homeScore,
            awayRank = if (g.isHome) g.opponentRank else g.lotteRank,
            homeRank = if (g.isHome) g.lotteRank else g.opponentRank,
            logoSize = 40,
        )
        Spacer(GlanceModifier.height(8.dp))
        StatusPill(label, fontSize = 12)
        if (g.stadium.isNotBlank()) {
            Spacer(GlanceModifier.height(3.dp))
            Text(
                g.stadium,
                style = TextStyle(color = ColorProvider(Muted, Muted), fontSize = 12.sp),
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun CompactBefore(
    g: LotteGameInfo,
    lotteLogo: ImageProvider,
    oppLogo: ImageProvider,
    snap: LiveSnapshot? = null,
) {
    val white = ColorProvider(Color.White, Color.White)
    val muted = ColorProvider(Muted, Muted)
    val gold = ColorProvider(Gold, Gold)
    val awayLogo = if (g.isHome) oppLogo else lotteLogo
    val homeLogo = if (g.isHome) lotteLogo else oppLogo
    val awayR = awayRank(g, snap)
    val homeR = homeRank(g, snap)
    val footer = widgetFooterLine(snap?.lotteRemainingGames ?: 0)
    val placeRemain = listOfNotNull(
        g.stadium.takeIf { it.isNotBlank() },
        footer.takeIf { it.isNotBlank() },
    ).joinToString(" · ")
    Column(
        modifier = GlanceModifier.fillMaxSize().padding(bottom = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = GlanceModifier.defaultWeight(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    if (awayR > 0) "${awayR}위" else " ",
                    style = TextStyle(color = gold, fontSize = 13.sp, fontWeight = FontWeight.Bold),
                    maxLines = 1,
                )
            }
            Spacer(GlanceModifier.width(28.dp))
            Column(
                modifier = GlanceModifier.defaultWeight(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    if (homeR > 0) "${homeR}위" else " ",
                    style = TextStyle(color = gold, fontSize = 13.sp, fontWeight = FontWeight.Bold),
                    maxLines = 1,
                )
            }
        }
        Spacer(GlanceModifier.height(4.dp))
        Row(
            GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = GlanceModifier.defaultWeight(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Image(awayLogo, contentDescription = null, modifier = GlanceModifier.size(48.dp))
            }
            Text("VS", style = TextStyle(color = muted, fontSize = 14.sp, fontWeight = FontWeight.Bold))
            Column(
                modifier = GlanceModifier.defaultWeight(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Image(homeLogo, contentDescription = null, modifier = GlanceModifier.size(48.dp))
            }
        }
        Spacer(GlanceModifier.height(6.dp))
        Text(
            startersAwayVsHome(g),
            style = TextStyle(color = white, fontSize = 13.sp),
            maxLines = 1,
        )
        Spacer(GlanceModifier.height(6.dp))
        val cd = gameCountdownLabel(g.gameDate, g.startTime)
        val pill = (cd.ifBlank { g.startTime.ifBlank { "예정" } }) + dhSuffix(g.doubleHeaderNo)
        StatusPill(pill, fontSize = 13)
        if (placeRemain.isNotBlank()) {
            Spacer(GlanceModifier.height(5.dp))
            Text(
                placeRemain,
                style = TextStyle(color = muted, fontSize = 12.sp),
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun CompactFrame(
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        // 우하단 새로고침과 안 겹치게 하단 여백
        modifier = GlanceModifier.fillMaxSize().padding(bottom = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        content()
    }
}

@Composable
private fun LogoWithRank(
    logo: ImageProvider,
    rank: Int,
    size: Int = 32,
    rankSize: Int = 9,
    modifier: GlanceModifier = GlanceModifier,
) {
    val gold = ColorProvider(Gold, Gold)
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Image(logo, contentDescription = null, modifier = GlanceModifier.size(size.dp))
        if (rank > 0) {
            Spacer(GlanceModifier.height(2.dp))
            Text(
                "${rank}위",
                style = TextStyle(color = gold, fontSize = rankSize.sp, fontWeight = FontWeight.Bold),
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun CompactScoreboard(
    awayLogo: ImageProvider,
    homeLogo: ImageProvider,
    awayScore: Int,
    homeScore: Int,
    awayRank: Int = 0,
    homeRank: Int = 0,
    logoSize: Int = 32,
) {
    val white = ColorProvider(Color.White, Color.White)
    val muted = ColorProvider(Muted, Muted)
    Row(
        GlanceModifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = GlanceModifier.defaultWeight(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            LogoWithRank(awayLogo, awayRank, size = logoSize, rankSize = 12, modifier = GlanceModifier)
            Spacer(GlanceModifier.height(4.dp))
            Text("$awayScore", style = TextStyle(color = white, fontSize = 24.sp, fontWeight = FontWeight.Bold))
        }
        Text("VS", style = TextStyle(color = muted, fontSize = 12.sp, fontWeight = FontWeight.Bold))
        Column(
            modifier = GlanceModifier.defaultWeight(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            LogoWithRank(homeLogo, homeRank, size = logoSize, rankSize = 12, modifier = GlanceModifier)
            Spacer(GlanceModifier.height(4.dp))
            Text("$homeScore", style = TextStyle(color = white, fontSize = 24.sp, fontWeight = FontWeight.Bold))
        }
    }
}

@Composable
private fun StatusPill(text: String, fontSize: Int = 12) {
    val pink = ColorProvider(Pink, Pink)
    Row(
        modifier = GlanceModifier
            .background(ImageProvider(R.drawable.widget_status_pill))
            .padding(horizontal = 12.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text,
            style = TextStyle(color = pink, fontSize = fontSize.sp, fontWeight = FontWeight.Bold),
            maxLines = 1,
        )
    }
}

@Composable
private fun CanceledWide(
    g: LotteGameInfo,
    lotteLogo: ImageProvider,
    oppLogo: ImageProvider,
) {
    val white = ColorProvider(Color.White, Color.White)
    val red = ColorProvider(Red, Red)
    val muted = ColorProvider(Muted, Muted)
    Text(
        g.cancelLabel,
        style = TextStyle(color = red, fontSize = 12.sp, fontWeight = FontWeight.Bold),
    )
    Spacer(GlanceModifier.height(6.dp))
    Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Image(provider = if (g.isHome) oppLogo else lotteLogo, contentDescription = null, modifier = GlanceModifier.size(28.dp))
        Spacer(GlanceModifier.width(8.dp))
        Text(
            if (g.isHome) g.opponentName else g.focusName(),
            style = TextStyle(color = white, fontSize = 13.sp),
            modifier = GlanceModifier.defaultWeight(),
        )
        Text("vs", style = TextStyle(color = muted, fontSize = 12.sp))
        Text(
            if (g.isHome) g.focusName() else g.opponentName,
            style = TextStyle(color = white, fontSize = 13.sp),
            modifier = GlanceModifier.defaultWeight(),
        )
        Spacer(GlanceModifier.width(8.dp))
        Image(provider = if (g.isHome) lotteLogo else oppLogo, contentDescription = null, modifier = GlanceModifier.size(28.dp))
    }
    if (g.stadium.isNotBlank()) {
        Spacer(GlanceModifier.height(4.dp))
        Text(g.stadium, style = TextStyle(color = muted, fontSize = 11.sp))
    }
}

@Composable
private fun LiveWide(
    g: LotteGameInfo,
    snap: LiveSnapshot?,
    lotteLogo: ImageProvider,
    oppLogo: ImageProvider,
    pitcherPhoto: ImageProvider,
    batterPhoto: ImageProvider,
    highlightActive: Boolean,
) {
    val white = ColorProvider(Color.White, Color.White)
    val muted = ColorProvider(Muted, Muted)
    val gold = ColorProvider(Gold, Gold)
    if (highlightActive) {
        Text(
            snap?.highlightText.orEmpty(),
            style = TextStyle(color = gold, fontSize = 11.sp, fontWeight = FontWeight.Bold),
            maxLines = 1,
        )
        Spacer(GlanceModifier.height(2.dp))
    }
    Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        StatusPill(if (g.isSuspended) g.suspendLabel else "LIVE  ${g.inningLabel}${dhSuffix(g.doubleHeaderNo)}")
        Spacer(GlanceModifier.width(8.dp))
        Text(
            if (g.isLotteBatting) "${g.focusName()} 공격" else "${g.focusName()} 수비",
            style = TextStyle(color = muted, fontSize = 11.sp),
        )
        if (g.stadium.isNotBlank()) {
            Spacer(GlanceModifier.width(8.dp))
            Text(g.stadium, style = TextStyle(color = muted, fontSize = 11.sp), maxLines = 1)
        }
    }
    Spacer(GlanceModifier.height(4.dp))
    Row(
        GlanceModifier.fillMaxWidth().padding(end = 36.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TeamSide(
            if (g.isHome) oppLogo else lotteLogo,
            if (g.isHome) g.opponentName else g.focusName(),
            if (g.isHome) g.opponentScore else g.lotteScore,
            awayRank(g, snap),
        )
        Spacer(GlanceModifier.width(6.dp))
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Image(
                provider = ImageProvider(WidgetAssets.basesDrawable(g.onBase1, g.onBase2, g.onBase3)),
                contentDescription = "bases",
                modifier = GlanceModifier.size(52.dp),
            )
            Spacer(GlanceModifier.height(4.dp))
            BsoDotsRow(g.ball, g.strike, g.out)
        }
        Spacer(GlanceModifier.width(6.dp))
        TeamSide(
            if (g.isHome) lotteLogo else oppLogo,
            if (g.isHome) g.focusName() else g.opponentName,
            if (g.isHome) g.lotteScore else g.opponentScore,
            homeRank(g, snap),
        )
    }
    Spacer(GlanceModifier.height(6.dp))
    Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Image(provider = pitcherPhoto, contentDescription = "P", modifier = GlanceModifier.size(28.dp), contentScale = ContentScale.Crop)
        Spacer(GlanceModifier.width(6.dp))
        Text(
            "P ${g.currentPitcherName.ifBlank { "-" }}",
            style = TextStyle(color = white, fontSize = 13.sp),
            maxLines = 1,
            modifier = GlanceModifier.defaultWeight(),
        )
        Spacer(GlanceModifier.width(8.dp))
        Image(provider = batterPhoto, contentDescription = "B", modifier = GlanceModifier.size(28.dp), contentScale = ContentScale.Crop)
        Spacer(GlanceModifier.width(6.dp))
        Text(
            "B ${g.currentBatterName.ifBlank { "-" }}",
            style = TextStyle(color = white, fontSize = 13.sp),
            maxLines = 1,
            modifier = GlanceModifier.defaultWeight(),
        )
    }
    if (g.nextBatterName.isNotBlank()) {
        Text("다음 ${g.nextBatterName}", style = TextStyle(color = muted, fontSize = 10.sp), maxLines = 1)
    }
    if (g.onBase2 || g.onBase3) {
        Text("득점권!", style = TextStyle(color = gold, fontSize = 10.sp, fontWeight = FontWeight.Bold))
    }
    FormRow(snap)
    val footer = widgetFooterLine(snap?.lotteRemainingGames ?: 0)
    if (footer.isNotBlank()) {
        Text(footer, style = TextStyle(color = muted, fontSize = 12.sp), maxLines = 1)
    }
}

@Composable
private fun BsoDotsRow(ball: Int, strike: Int, out: Int) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("B", style = TextStyle(color = ColorProvider(Green, Green), fontSize = 9.sp, fontWeight = FontWeight.Bold))
        Spacer(GlanceModifier.width(2.dp))
        repeat(4) { i ->
            Image(
                provider = ImageProvider(WidgetAssets.countDot(i < ball, 'B')),
                contentDescription = null,
                modifier = GlanceModifier.size(7.dp),
            )
            Spacer(GlanceModifier.width(2.dp))
        }
        Spacer(GlanceModifier.width(4.dp))
        Text("S", style = TextStyle(color = ColorProvider(Gold, Gold), fontSize = 9.sp, fontWeight = FontWeight.Bold))
        Spacer(GlanceModifier.width(2.dp))
        repeat(3) { i ->
            Image(
                provider = ImageProvider(WidgetAssets.countDot(i < strike, 'S')),
                contentDescription = null,
                modifier = GlanceModifier.size(7.dp),
            )
            Spacer(GlanceModifier.width(2.dp))
        }
        Spacer(GlanceModifier.width(4.dp))
        Text("O", style = TextStyle(color = ColorProvider(Red, Red), fontSize = 9.sp, fontWeight = FontWeight.Bold))
        Spacer(GlanceModifier.width(2.dp))
        repeat(3) { i ->
            Image(
                provider = ImageProvider(WidgetAssets.countDot(i < out, 'O')),
                contentDescription = null,
                modifier = GlanceModifier.size(7.dp),
            )
            Spacer(GlanceModifier.width(2.dp))
        }
    }
}

@Composable
private fun BeforeWide(
    g: LotteGameInfo,
    snap: LiveSnapshot?,
    lotteLogo: ImageProvider,
    oppLogo: ImageProvider,
) {
    val white = ColorProvider(Color.White, Color.White)
    val muted = ColorProvider(Muted, Muted)
    val gold = ColorProvider(Gold, Gold)
    val pregame = isWithinMinutes(g, 30)
    val cd = gameCountdownLabel(g.gameDate, g.startTime)
    Text(
        if (pregame) "경기 임박${dhSuffix(g.doubleHeaderNo)}"
        else (cd.ifBlank { "다음 경기" }) + dhSuffix(g.doubleHeaderNo),
        style = TextStyle(color = gold, fontSize = 11.sp, fontWeight = FontWeight.Bold),
    )
    Spacer(GlanceModifier.height(4.dp))
    Row(
        GlanceModifier.fillMaxWidth().padding(end = 36.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Image(lotteLogo, contentDescription = "lotte", modifier = GlanceModifier.size(28.dp))
            val lr = g.lotteRank.takeIf { it > 0 } ?: snap?.lotteSeasonRank ?: 0
            if (lr > 0) {
                Text("${lr}위", style = TextStyle(color = gold, fontSize = 9.sp, fontWeight = FontWeight.Bold), maxLines = 1)
            }
        }
        Spacer(GlanceModifier.width(6.dp))
        Text(g.focusName(), style = TextStyle(color = white, fontSize = 13.sp, fontWeight = FontWeight.Bold))
        Spacer(GlanceModifier.width(8.dp))
        Text("vs", style = TextStyle(color = muted, fontSize = 12.sp))
        Spacer(GlanceModifier.width(8.dp))
        Text(g.opponentName, style = TextStyle(color = white, fontSize = 13.sp, fontWeight = FontWeight.Bold))
        Spacer(GlanceModifier.width(6.dp))
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Image(oppLogo, contentDescription = "opp", modifier = GlanceModifier.size(28.dp))
            if (g.opponentRank > 0) {
                Text("${g.opponentRank}위", style = TextStyle(color = gold, fontSize = 9.sp, fontWeight = FontWeight.Bold), maxLines = 1)
            }
        }
    }
    Spacer(GlanceModifier.height(4.dp))
    Text(
        listOf(g.gameDate, g.startTime, g.stadium).filter { it.isNotBlank() }.joinToString(" · "),
        style = TextStyle(color = muted, fontSize = 12.sp),
        maxLines = 1,
    )
    Text(
        startersAwayVsHome(g),
        style = TextStyle(color = white, fontSize = 13.sp),
        maxLines = 1,
    )
    val footer = widgetFooterLine(snap?.lotteRemainingGames ?: 0)
    if (footer.isNotBlank()) {
        Text(footer, style = TextStyle(color = muted, fontSize = 13.sp), maxLines = 1)
    }
    if (pregame && snap?.weather != null) {
        val w = snap.weather!!
        Text(
            "날씨 ${w.summary} ${w.temperatureC.toInt()}°",
            style = TextStyle(color = gold, fontSize = 11.sp),
            maxLines = 1,
        )
    }
    FormRow(snap)
}

@Composable
private fun EndedWide(
    g: LotteGameInfo,
    lotteLogo: ImageProvider,
    oppLogo: ImageProvider,
    snap: LiveSnapshot?,
) {
    val white = ColorProvider(Color.White, Color.White)
    val muted = ColorProvider(Muted, Muted)
    val red = ColorProvider(Red, Red)
    Text("종료${dhSuffix(g.doubleHeaderNo)}", style = TextStyle(color = muted, fontSize = 11.sp))
    Spacer(GlanceModifier.height(4.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        Image(lotteLogo, contentDescription = null, modifier = GlanceModifier.size(24.dp))
        Spacer(GlanceModifier.width(6.dp))
        Text(
            "${g.focusName()} ${g.lotteScore} : ${g.opponentScore} ${g.opponentName}",
            style = TextStyle(color = white, fontSize = 14.sp, fontWeight = FontWeight.Bold),
            maxLines = 1,
        )
        Spacer(GlanceModifier.width(6.dp))
        Image(oppLogo, contentDescription = null, modifier = GlanceModifier.size(24.dp))
    }
    val result = when {
        g.lotteScore > g.opponentScore -> "승리"
        g.lotteScore < g.opponentScore -> "패배"
        else -> "무승부"
    }
    Text(result, style = TextStyle(color = red, fontSize = 12.sp, fontWeight = FontWeight.Bold))
    if (g.stadium.isNotBlank()) {
        Text(g.stadium, style = TextStyle(color = muted, fontSize = 12.sp), maxLines = 1)
    }
    FormRow(snap)
}

@Composable
private fun TeamSide(logo: ImageProvider, name: String, score: Int, rank: Int = 0) {
    val white = ColorProvider(Color.White, Color.White)
    val gold = ColorProvider(Gold, Gold)
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Image(logo, contentDescription = name, modifier = GlanceModifier.size(26.dp))
        if (rank > 0) {
            Text("${rank}위", style = TextStyle(color = gold, fontSize = 9.sp, fontWeight = FontWeight.Bold), maxLines = 1)
        }
        Text(name, style = TextStyle(color = white, fontSize = 11.sp), maxLines = 1)
        Text("$score", style = TextStyle(color = white, fontSize = 22.sp, fontWeight = FontWeight.Bold))
    }
}

@Composable
private fun FormRow(snap: LiveSnapshot?) {
    val recent = snap?.recentLotteGames.orEmpty().take(5)
    if (recent.isEmpty()) return
    Spacer(GlanceModifier.height(3.dp))
    Row {
        recent.forEach { g ->
            val letter = WidgetAssets.formLetter(g.lotteScore, g.opponentScore)
            val color = when (letter) {
                "W" -> Green
                "L" -> Red
                else -> Gold
            }
            Text(
                "$letter ",
                style = TextStyle(color = ColorProvider(color, color), fontSize = 10.sp, fontWeight = FontWeight.Bold),
            )
        }
    }
}

private fun lotteRankOf(g: LotteGameInfo, snap: LiveSnapshot?): Int =
    g.lotteRank.takeIf { it > 0 } ?: snap?.lotteSeasonRank ?: 0

private fun awayRank(g: LotteGameInfo, snap: LiveSnapshot?): Int =
    if (g.isHome) g.opponentRank else lotteRankOf(g, snap)

private fun homeRank(g: LotteGameInfo, snap: LiveSnapshot?): Int =
    if (g.isHome) lotteRankOf(g, snap) else g.opponentRank

private fun startersAwayVsHome(g: LotteGameInfo): String {
    val away = if (g.isHome) g.opponentStartingPitcher else g.lotteStartingPitcher
    val home = if (g.isHome) g.lotteStartingPitcher else g.opponentStartingPitcher
    return "${away.ifBlank { "미정" }} vs ${home.ifBlank { "미정" }}"
}

private fun isWithinMinutes(g: LotteGameInfo, minutes: Long): Boolean {
    val start = parseKboStartMillis(g.gameDate, g.startTime) ?: return false
    val until = start - System.currentTimeMillis()
    return until in 0..(minutes * 60_000L)
}

class LotteWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = LotteWidget()

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        GameSchedulerWorker.enqueue(context)
        GameSchedulerWorker.scheduleKboDayRollover(context)
        refreshWidgetData(context)
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == ACTION_REFRESH) {
            refreshWidgetData(context)
            return
        }
        super.onReceive(context, intent)
        if (intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            GameSchedulerWorker.enqueue(context)
            GameSchedulerWorker.scheduleKboDayRollover(context)
            refreshWidgetData(context)
        }
    }

    private fun refreshWidgetData(context: Context) {
        if (!widgetRefreshInFlight.compareAndSet(false, true)) return
        val appContext = context.applicationContext
        try {
            Thread {
                try {
                    kotlinx.coroutines.runBlocking {
                        try {
                            setWidgetRefreshing(appContext, true)
                            val repo = GiantsRepository.get(appContext)
                            val snap = try {
                                repo.refreshSnapshot(force = true)
                            } catch (e: kotlinx.coroutines.CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                null
                            } ?: repo.store.loadSnapshot()
                            GameSchedulerWorker.scheduleKboDayRollover(appContext)
                            if (snap?.lotteGame?.status == GameStatus.LIVE) {
                                com.bossxor.lottegiants.live.LiveScoreService.start(appContext)
                            }
                        } finally {
                            setWidgetRefreshing(appContext, false)
                        }
                    }
                } catch (e: Exception) {
                    android.util.Log.w("LotteWidget", "Widget refresh did not finish", e)
                } finally {
                    widgetRefreshInFlight.set(false)
                }
            }.start()
        } catch (e: RuntimeException) {
            widgetRefreshInFlight.set(false)
            android.util.Log.w("LotteWidget", "Could not start widget refresh", e)
        }
    }

    companion object {
        const val ACTION_REFRESH = "com.bossxor.lottegiants.WIDGET_REFRESH"
    }
}

private suspend fun setWidgetRefreshing(context: Context, refreshing: Boolean) {
    val ids = GlanceAppWidgetManager(context).getGlanceIds(LotteWidget::class.java)
    ids.forEach { id ->
        updateAppWidgetState(context, PreferencesGlanceStateDefinition, id) { prefs ->
            prefs.toMutablePreferences().apply { this[widgetRefreshingKey] = refreshing }
        }
    }
    WidgetUpdater.updateAll(context)
}
