package com.example.disconnect.data.api

import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit

object RetrofitClient {

    private var cachedApi: DisConnectApi? = null
    private var cachedBaseUrl: String = ""

    /**
     * Returns a [DisConnectApi] pointed at [serverIp]:8000.
     * The instance is recreated only when the IP changes.
     */
    fun getApi(serverIp: String): DisConnectApi {
        val baseUrl = "http://$serverIp:8000/"
        if (cachedApi != null && cachedBaseUrl == baseUrl) return cachedApi!!

        val logging = HttpLoggingInterceptor().apply {
            level = HttpLoggingInterceptor.Level.BASIC
        }
        val client = OkHttpClient.Builder()
            .addInterceptor(logging)
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .build()

        cachedBaseUrl = baseUrl
        cachedApi = Retrofit.Builder()
            .baseUrl(baseUrl)
            .client(client)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(DisConnectApi::class.java)

        return cachedApi!!
    }
}
