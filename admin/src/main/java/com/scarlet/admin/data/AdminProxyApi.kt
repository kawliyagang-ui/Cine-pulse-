package com.scarlet.admin.data

import okhttp3.RequestBody
import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Url

interface AdminProxyApi {
    @GET
    suspend fun getStatus(
        @Url url: String,
        @Header("Authorization") bearerToken: String
    ): Response<ResponseBody>

    @POST
    suspend fun postTestConnection(
        @Url url: String,
        @Header("Authorization") bearerToken: String,
        @Body body: RequestBody
    ): Response<ResponseBody>

    @PUT
    suspend fun putApiKey(
        @Url url: String,
        @Header("Authorization") bearerToken: String,
        @Body body: RequestBody
    ): Response<ResponseBody>
}
