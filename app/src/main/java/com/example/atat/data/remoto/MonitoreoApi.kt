package com.example.atat.data.remoto

import com.example.atat.data.model.Galpon


class MonitoreoApi(private val api: ApiATAT = ClienteHttp.api){
    suspend fun consultarGalpones(): List<Galpon>{
        return api.listarGalpones()
    }

    suspend fun guardarUmbrales(id: String, advertencia: Double, critico: Double): Galpon{
        return api.actualizarUmbrales(id, UmbralesRequestDto(advertencia, critico))
    }

}