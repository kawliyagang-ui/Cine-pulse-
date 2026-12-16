package com.example.data.remote

import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Url

interface ScarletProxyApi {
    @GET
    suspend fun getRaw(
        @Url url: String,
        @Header("X-Scarlet-Client") clientHeader: String = "scarlet-android-main"
    ): Response<ResponseBody>
}
