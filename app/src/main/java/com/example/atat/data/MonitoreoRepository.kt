package com.example.atat.data

import android.content.Context
import android.util.Log
import com.example.atat.data.local.AlmacenLocal
import com.example.atat.data.model.Alerta
import com.example.atat.data.model.Evento
import com.example.atat.data.model.Galpon
import com.example.atat.data.model.Medicion
import com.example.atat.data.model.EstadoGalpon
import com.example.atat.data.remoto.MonitoreoApi
import com.example.atat.nativo.Notificador
import com.example.atat.nativo.Vibrador
import com.example.atat.util.Fechas
import com.example.atat.util.formatear
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import retrofit2.HttpException
import java.io.IOException

class MonitoreoRepository(contexto: Context) {

    companion object {
        private var instancia: MonitoreoRepository? = null

        fun obtener(contexto: Context): MonitoreoRepository {
            if (instancia == null) {
                instancia = MonitoreoRepository(contexto.applicationContext)
            }
            return instancia!!
        }
    }

    private val almacen = AlmacenLocal(contexto)
    private val api = MonitoreoApi()
    private val notificador = Notificador(contexto)
    private val vibrador = Vibrador(contexto)

    private val _galpones = MutableStateFlow<List<Galpon>>(emptyList())
    val galpones: StateFlow<List<Galpon>> = _galpones.asStateFlow()

    private val _mediciones = MutableStateFlow<List<Medicion>>(emptyList())
    val mediciones: StateFlow<List<Medicion>> = _mediciones.asStateFlow()

    private val _alertas = MutableStateFlow<List<Alerta>>(emptyList())
    val alertas: StateFlow<List<Alerta>> = _alertas.asStateFlow()

    private val _eventos = MutableStateFlow<List<Evento>>(emptyList())
    val eventos: StateFlow<List<Evento>> = _eventos.asStateFlow()

    private val _ultimaActualizacion = MutableStateFlow("")
    val ultimaActualizacion: StateFlow<String> = _ultimaActualizacion.asStateFlow()

    suspend fun iniciar() {
        val guardados = almacen.leerTodo()
        if (guardados.galpones.isNotEmpty()) {
            _galpones.value = guardados.galpones
            _mediciones.value = guardados.mediciones
            _alertas.value = guardados.alertas
            _eventos.value = guardados.eventos
            _ultimaActualizacion.value = Fechas.ahoraIso()
        }
        actualizar()
    }

    private val _error = MutableStateFlow("")
    val error: StateFlow<String> = _error.asStateFlow()
    suspend fun actualizar() {
        val galponesNuevos = try {
            api.consultarGalpones()
        } catch (error: HttpException) {
            _error.value = "El servidor respondió ${error.code()}"
            Log.e("ATAT", "Error HTTP consultando galpones", error)
            return
        } catch (error: IOException) {
            _error.value = "No hay conexión con el servidor"
            Log.e("ATAT", "Error de red consultando galpones", error)
            return
        }
        _error.value = ""
    }
    suspend fun registrarEvento(
        galponId: String,
        tipo: String,
        descripcion: String,
        responsable: String,
        temperatura: Double
    ) {
        val galpon = _galpones.value.firstOrNull { it.id == galponId }
        val evento = Evento(
            id = "e" + System.currentTimeMillis(),
            galponId = galponId,
            galponNombre = galpon?.nombre ?: "Galpon sin nombre",
            tipo = tipo,
            descripcion = descripcion,
            responsable = responsable,
            temperatura = temperatura,
            fechaRegistro = Fechas.ahoraIso()
        )
        _eventos.value = listOf(evento) + _eventos.value
        almacen.guardarEventos(_eventos.value)
    }

    suspend fun resolverAlerta(id: String) {
        val lista = _alertas.value.map { alerta ->
            if (alerta.id == id) alerta.copy(activa = false) else alerta
        }
        _alertas.value = lista
        almacen.guardarAlertas(lista)
    }

