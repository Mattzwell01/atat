package com.example.atat.data.remoto

import com.example.atat.BuildConfig
import com.example.atat.data.model.Galpon
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.PUT
import retrofit2.http.Path
import java.util.concurrent.TimeUnit

interface ApiATAT {
    @GET("api/galpones")
    suspend fun listarGalpones(): List<Galpon>

    @PUT("api/galpones/{id}/umbrales")
    suspend fun actualizarUmbrales(
        @Path("id") id: String,
        @Body body: UmbralesRequestDto
    ): Galpon
}

@Serializable
data class UmbralesRequestDto(
    val umbralAdvertencia: Double,
    val umbralCritico: Double
)

object ClienteHttp {

    val json = Json { ignoreUnknownKeys = true }

    private val cliente = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()

    val api: ApiATAT by lazy {
        Retrofit.Builder()
            .baseUrl(BuildConfig.API_BASE_URL)
            .client(cliente)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(ApiATAT::class.java)
    }
}