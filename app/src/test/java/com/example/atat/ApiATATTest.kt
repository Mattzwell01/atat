package com.example.atat

import com.example.atat.data.remoto.ApiATAT
import com.example.atat.data.remoto.ClienteHttp
import junit.framework.TestCase.assertEquals
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory

class ApiATATTest {
    private val servidor = MockWebServer()

    @After
    fun tearDown(){
        servidor.shutdown()
    }

    @Test
    fun apiDevuelveGalponesDelServidor(){
        servidor.enqueue(
            MockResponse().setBody(
                """[{"id":"g1","nombre":"Galpon A","granja":"Melipilla","ubicacion":"Poniente",
                   "latitud":-33.36,"longitud":-71.21,"temperatura":27.4,"humedad":58.6,
                   "umbralAdvertencia":30.0,"umbralCritico":33.0,"estado":"NORMAL",
                   "fechaMedicion":"2026-11-25T19:20:41"}]"""
            )
        )
        val api = Retrofit.Builder()
            .baseUrl(servidor.url("/"))
            .addConverterFactory(ClienteHttp.json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(ApiATAT::class.java)

        val galpones = runBlocking { api.listarGalpones() }

        assertEquals(1,galpones.size)
        assertEquals("g1", galpones.first().id)
        assertEquals("2026-11-25T19:20:41", galpones.first().fechaMedicion)
    }
}