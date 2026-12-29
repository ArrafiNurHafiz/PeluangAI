package id.peluang

import androidx.compose.runtime.*
import org.json.JSONObject

@Composable
internal fun RecoveryAdvice(model: AppModel, taskId: Long?, incidentId: Long?) {
    var result by remember(taskId, incidentId, model.revision) { mutableStateOf<JSONObject?>(null) }
    val retry = result?.text("status") == "unavailable"
    Secondary(if (retry) "Coba analisis lagi" else "Tinjau risiko dengan AI") {
        model.submit(refresh = false) { api ->
            result = null
            result = api.post("agent/recovery", json("task_id" to taskId, "incident_id" to incidentId))
        }
    }
    result?.let { if (retry) Notice(it.text("explanation")) else Hint(it.text("explanation")) }
}
