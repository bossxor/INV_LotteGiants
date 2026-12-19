package com.bossxor.lottegiants.ui

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import androidx.core.content.FileProvider
import com.bossxor.lottegiants.domain.GameStatus
import com.bossxor.lottegiants.domain.LotteGameInfo
import com.bossxor.lottegiants.domain.focusName
import com.bossxor.lottegiants.domain.inningLabel
import java.io.File
import java.io.IOException
import android.widget.Toast

object ScoreShare {

    fun share(context: Context, game: LotteGameInfo) {
        val deepLink = "sajik://game/${game.gameId}?tab=relay"
        val caption = buildCaption(game) + "\n#집관\n$deepLink"
        try {
            val dir = File(context.cacheDir, "shares")
            val file = ShareImageCache.write(dir) { out ->
                val bitmap = renderBoard(game)
                try {
                    if (!bitmap.compress(Bitmap.CompressFormat.PNG, 92, out)) {
                        throw IOException("Score image encoding failed")
                    }
                } finally {
                    bitmap.recycle()
                }
            }
            openImageChooser(context, file, caption)
        } catch (_: IOException) {
            Toast.makeText(context, "이미지를 준비하지 못해 점수만 공유합니다.", Toast.LENGTH_LONG).show()
            shareText(context, "점수 공유", caption)
        } catch (_: android.content.ActivityNotFoundException) {
            Toast.makeText(context, "공유할 앱을 찾지 못했습니다.", Toast.LENGTH_LONG).show()
        }
    }

    private fun openImageChooser(context: Context, file: File, caption: String) {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file,
        )
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, caption)
            putExtra(Intent.EXTRA_SUBJECT, "집관")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(send, "점수 공유"))
    }

    fun shareText(context: Context, subject: String, body: String) {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, body)
        }
        try {
            context.startActivity(Intent.createChooser(send, subject))
        } catch (_: android.content.ActivityNotFoundException) {
            Toast.makeText(context, "공유할 앱을 찾지 못했습니다.", Toast.LENGTH_LONG).show()
        }
    }

    /** 캡션·보드 부제에 공통으로 쓰는 한 줄 요약. */
    fun buildCaption(game: LotteGameInfo): String = buildString {
        val date = game.gameDate.take(10).ifBlank { "" }
        if (date.isNotBlank()) append("$date · ")
        append(statusLabel(game))
        append(" · ")
        append(if (game.isHome) "홈" else "원정")
        append("\n")
        append(game.focusName())
        append(" ${game.lotteScore}:${game.opponentScore} ")
        append(game.opponentName)
        append(" · ${game.inningLabel.ifBlank { game.startTime.ifBlank { "-" } }}")
        if (game.stadium.isNotBlank()) append(" · ${game.stadium}")
    }

    private fun statusLabel(game: LotteGameInfo): String = when (game.status) {
        GameStatus.LIVE -> if (game.isSuspended) "중단" else "LIVE"
        GameStatus.ENDED -> "종료"
        GameStatus.CANCELED -> "취소"
        GameStatus.BEFORE -> "예정"
    }

    private fun renderBoard(g: LotteGameInfo): Bitmap {
        val w = 1080
        val h = 560
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(0xFF18243A.toInt())

        val title = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFC9A227.toInt()
            textSize = 36f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val namePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xDEFFFFFF.toInt()
            textSize = 42f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val scorePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFFFFFFF.toInt()
            textSize = 160f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val sub = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x99FFFFFF.toInt()
            textSize = 34f
            textAlign = Paint.Align.CENTER
        }
        c.drawText("집관", 48f, 64f, title)
        val showScore = g.status == GameStatus.LIVE || g.status == GameStatus.ENDED
        val leftName = if (g.isHome) g.opponentName.ifBlank { "상대" } else g.focusName()
        val rightName = if (g.isHome) g.focusName() else g.opponentName.ifBlank { "상대" }
        val leftScore = if (g.isHome) g.opponentScore else g.lotteScore
        val rightScore = if (g.isHome) g.lotteScore else g.opponentScore
        c.drawText(leftName, w * 0.28f, 170f, namePaint)
        c.drawText(rightName, w * 0.72f, 170f, namePaint)
        if (showScore) {
            c.drawText("$leftScore", w * 0.28f, 360f, scorePaint)
            c.drawText("$rightScore", w * 0.72f, 360f, scorePaint)
            scorePaint.textSize = 72f
            c.drawText(":", w * 0.5f, 330f, scorePaint)
        }
        val subLine = buildString {
            append(statusLabel(g))
            append(" · ")
            append(if (g.isHome) "홈" else "원정")
            append(" · ")
            append(g.inningLabel.ifBlank { g.startTime })
            if (g.stadium.isNotBlank()) append(" · ${g.stadium}")
        }
        c.drawText(subLine, w * 0.5f, 470f, sub)
        c.drawText("#집관", w * 0.5f, 520f, sub)
        return bmp
    }
}
