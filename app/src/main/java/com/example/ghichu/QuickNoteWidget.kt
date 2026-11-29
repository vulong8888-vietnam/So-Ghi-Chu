package com.example.ghichu

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Các hành động widget gửi tới MainActivity. */
object AppIntents {
    const val NEW_NOTE = "com.example.ghichu.NEW_NOTE"
    const val NEW_DRAW = "com.example.ghichu.NEW_DRAW"
    const val OPEN_PAGE = "com.example.ghichu.OPEN_PAGE"
    const val EXTRA_PAGE_ID = "page_id"
}

/**
 * Widget "ghi chú nhanh": hai nút (ghi nhanh / vẽ nhanh) và ba trang gần nhất.
 * Trang thuộc sổ đã khóa chỉ hiện "Trang đã khóa", không lộ tiêu đề.
 */
class QuickNoteWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val result = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try { update(context, manager, ids) } finally { result.finish() }
        }
    }

    companion object {
        /** Gọi sau khi dữ liệu đổi để widget trên màn hình chính cập nhật theo. */
        fun refresh(ctx: Context) {
            val app = ctx.applicationContext
            val mgr = AppWidgetManager.getInstance(app)
            val ids = mgr.getAppWidgetIds(ComponentName(app, QuickNoteWidget::class.java))
            if (ids.isEmpty()) return
            CoroutineScope(Dispatchers.IO).launch { update(app, mgr, ids) }
        }

        private fun pending(ctx: Context, code: Int, action: String?, pageId: Long): PendingIntent {
            val intent = Intent(ctx, MainActivity::class.java).apply {
                this.action = action
                putExtra(AppIntents.EXTRA_PAGE_ID, pageId)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }
            return PendingIntent.getActivity(ctx, code, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        }

        private suspend fun update(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
            val db = AppDatabase.get(ctx)
            val locked = db.notebookDao().all().filter { it.locked }.map { it.id }.toSet()
            val recent = db.noteDao().recent(3)
            val slots = intArrayOf(R.id.recent_1, R.id.recent_2, R.id.recent_3)
            for (wid in ids) {
                val v = RemoteViews(ctx.packageName, R.layout.widget_quick)
                v.setOnClickPendingIntent(R.id.widget_title, pending(ctx, 1, null, 0))
                v.setOnClickPendingIntent(R.id.btn_new, pending(ctx, 2, AppIntents.NEW_NOTE, 0))
                v.setOnClickPendingIntent(R.id.btn_draw, pending(ctx, 3, AppIntents.NEW_DRAW, 0))
                slots.forEachIndexed { i, slot ->
                    val n = recent.getOrNull(i)
                    if (n == null) {
                        v.setViewVisibility(slot, View.GONE)
                    } else {
                        val label = if (n.notebookId in locked) "🔒 " + ctx.getString(R.string.locked_page)
                        else n.title.ifBlank { n.plainText().lineSequence().firstOrNull { it.isNotBlank() }.orEmpty() }
                            .ifBlank { ctx.getString(R.string.untitled) }
                        v.setViewVisibility(slot, View.VISIBLE)
                        v.setTextViewText(slot, "• $label")
                        v.setOnClickPendingIntent(slot, pending(ctx, 10 + i, AppIntents.OPEN_PAGE, n.id))
                    }
                }
                mgr.updateAppWidget(wid, v)
            }
        }
    }
}
