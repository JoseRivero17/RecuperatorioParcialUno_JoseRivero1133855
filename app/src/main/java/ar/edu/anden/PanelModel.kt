package ar.edu.anden

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class PanelState(
    val rows: List<Robot> = emptyList(),
    val selectedId: String? = null,
    val lowOnly: Boolean = false,
    val inspected: Set<String> = emptySet(),
    val busy: Boolean = false,
    val status: String = ""
) {
    // La ficha se deriva de la ronda actual: siempre muestra los datos vigentes de la unidad.
    val detail: Robot? get() = rows.find { it.id == selectedId }
    // El filtro solo cambia lo que se muestra: se deriva de la ronda completa, sin pedir nada a la red.
    val visible: List<Robot> get() = if (lowOnly) rows.filter { it.battery < 30 } else rows
}

class PanelModel(app: Application) : AndroidViewModel(app) {
    private val repo = FleetRepository(app)
    private val current = MutableStateFlow(PanelState())
    val state = current.asStateFlow()

    init { load(false) }

    fun inspect(robot: Robot) = current.update { it.copy(selectedId = robot.id) }

    fun showLowOnly(enabled: Boolean) = current.update { it.copy(lowOnly = enabled) }

    fun markInspected(id: String) {
        viewModelScope.launch {
            val marks = withContext(Dispatchers.IO) {
                repo.markInspected(id)
                repo.inspected()
            }
            current.update { it.copy(inspected = marks) }
        }
    }

    fun load(remote: Boolean) {
        if (current.value.busy) return
        current.update { it.copy(busy = true) }
        viewModelScope.launch {
            try {
                val (rows, marks) = withContext(Dispatchers.IO) {
                    (if (remote) repo.refresh() else repo.local()) to repo.inspected()
                }
                current.update {
                    it.copy(
                        rows = rows,
                        inspected = marks,
                        // Si la unidad seleccionada ya no está en la ronda, se cierra su ficha.
                        selectedId = it.selectedId?.takeIf { id -> rows.any { robot -> robot.id == id } },
                        status = if (remote) "Actualización recibida" else "Copia local"
                    )
                }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (invalid: InvalidRoundException) {
                current.update { it.copy(status = invalid.message.orEmpty()) }
            } catch (error: Exception) {
                current.update { it.copy(status = "Lectura fallida. Podés reintentar.") }
            } finally {
                current.update { it.copy(busy = false) }
            }
        }
    }
    override fun onCleared() { repo.close() }
}
