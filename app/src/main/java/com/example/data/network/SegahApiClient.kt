package com.example.data.network

import android.content.Context
import com.example.data.local.SegahPreferences
import com.example.data.model.ApiOutcome
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

class SegahApiClient(
    context: Context,
    private val preferences: SegahPreferences
) {
    val cookieJar = PersistentCookieJar(context)

    private val client: OkHttpClient = OkHttpClient.Builder()
        .cookieJar(cookieJar)
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .retryOnConnectionFailure(true)
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val appUserAgent = "Mozilla/5.0 (Linux; Android) SegahApp/1.0"

    private fun endpointUrl(action: String, queryParams: Map<String, String> = emptyMap()): Pair<String, String>? {
        val base = preferences.serverBaseUrl.trimEnd('/')
        if (base.isEmpty()) return null
        val parsed = "$base/api/index.php".toHttpUrlOrNull() ?: return null
        val urlBuilder = parsed.newBuilder().addQueryParameter("action", action)
        queryParams.forEach { (k, v) -> urlBuilder.addQueryParameter(k, v) }
        val origin = buildString {
            append(parsed.scheme)
            append("://")
            append(parsed.host)
            val defaultPort = if (parsed.scheme == "https") 443 else 80
            if (parsed.port != defaultPort) {
                append(":")
                append(parsed.port)
            }
        }
        return urlBuilder.build().toString() to origin
    }

    suspend fun get(
        action: String,
        queryParams: Map<String, String> = emptyMap()
    ): ApiOutcome<JSONObject> = withContext(Dispatchers.IO) {
        val (url, _) = endpointUrl(action, queryParams)
            ?: return@withContext ApiOutcome.Failure("آدرس سرور سه‌گاه تنظیم نشده است.", errorCode = "no_server")

        val request = Request.Builder()
            .url(url)
            .get()
            .header("User-Agent", appUserAgent)
            .header("Accept", "application/json")
            .header("X-Requested-With", "XMLHttpRequest")
            .build()

        execute(request, action)
    }

    suspend fun post(
        action: String,
        payload: JSONObject = JSONObject()
    ): ApiOutcome<JSONObject> = withContext(Dispatchers.IO) {
        val (url, origin) = endpointUrl(action)
            ?: return@withContext ApiOutcome.Failure("آدرس سرور سه‌گاه تنظیم نشده است.", errorCode = "no_server")

        val body = payload.toString().toRequestBody(jsonMediaType)
        val request = Request.Builder()
            .url(url)
            .post(body)
            .header("User-Agent", appUserAgent)
            .header("Accept", "application/json")
            .header("Content-Type", "application/json; charset=utf-8")
            .header("X-Requested-With", "XMLHttpRequest")
            .header("Origin", origin)
            .build()

        execute(request, action)
    }

    private fun execute(request: Request, action: String): ApiOutcome<JSONObject> {
        return try {
            client.newCall(request).execute().use { response ->
                val rawBody = response.body?.string().orEmpty()
                val json = try {
                    if (rawBody.isNotBlank()) JSONObject(rawBody) else JSONObject()
                } catch (_: Exception) {
                    val snippet = rawBody
                        .replace(Regex("<[^>]*>"), " ")
                        .replace(Regex("\\s+"), " ")
                        .trim()
                        .take(120)
                    return ApiOutcome.Failure(
                        message = if (response.isSuccessful) {
                            "پاسخ سرور JSON معتبر نیست (اکشن: $action). مسیر api/index.php را بررسی کنید." +
                                if (snippet.isNotEmpty()) "\nپاسخ: $snippet" else ""
                        } else {
                            "خطای ارتباط با سرور (کد ${response.code}، اکشن: $action)" +
                                if (snippet.isNotEmpty()) "\nپاسخ: $snippet" else ""
                        },
                        httpCode = response.code,
                        errorCode = "invalid_json"
                    )
                }

                val isOk = when {
                    json.has("ok") -> json.optBoolean("ok", true)
                    json.has("success") -> json.optBoolean("success", true)
                    else -> true
                }

                if (response.isSuccessful && isOk) {
                    ApiOutcome.Success(json)
                } else {
                    val errorCode = json.optString("error", json.optString("code", ""))
                    val serverMsg = listOf(
                        json.optString("message", ""),
                        json.optString("error", ""),
                        json.optString("msg", ""),
                        json.optString("detail", "")
                    ).firstOrNull { it.isNotBlank() }.orEmpty()

                    val fallbackMsg = when (response.code) {
                        400 -> "درخواست نامعتبر است (کد ۴۰۰، اکشن: $action)."
                        401 -> "نشست کاربری منقضی شده است. لطفاً دوباره وارد شوید."
                        403 -> "دسترسی مجاز نیست یا فایروال هاست درخواست را مسدود کرده (کد ۴۰۳)."
                        404 -> "فایل api/index.php روی این آدرس پیدا نشد (کد ۴۰۴)."
                        405 -> "متد درخواست روی سرور مجاز نیست (کد ۴۰۵، اکشن: $action)."
                        406 -> "فایروال هاست (ModSecurity) درخواست را مسدود کرد (کد ۴۰۶)."
                        409 -> "این عملیات قبلاً انجام شده و قفل است (کد ۴۰۹)."
                        429 -> "تعداد تلاش‌های ناموفق زیاد بوده است. لطفاً چند دقیقه صبر کنید."
                        500 -> "خطای داخلی PHP در سرور (کد ۵۰۰، اکشن: $action). لاگ خطای هاست را بررسی کنید."
                        503 -> "تنظیمات اتصال MySQL (config.php) هنوز کامل نشده است."
                        else -> "خطا در ارتباط با سرور (کد ${response.code}، اکشن: $action)."
                    }
                    val message = if (serverMsg.isNotBlank()) {
                        "$serverMsg (کد ${response.code} - $action)"
                    } else {
                        fallbackMsg
                    }
                    ApiOutcome.Failure(
                        message = message,
                        httpCode = response.code,
                        errorCode = errorCode
                    )
                }
            }
        } catch (e: IOException) {
            ApiOutcome.Failure(
                message = "امکان برقراری ارتباط با سرور نیست. آدرس سایت، SSL و اینترنت را بررسی کنید. (${e.localizedMessage ?: "خطای شبکه"})",
                errorCode = "network_error"
            )
        } catch (e: Exception) {
            ApiOutcome.Failure(
                message = e.localizedMessage ?: "خطای غیرمنتظره در ارتباط با سرور.",
                errorCode = "unknown_error"
            )
        }
    }
}
