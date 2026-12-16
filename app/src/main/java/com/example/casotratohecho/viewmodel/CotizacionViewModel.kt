package com.example.casotratohecho.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.casotratohecho.data.Cotizacion
import com.example.casotratohecho.data.CotizacionDao
import com.example.casotratohecho.data.remote.RetrofitClient
import com.example.casotratohecho.data.repository.CotizacionRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class CotizacionViewModel(
    private val repository: CotizacionRepository
) : ViewModel() {

    private val _clienteIdActual = MutableStateFlow<Int?>(null)

    val cotizaciones: StateFlow<List<Cotizacion>> = _clienteIdActual
        .flatMapLatest { id ->
            if (id != null) repository.observarCotizacionesPorCliente(id)
            else flowOf(emptyList())
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    // NUEVO: Feedback visual tras eliminar o guardar
    private val _successMessage = MutableStateFlow<String?>(null)
    val successMessage: StateFlow<String?> = _successMessage.asStateFlow()

    // NUEVO: Controla qué cotización está pendiente de confirmar eliminación
    private val _cotizacionAEliminar = MutableStateFlow<Cotizacion?>(null)
    val cotizacionAEliminar: StateFlow<Cotizacion?> = _cotizacionAEliminar.asStateFlow()

    fun seleccionarCliente(clienteId: Int) {
        _clienteIdActual.value = clienteId
        sincronizarCotizaciones(clienteId)
    }

    fun getCotizacionesPorCliente(clienteId: Int): StateFlow<List<Cotizacion>> {
        if (_clienteIdActual.value != clienteId) {
            seleccionarCliente(clienteId)
        }
        return cotizaciones
    }

    fun agregarCotizacion(cotizacion: Cotizacion) {
        viewModelScope.launch {
            _isLoading.value = true
            _errorMessage.value = null
            try {
                repository.crearCotizacion(cotizacion)
            } catch (e: Exception) {
                _errorMessage.value = "Error al guardar cotización: ${e.localizedMessage}"
            } finally {
                _isLoading.value = false
            }
        }
    }

    fun actualizarCotizacion(cotizacion: Cotizacion) {
        viewModelScope.launch {
            _isLoading.value = true
            _errorMessage.value = null
            try {
                repository.actualizarCotizacion(cotizacion)
            } catch (e: Exception) {
                _errorMessage.value = "Error al actualizar cotización: ${e.localizedMessage}"
            } finally {
                _isLoading.value = false
            }
        }
    }

    // NUEVO: Paso 1 — Abre el diálogo guardando la cotización seleccionada
    fun solicitarEliminarCotizacion(cotizacion: Cotizacion) {
        _cotizacionAEliminar.value = cotizacion
    }

    // NUEVO: Paso 2A — Cancela y cierra el diálogo
    fun cancelarEliminarCotizacion() {
        _cotizacionAEliminar.value = null
    }

    // NUEVO: Paso 2B — Confirma y ejecuta la eliminación
    fun confirmarEliminarCotizacion() {
        val cotizacion = _cotizacionAEliminar.value ?: return
        _cotizacionAEliminar.value = null
        eliminarCotizacion(cotizacion)
    }

    fun eliminarCotizacion(cotizacion: Cotizacion) {
        viewModelScope.launch {
            _isLoading.value = true
            _errorMessage.value = null
            try {
                repository.eliminarCotizacion(cotizacion)
                _successMessage.value = "Cotización eliminada correctamente"
            } catch (e: Exception) {
                _errorMessage.value = "Error al eliminar cotización: ${e.localizedMessage}"
            } finally {
                _isLoading.value = false
            }
        }
    }

    fun sincronizarCotizaciones(clienteId: Int? = _clienteIdActual.value) {
        val id = clienteId ?: return
        viewModelScope.launch {
            _isLoading.value = true
            _errorMessage.value = null
            try {
                repository.sincronizarDesdeBackend(id)
            } catch (e: Exception) {
                _errorMessage.value = "Sin conexión con el servidor. Mostrando datos locales."
            } finally {
                _isLoading.value = false
            }
        }
    }

    fun limpiarError() {
        _errorMessage.value = null
    }

    fun limpiarMensajeExito() {
        _successMessage.value = null
    }
}

class CotizacionViewModelFactory(
    private val cotizacionDao: CotizacionDao
) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(CotizacionViewModel::class.java)) {
            val repository = CotizacionRepository(
                cotizacionDao = cotizacionDao,
                backendApi = RetrofitClient.backendApi
            )
            @Suppress("UNCHECKED_CAST")
            return CotizacionViewModel(repository) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}