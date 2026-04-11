package com.example.frontend

import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Query

interface BFFApiService {

    @GET("v1/screen/home")
    suspend fun getHomeScreen(
        @Header("X-User-ID") userId: String,
        @Header("X-Platform") platform: String,
        @Header("X-App-Version") appVersion: String = "1.0.0",
        @Query("device_type") deviceType: String = "phone",
    ): Response<ResponseBody>

    @GET("v1/screen/detail/{contentId}")
    suspend fun getDetailScreen(
        @retrofit2.http.Path("contentId") contentId: String,
        @Header("X-User-ID") userId: String,
        @Header("X-Platform") platform: String = "android",
        @Header("X-App-Version") appVersion: String = "1.0.0",
        @Query("device_type") deviceType: String = "phone",
    ): Response<ResponseBody>

    @GET("v1/screen/browse")
    suspend fun getBrowseScreen(
        @Header("X-User-ID") userId: String,
        @Header("X-Platform") platform: String = "android",
        @Header("X-App-Version") appVersion: String = "1.0.0",
        @Query("device_type") deviceType: String = "phone",
    ): Response<ResponseBody>

    @GET("v1/screen/library")
    suspend fun getLibraryScreen(
        @Header("X-User-ID") userId: String,
        @Header("X-Platform") platform: String = "android",
        @Header("X-App-Version") appVersion: String = "1.0.0",
        @Query("device_type") deviceType: String = "phone",
    ): Response<ResponseBody>

    @GET("v1/screen/profile")
    suspend fun getProfileScreen(
        @Header("X-User-ID") userId: String,
        @Header("X-Platform") platform: String = "android",
        @Header("X-App-Version") appVersion: String = "1.0.0",
        @Query("device_type") deviceType: String = "phone",
    ): Response<ResponseBody>
}