    suspend fun marcarAlertaVista(id: String) {
        val lista = _alertas.value.map { alerta ->
            if (alerta.id == id) alerta.copy(vista = true) else alerta
        }
        _alertas.value = lista
        almacen.guardarAlertas(lista)
    }

    suspend fun actualizarUmbrales(galponId: String, advertencia: Double, critico: Double) {
        try {
            val actualizado = api.guardarUmbrales(galponId, advertencia, critico)
            _galpones.value = _galpones.value.map { galpon ->
                if (galpon.id == galponId) actualizado else galpon
            }
            almacen.guardarGalpones(_galpones.value)
        } catch (error: Exception) {
            Log.e("ATAT", "No se pudo guardar el umbral", error)
        }
    }

    private fun estadosPorGalpon(galpones: List<Galpon>): Map<String, EstadoGalpon> {
        val estados = mutableMapOf<String, EstadoGalpon>()
        for (galpon in galpones) {
            estados[galpon.id] = galpon.estado()
        }
        return estados
    }

    private fun detectarAlertas(
        galpones: List<Galpon>,
        actuales: List<Alerta>,
        estadosPrevios: Map<String, EstadoGalpon>
    ): List<Alerta> {
        val resultado = actuales.toMutableList()
        for (galpon in galpones) {
            val estado = galpon.estado()
            val indice = resultado.indexOfLast { alerta ->
                alerta.galponId == galpon.id
            }
            val ultima = if (indice == -1) null else resultado[indice]
            if (estado == EstadoGalpon.NORMAL) {
                // El galpon volvio a su rango normal: la alerta activa se cierra sola.
                if (ultima != null && ultima.activa) {
                    resultado[indice] = ultima.copy(activa = false)
                }
                continue
            }
            val resuelta = ultima != null && !ultima.activa
            if (resuelta) {
                // Una alerta resuelta no se repite: solo vuelve a aparecer si el galpon se
                // recupero o si el estado actual es mas severo que el que se resolvio.
                val estadoPrevio = estadosPrevios[galpon.id]
                val seRecuperero = estadoPrevio == null || estadoPrevio == EstadoGalpon.NORMAL
                val severidadActual = if (estado == EstadoGalpon.CRITICO) 2 else 1
                val severidadResuelta = if (ultima?.tipo == "Critico") 2 else 1
                if (!seRecuperero && severidadActual <= severidadResuelta) {
                    continue
                }
            }
            val mensaje = construirMensaje(galpon, estado)
            if (ultima == null || resuelta) {
                resultado.add(
                    Alerta(
                        id = "a" + System.currentTimeMillis() + galpon.id,
                        galponId = galpon.id,
                        galponNombre = galpon.nombre,
                        tipo = if (estado == EstadoGalpon.CRITICO) "Critico" else "Advertencia",
                        mensaje = mensaje,
                        fechaAlerta = Fechas.ahoraIso(),
                        activa = true,
                        vista = false
                    )
                )
            } else {
                val alerta = resultado[indice]
                if (estado == EstadoGalpon.CRITICO && alerta.tipo != "Critico") {
                    resultado[indice] = alerta.copy(
                        tipo = "Critico",
                        mensaje = mensaje,
                        fechaAlerta = Fechas.ahoraIso(),
                        vista = false
                    )
                }
            }
        }
        return resultado
    }

    private fun construirMensaje(galpon: Galpon, estado: EstadoGalpon): String {
        if (estado == EstadoGalpon.CRITICO) {
            return "Temperatura de " + formatear(galpon.temperatura) + " C supero el limite critico"
        }
        return "Temperatura de " + formatear(galpon.temperatura) + " C en zona de advertencia"
    }

    private fun avisarCriticas(nuevas: List<Alerta>, anteriores: List<Alerta>) {
        for (alerta in nuevas) {
            if (!alerta.activa || alerta.tipo != "Critico") {
                continue
            }
            val previa = anteriores.firstOrNull { anterior -> anterior.id == alerta.id }
            if (previa != null && previa.tipo == "Critico") {
                continue
            }
            notificador.avisar(alerta)
            vibrador.vibrar()
        }
    }
}
