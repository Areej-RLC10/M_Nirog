package com.example.m_nirog.ui.viewmodels

import android.app.Application
import android.net.Uri
import android.util.Base64
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.m_nirog.core.ApiClient
import com.example.m_nirog.core.SessionStore
import com.example.m_nirog.data.friendlyMessage
import com.example.m_nirog.models.LabQueueItem
import com.example.m_nirog.models.StaffLabValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

data class LabUiState(
    val queue: List<LabQueueItem> = emptyList(),
    val busy: Boolean = false,
    val pdfLoading: Boolean = false,
    val pdfBytes: ByteArray? = null,
    val showPdfDialog: Boolean = false,
    val error: String? = null,
    val message: String? = null,
) {
    fun find(bookingId: String): LabQueueItem? = queue.firstOrNull { it.bookingId == bookingId }
}

class LabViewModel(app: Application) : AndroidViewModel(app) {
    private val appContext = app.applicationContext
    private val store = SessionStore(app)
    private val api = ApiClient(store)

    private val _state = MutableStateFlow(LabUiState())
    val state: StateFlow<LabUiState> = _state.asStateFlow()

    fun load(silent: Boolean = false) {
        viewModelScope.launch {
            if (!silent) _state.update { it.copy(busy = true, error = null) }
            runCatching { parseQueue(JSONArray(api.get("/lab/queue"))) }
                .onSuccess { list -> _state.update { it.copy(queue = list, busy = if (silent) it.busy else false) } }
                .onFailure { e -> if (!silent) _state.update { it.copy(busy = false, error = e.friendlyMessage()) } }
        }
    }

    fun receiveSample(bookingId: String, barcode: String) {
        viewModelScope.launch {
            _state.update { it.copy(busy = true, error = null, message = null) }
            runCatching {
                api.post("/lab/bookings/$bookingId/receive", JSONObject().put("barcode", barcode.trim()))
            }.onSuccess {
                _state.update { it.copy(message = "Sample verified and received at lab.") }
                load()
            }.onFailure { e ->
                _state.update { it.copy(busy = false, error = e.friendlyMessage()) }
            }
        }
    }

    fun startTesting(bookingId: String) {
        viewModelScope.launch {
            _state.update { it.copy(busy = true, error = null, message = null) }
            runCatching {
                api.post("/lab/bookings/$bookingId/start-testing", JSONObject())
            }.onSuccess {
                _state.update { it.copy(message = "Sample testing started.") }
                load()
            }.onFailure { e ->
                _state.update { it.copy(busy = false, error = e.friendlyMessage()) }
            }
        }
    }

    fun rejectSample(bookingId: String, reason: String) {
        viewModelScope.launch {
            _state.update { it.copy(busy = true, error = null, message = null) }
            runCatching {
                val res = JSONObject(
                    api.post("/lab/bookings/$bookingId/reject-sample", JSONObject().put("reason", reason.trim())),
                )
                res.optString("status", "RECOLLECTION_REQUIRED")
            }.onSuccess { nextStatus ->
                val msg = if (nextStatus == "CANCELLED") {
                    "2nd rejection: booking auto-cancelled and refund initiated."
                } else {
                    "Sample rejected; patient notified for free recollection."
                }
                _state.update { it.copy(message = msg) }
                load()
            }.onFailure { e ->
                _state.update { it.copy(busy = false, error = e.friendlyMessage()) }
            }
        }
    }

    fun uploadReport(
        bookingId: String,
        values: List<StaffLabValue>,
        pdfUri: Uri?,
        urgent: Boolean,
        onSuccess: () -> Unit,
    ) {
        viewModelScope.launch {
            _state.update { it.copy(busy = true, error = null, message = null) }
            runCatching {
                val pdfBase64 = if (pdfUri != null) {
                    withContext(Dispatchers.IO) {
                        val bytes = appContext.contentResolver.openInputStream(pdfUri)?.use { it.readBytes() }
                            ?: throw IllegalStateException("Unable to read selected PDF.")
                        if (bytes.size > 10 * 1024 * 1024) {
                            throw IllegalArgumentException("PDF exceeds 10 MB limit.")
                        }
                        Base64.encodeToString(bytes, Base64.NO_WRAP)
                    }
                } else ""
                val arr = JSONArray()
                values.forEach { v ->
                    arr.put(
                        JSONObject()
                            .put("id", v.id)
                            .put("name", v.name.trim())
                            .put("value", v.value.trim())
                            .put("unit", v.unit.trim())
                            .put("referenceLow", v.referenceLow.trim())
                            .put("referenceHigh", v.referenceHigh.trim())
                            .put("flag", v.flag),
                    )
                }
                val body = JSONObject()
                    .put("values", arr)
                    .put("pdfBase64", pdfBase64)
                    .put("urgent", urgent)
                api.post("/lab/bookings/$bookingId/report", body)
            }.onSuccess {
                _state.update { it.copy(message = "Draft lab report uploaded for patient verification.") }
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
            runCatching { api.getBytes("/lab/bookings/$bookingId/pdf").second }
                .onSuccess { bytes -> _state.update { it.copy(pdfLoading = false, pdfBytes = bytes) } }
                .onFailure { e -> _state.update { it.copy(pdfLoading = false, showPdfDialog = false, error = e.friendlyMessage()) } }
        }
    }

    fun closePdfDialog() = _state.update { it.copy(showPdfDialog = false, pdfBytes = null) }
    fun clearFeedback() = _state.update { it.copy(error = null, message = null) }
    fun reset() { _state.value = LabUiState() }

    private fun parseQueue(arr: JSONArray): List<LabQueueItem> = buildList {
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val testsArr = o.optJSONArray("includedTests") ?: JSONArray()
            val tests = buildList { for (j in 0 until testsArr.length()) add(testsArr.getString(j)) }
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
                LabQueueItem(
                    bookingId = o.getString("bookingId"),
                    packageId = o.getString("packageId"),
                    packageName = o.getString("packageName"),
                    patientName = o.getString("patientName"),
                    city = o.getString("city"),
                    dateLabel = o.getString("dateLabel"),
                    slotLabel = o.getString("slotLabel"),
                    status = o.getString("status"),
                    sampleBarcode = o.optString("sampleBarcode").takeIf { it.isNotBlank() && !o.isNull("sampleBarcode") },
                    assignedLabId = o.optString("assignedLabId").takeIf { it.isNotBlank() && !o.isNull("assignedLabId") },
                    includedTests = tests,
                    values = vals,
                    flaggedReason = o.optString("flaggedReason").takeIf { it.isNotBlank() && !o.isNull("flaggedReason") },
                    hasPdf = o.optBoolean("hasPdf", false),
                    isUrgent = o.optBoolean("isUrgent", false),
                    recollectionCount = o.optInt("recollectionCount", 0),
                ),
            )
        }
    }
}
