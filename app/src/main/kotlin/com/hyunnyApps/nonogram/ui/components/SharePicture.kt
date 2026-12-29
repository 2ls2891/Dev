package com.hyunnyApps.nonogram.ui.components

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.util.Log
import androidx.core.content.FileProvider
import androidx.core.graphics.createBitmap
import com.hyunnyApps.nonogram.core.RowCodec
import com.hyunnyApps.nonogram.core.format.Picture
import java.io.File

/**
 * 완성한 그림을 PNG로 만들어 공유 시트를 띄운다. 파일은 cache/share/ 에만 쓴다 (FileProvider 노출 범위).
 * 공유는 사용자가 고른 앱으로만 간다. 글에는 스토어 링크를, 그림에는 앱 이름을 넣는다 (글을 빼고 그림만 올리는 앱도 많다).
 */
fun sharePicture(context: Context, picture: Picture, text: String, chooserTitle: String, appName: String) {
    try {
        val dir = File(context.cacheDir, "share").apply { mkdirs() }
        val file = File(dir, "nonogram.png")
        file.outputStream().use { renderPicture(picture, appName).compress(Bitmap.CompressFormat.PNG, 100, it) }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, "$text\n$STORE_URL")
            clipData = ClipData.newRawUri(null, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(send, chooserTitle))
    } catch (e: Exception) {
        // 저장 공간 부족, 공유 앱 없음(ActivityNotFoundException) 등은 조용히 무시
        if (e !is ActivityNotFoundException) Log.w("Share", "share failed", e)
    }
}

/** 스토어 링크. referrer 덕분에 Play Console 유입 보고서에서 공유로 들어온 설치를 따로 볼 수 있다 */
private const val STORE_URL = "https://play.google.com/store/apps/details?id=com.hyunnyApps.nonogram&referrer=utm_source%3Dshare"

/** 칸 하나를 [cellPx] 크기로, 둘레에 한 칸 여백을 두고 흰 배경에 그린다. 아래 여백에는 앱 이름 */
internal fun renderPicture(picture: Picture, appName: String, cellPx: Int = 32): Bitmap {
    val h = picture.rows.size
    val w = picture.rows.firstOrNull()?.length ?: 0
    val bitmap = createBitmap((w + 2) * cellPx, (h + 3) * cellPx)
    val canvas = Canvas(bitmap)
    canvas.drawColor(android.graphics.Color.WHITE)
    val paint = Paint()
    val colors = picture.palette.map { 0xFF000000.toInt() or it.removePrefix("#").toInt(16) }
    picture.rows.forEachIndexed { y, row ->
        row.forEachIndexed { x, ch ->
            if (ch != '.') {
                paint.color = colors[RowCodec.decode(ch) - 1]
                val left = ((x + 1) * cellPx).toFloat()
                val top = ((y + 1) * cellPx).toFloat()
                canvas.drawRect(left, top, left + cellPx, top + cellPx, paint)
            }
        }
    }
    val label = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF26304F.toInt()
        textAlign = Paint.Align.CENTER
        typeface = Typeface.DEFAULT_BOLD
        textSize = cellPx * 0.8f
    }
    canvas.drawText(appName, bitmap.width / 2f, (h + 2.3f) * cellPx, label)
    return bitmap
}
