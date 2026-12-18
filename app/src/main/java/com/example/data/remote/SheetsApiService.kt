package com.example.data.remote

import com.example.BuildConfig
import com.example.security.SecurityUtils
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.Body
import retrofit2.http.POST
import retrofit2.http.Url
import java.io.IOException
import java.util.concurrent.TimeUnit

interface SheetsApiService {
    @POST
    suspend fun pushSync(
        @Url webAppUrl: String,
        @Body body: SyncPushRequest
    ): SyncApiResponse

    @POST
    suspend fun pullSync(
        @Url webAppUrl: String,
        @Body body: SyncPullRequest
    ): SyncApiResponse
}

object SheetsApiFactory {
    val moshi: Moshi by lazy {
        Moshi.Builder()
            .addLast(KotlinJsonAdapterFactory())
            .build()
    }

    private val httpsAndHostGuard = Interceptor { chain ->
        val req = chain.request()
        if (!req.url.isHttps || !SecurityUtils.isSafePublicHost(req.url.host)) {
            throw IOException("Blocked unsafe sync endpoint: ${req.url.host}")
        }
        chain.proceed(req)
    }

    private val okHttpClient: OkHttpClient by lazy {
        val builder = OkHttpClient.Builder()
            .followRedirects(true)
            .followSslRedirects(true)
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .writeTimeout(25, TimeUnit.SECONDS)
            .addNetworkInterceptor(httpsAndHostGuard)

        if (BuildConfig.DEBUG) {
            val logger = HttpLoggingInterceptor().apply {
                level = HttpLoggingInterceptor.Level.BASIC
                redactHeader("Authorization")
                redactHeader("Cookie")
            }
            builder.addInterceptor(logger)
        }
        builder.build()
    }

    val service: SheetsApiService by lazy {
        Retrofit.Builder()
            .baseUrl("https://script.google.com/")
            .client(okHttpClient)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(SheetsApiService::class.java)
    }
}
