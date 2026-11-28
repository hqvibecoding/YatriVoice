package com.example.data.remote

import com.example.BuildConfig
import com.google.android.gms.tasks.Tasks
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.util.concurrent.TimeUnit

/**
 * Configures Retrofit + OkHttp for communicating with the YatriVoice backend proxy.
 * Automatically attaches the signed-in user's Firebase ID token when available.
 * Safely returns `null` if `BuildConfig.YATRI_BACKEND_BASE_URL` is unconfigured,
 * allowing offline fallback providers to operate transparently.
 */
object BackendNetworkClient {

    fun createBackendApi(
        baseUrl: String = BuildConfig.YATRI_BACKEND_BASE_URL
    ): YatriVoiceBackendApi? {
        val trimmed = baseUrl.trim()
        if (trimmed.isBlank()) return null
        if (!trimmed.startsWith("https://") && !trimmed.startsWith("http://")) return null

        val normalizedUrl = if (trimmed.endsWith("/")) trimmed else "$trimmed/"

        val clientBuilder = OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .writeTimeout(10, TimeUnit.SECONDS)
            .addInterceptor { chain ->
                val orig = chain.request()
                val reqBuilder = orig.newBuilder()
                if (orig.header("Authorization").isNullOrBlank()) {
                    val user = runCatching { Firebase.auth.currentUser }.getOrNull()
                    val token = if (user != null) {
                        runCatching { Tasks.await(user.getIdToken(false), 3, TimeUnit.SECONDS).token }.getOrNull()
                    } else null
                    if (!token.isNullOrBlank()) {
                        reqBuilder.header("Authorization", "Bearer $token")
                    }
                }
                chain.proceed(reqBuilder.build())
            }

        if (BuildConfig.DEBUG) {
            clientBuilder.addInterceptor(
                HttpLoggingInterceptor().apply { level = HttpLoggingInterceptor.Level.BASIC }
            )
        }

        val moshi = Moshi.Builder()
            .addLast(KotlinJsonAdapterFactory())
            .build()

        return Retrofit.Builder()
            .baseUrl(normalizedUrl)
            .client(clientBuilder.build())
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(YatriVoiceBackendApi::class.java)
    }
}
