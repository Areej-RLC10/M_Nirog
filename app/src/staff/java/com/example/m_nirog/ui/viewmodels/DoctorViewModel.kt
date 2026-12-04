package com.example.m_nirog.ui.viewmodels

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.m_nirog.core.ApiClient
import com.example.m_nirog.core.SessionStore
import com.example.m_nirog.data.friendlyMessage
import com.example.m_nirog.models.DoctorQueueItem
import com.example.m_nirog.models.StaffLabValue
import com.example.m_nirog.models.StaffSessionInfo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

data class DoctorUiState(
    val session: StaffSessionInfo = StaffSessionInfo(),
    val queue: List<DoctorQueueItem> = emptyList(),
    val busy: Boolean = false,
    val pdfLoading: Boolean = false,
    val pdfBytes: ByteArray? = null,
    val showPdfDialog: Boolean = false,
    val error: String? = null,
    val message: String? = null,
) {
    fun find(bookingId: String): DoctorQueueItem? = queue.firstOrNull { it.bookingId == bookingId }
}

class DoctorViewModel(app: Application) : AndroidViewModel(app) {
    private val store = SessionStore(app)
    private val api = ApiClient(store)

    private val _state = MutableStateFlow(DoctorUiState())
    val state: StateFlow<DoctorUiState> = _state.asStateFlow()

    fun load(silent: Boolean = false) {
        viewModelScope.launch {
            if (!silent) _state.update { it.copy(busy = true, error = null) }
            runCatching {
                val sessObj = JSONObject(api.get("/me/session"))
                val session = StaffSessionInfo(
                    userId = sessObj.optString("userId"),
                    phone = sessObj.optString("phone"),
                    fullName = sessObj.optString("fullName"),
                    role = sessObj.optString("role"),
                    isOwner = sessObj.optBoolean("isOwner", false),
                    city = sessObj.optString("city"),
                    nmcNumber = sessObj.optString("nmcNumber"),
                )
                val queue = parseQueue(JSONArray(api.get("/doctor/queue")))
                session to queue
            }.onSuccess { (session, list) ->
                _state.update { it.copy(session = session, queue = list, busy = if (silent) it.busy else false) }
            }.onFailure { e ->
                if (!silent) _state.update { it.copy(busy = false, error = e.friendlyMessage()) }
            }
        }
    }

    fun claim(bookingId: String) {
        viewModelScope.launch {
            _state.update { it.copy(busy = true, error = null, message = null) }
            runCatching { api.post("/doctor/bookings/$bookingId/claim", JSONObject()) }
                .onSuccess {
                    _state.update { it.copy(message = "Case claimed for review.") }
                    load()
                }
                .onFailure { e -> _state.update { it.copy(busy = false, error = e.friendlyMessage()) } }
        }
    }

    fun complete(
        bookingId: String,
        advice: String,
        nmcNumber: String,
        doctorName: String,
        urgent: Boolean,
        onSuccess: () -> Unit,
    ) {
        viewModelScope.launch {
            _state.update { it.copy(busy = true, error = null, message = null) }
            runCatching {
                val body = JSONObject()
                    .put("advice", advice.trim())
                    .put("nmcNumber", nmcNumber.trim())
                    .put("doctorName", doctorName.trim())
                    .put("urgent", urgent)
                api.post("/doctor/bookings/$bookingId/complete", body)
            }.onSuccess {
                _state.update { it.copy(message = "Report signed and sent to patient.") }
                load()
                onSuccess()
            }.onFailure { e ->
                _state.update { it.copy(busy = false, error = e.friendlyMessage()) }
            }
        }
    }

    fun returnToLab(bookingId: String, reason: String, onSuccess: () -> Unit) {
        viewModelScope.launch {
            _state.update { it.copy(busy = true, error = null, message = null) }
            runCatching {
                api.post("/doctor/bookings/$bookingId/return-to-lab", JSONObject().put("reason", reason.trim()))
            }.onSuccess {
                _state.update { it.copy(message = "Returned to lab for correction.") }
                load()
                onSuccess()
            }.onFailure { e ->
                _state.update { it.copy(busy = false, error = e.friendlyMessage()) }
            }
        }
    }

    fun openPdf(bookingId: String) {
        viewModelScope.launch {
            _state.update { it.copy(showPdfDialog = true, pdfLoading = true, pdfBytes = null, error = null) }
            runCatching { api.getBytes("/doctor/bookings/$bookingId/pdf").second }
                .onSuccess { bytes -> _state.update { it.copy(pdfLoading = false, pdfBytes = bytes) } }
                .onFailure { e -> _state.update { it.copy(pdfLoading = false, showPdfDialog = false, error = e.friendlyMessage()) } }
        }
    }

    fun closePdfDialog() = _state.update { it.copy(showPdfDialog = false, pdfBytes = null) }
    fun clearFeedback() = _state.update { it.copy(error = null, message = null) }
    fun reset() { _state.value = DoctorUiState() }

    private fun parseQueue(arr: JSONArray): List<DoctorQueueItem> = buildList {
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val valsArr = o.optJSONArray("values") ?: JSONArray()
            val vals = buildList {
                for (j in 0 until valsArr.length()) {
                    val v = valsArr.getJSONObject(j)
                    add(
                        StaffLabValue(
                            id = v.optString("id"),
                            name = v.getString("name"),
                            value = v.getString("value"),
                            unit = v.optString("unit"),
                            referenceLow = v.optString("referenceLow"),
                            referenceHigh = v.optString("referenceHigh"),
                            flag = v.optString("flag", "NORMAL"),
                            flaggedByPatient = v.optBoolean("flaggedByPatient", false),
                            patientNote = v.optString("patientNote").takeIf { it.isNotBlank() && !v.isNull("patientNote") },
                        ),
                    )
                }
            }
            add(
                DoctorQueueItem(
                    bookingId = o.getString("bookingId"),
                    packageName = o.getString("packageName"),
                    patientName = o.getString("patientName"),
                    patientGender = o.optString("patientGender"),
                    patientDob = o.optString("patientDob"),
                    city = o.getString("city"),
                    dateLabel = o.getString("dateLabel"),
                    status = o.getString("status"),
                    assignedDoctorId = o.optString("assignedDoctorId").takeIf { it.isNotBlank() && !o.isNull("assignedDoctorId") },
                    values = vals,
                    isUrgent = o.optBoolean("isUrgent", false),
                    hasPdf = o.optBoolean("hasPdf", false),
                    verificationDeadlineMs = if (o.isNull("verificationDeadlineMs")) null else o.optLong("verificationDeadlineMs"),
                    flaggedReason = o.optString("flaggedReason").takeIf { it.isNotBlank() && !o.isNull("flaggedReason") },
                ),
            )
        }
    }
}
