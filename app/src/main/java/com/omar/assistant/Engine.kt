package com.omar.assistant

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.AlarmClock
import com.omar.assistant.storage.AssistantDatabase
import com.omar.assistant.storage.MemoryEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.Locale

class Engine(private val context: Context) {

    private val db = AssistantDatabase.getInstance(context)
    private val httpClient = OkHttpClient()

    suspend fun handleCommand(rawCommand: String): String = withContext(Dispatchers.IO) {
        val command = rawCommand.trim()
        if (command.isEmpty()) return@withContext "اكتب أو انطق أمرًا أولًا."

        val lower = command.lowercase(Locale.ROOT)

        // حفظ مذكرة أو معلومة في قاعدة بيانات Room
        if (lower.startsWith("احفظ ") || lower.startsWith("تذكر ") || lower.startsWith("remember ")) {
            val note = command.substringAfter(" ").trim()
            db.memoryDao().insert(MemoryEntry(title = "ملاحظة", content = note))
            return@withContext "تم حفظ الملاحظة في ذاكرة مساعد عمر."
        }

        // عرض آخر الملاحظات المحفوظة
        if (lower.contains("الملاحظات") || lower.contains("الذاكرة") || lower.contains("memories")) {
            val items = db.memoryDao().recentMemories()
            if (items.isEmpty()) return@withContext "لا توجد ملاحظات محفوظة بعد."
            return@withContext items.take(5).joinToString("\n") { "• ${it.content}" }
        }

        // ضبط منبه سريع
        if (lower.contains("منبه") || lower.contains("alarm")) {
            val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            return@withContext "تم فتح إعدادات المنبه."
        }

        // فتح تطبيقات شائعة
        val appPackage = when {
            lower.contains("واتساب") || lower.contains("whatsapp") -> "com.whatsapp"
            lower.contains("يوتيوب") || lower.contains("youtube") -> "com.google.android.youtube"
            lower.contains("سبوتيفاي") || lower.contains("spotify") -> "com.spotify.music"
            lower.contains("كروم") || lower.contains("chrome") -> "com.android.chrome"
            else -> null
        }

        if (appPackage != null) {
            val launchIntent = context.packageManager.getLaunchIntentForPackage(appPackage)
            if (launchIntent != null) {
                launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(launchIntent)
                return@withContext "جاري فتح التطبيق."
            }
            val storeIntent = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$appPackage")).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(storeIntent)
            return@withContext "التطبيق غير مثبت، تم فتح المتجر."
        }

        // بحث سريع عبر Wikipedia API كاستجابة شبكية افتراضية
        return@withContext searchSummary(command)
    }

    private fun searchSummary(query: String): String {
        return try {
            val encoded = Uri.encode(query)
            val url = "https://ar.wikipedia.org/api/rest_v1/page/summary/$encoded"
            val request = Request.Builder().url(url).build()
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return "لم أجد نتيجة مباشرة لـ \"$query\"."
                }
                val body = response.body?.string().orEmpty()
                val json = JSONObject(body)
                val extract = json.optString("extract")
                if (extract.isNotBlank()) extract else "تم العثور على الصفحة بدون ملخص."
            }
        } catch (_: Exception) {
            "تعذر الاتصال بالشبكة الآن، لكن أوامر الذاكرة والتطبيقات تعمل."
        }
    }
}
