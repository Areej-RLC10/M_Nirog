package com.example.m_nirog.ui.viewmodels

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.m_nirog.core.ApiClient
import com.example.m_nirog.core.SessionStore
import com.example.m_nirog.data.friendlyMessage
import com.example.m_nirog.models.DispatcherBooking
import com.example.m_nirog.models.DispatcherOverview
import com.example.m_nirog.models.PickerSummary
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

data class DispatcherUiState(
    val overview: DispatcherOverview = DispatcherOverview(),
    val selectedCity: String = "",
    val lockedCity: String = "",
    val busy: Boolean = false,
    val photoLoading: Boolean = false,
    val photoBytes: ByteArray? = null,
    val showPhotoDialog: Boolean = false,
    val error: String? = null,
    val message: String? = null,
)

class DispatcherViewModel(app: Application) : AndroidViewModel(app) {
    private val store = SessionStore(app)
    private val api = ApiClient(store)

    private val _state = MutableStateFlow(
        DispatcherUiState(
            lockedCity = if (store.role() == "ADMIN") "" else store.city(),
            selectedCity = if (store.role() == "ADMIN") "" else store.city(),
        ),
    )
    val state: StateFlow<DispatcherUiState> = _state.asStateFlow()

    fun setCityFilter(city: String) {
        if (_state.value.lockedCity.isNotBlank()) return
        _state.update { it.copy(selectedCity = city) }
        load()
    }

    fun load(silent: Boolean = false) {
        viewModelScope.launch {
            if (!silent) _state.update { it.copy(busy = true, error = null) }
            runCatching {
                val city = _state.value.selectedCity
                val query = if (city.isBlank()) "" else "?city=$city"
                parseOverview(JSONObject(api.get("/dispatcher/overview$query")))
            }.onSuccess { ov ->
                _state.update { it.copy(overview = ov, busy = if (silent) it.busy else false) }
            }.onFailure { e ->
                if (!silent) _state.update { it.copy(busy = false, error = e.friendlyMessage()) }
            }
        }
    }

    fun assignPicker(bookingId: String, pickerId: String, reason: String?) {
        viewModelScope.launch {
            _state.update { it.copy(busy = true, error = null, message = null) }
            runCatching {
                val body = JSONObject().put("pickerId", pickerId)
                if (!reason.isNullOrBlank()) body.put("reason", reason.trim())
                api.post("/dispatcher/bookings/$bookingId/assign", body)
            }.onSuccess {
                _state.update { it.copy(message = "Picker assigned successfully.") }
                load()
            }.onFailure { e ->
                _state.update { it.copy(busy = false, error = e.friendlyMessage()) }
            }
        }
    }

    fun approveNoShowRecollect(bookingId: String, reason: String) {
        viewModelScope.launch {
            _state.update { it.copy(busy = true, error = null, message = null) }
            runCatching {
                api.post(
                    "/dispatcher/bookings/$bookingId/no-show/recollect",
                    JSONObject().put("reason", reason.trim()),
                )
            }.onSuccess {
                _state.update { it.copy(message = "Recollection approved and patient notified.") }
                load()
            }.onFailure { e ->
                _state.update { it.copy(busy = false, error = e.friendlyMessage()) }
            }
        }
    }

    fun openNoShowPhoto(pickupId: String) {
        viewModelScope.launch {
            _state.update { it.copy(showPhotoDialog = true, photoLoading = true, photoBytes = null, error = null) }
            runCatching {
                api.getBytes("/dispatcher/pickups/$pickupId/photo").second
            }.onSuccess { bytes ->
                _state.update { it.copy(photoLoading = false, photoBytes = bytes) }
            }.onFailure { e ->
                _state.update { it.copy(photoLoading = false, showPhotoDialog = false, error = e.friendlyMessage()) }
            }
        }
    }

    fun closePhotoDialog() = _state.update { it.copy(showPhotoDialog = false, photoBytes = null) }
    fun clearFeedback() = _state.update { it.copy(error = null, message = null) }
    fun reset() { _state.value = DispatcherUiState() }

    private fun parseOverview(obj: JSONObject): DispatcherOverview {
        return DispatcherOverview(
            unassignedBookings = parseBookingList(obj.optJSONArray("unassignedBookings") ?: JSONArray()),
            activePickups = parseBookingList(obj.optJSONArray("activePickups") ?: JSONArray()),
            noShowQueue = parseBookingList(obj.optJSONArray("noShowQueue") ?: JSONArray()),
            pickers = parsePickerList(obj.optJSONArray("pickers") ?: JSONArray()),
        )
    }

    private fun parseBookingList(arr: JSONArray): List<DispatcherBooking> = buildList {
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            add(
                DispatcherBooking(
                    bookingId = o.getString("bookingId"),
                    pickupId = o.optString("pickupId").takeIf { it.isNotBlank() && !o.isNull("pickupId") },
                    patientName = o.getString("patientName"),
                    patientPhone = o.getString("patientPhone"),
                    packageName = o.getString("packageName"),
                    city = o.getString("city"),
                    dateLabel = o.getString("dateLabel"),
                    slotLabel = o.getString("slotLabel"),
                    addressLine = o.getString("addressLine"),
                    status = o.getString("status"),
                    pickupStatus = o.optString("pickupStatus").takeIf { it.isNotBlank() && !o.isNull("pickupStatus") },
                    pickerId = o.optString("pickerId").takeIf { it.isNotBlank() && !o.isNull("pickerId") },
                    pickerName = o.optString("pickerName").takeIf { it.isNotBlank() && !o.isNull("pickerName") },
                    pickerPhone = o.optString("pickerPhone").takeIf { it.isNotBlank() && !o.isNull("pickerPhone") },
                    arrivedAtMs = if (o.isNull("arrivedAtMs")) null else o.optLong("arrivedAtMs"),
                    hasPhotoProof = o.optBoolean("hasPhotoProof", false),
                    recollectionReason = o.optString("recollectionReason").takeIf { it.isNotBlank() && !o.isNull("recollectionReason") },
                    recollectionCount = o.optInt("recollectionCount", 0),
                ),
            )
        }
    }

    private fun parsePickerList(arr: JSONArray): List<PickerSummary> = buildList {
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            add(
                PickerSummary(
                    id = o.getString("id"),
                    fullName = o.getString("fullName"),
                    phone = o.getString("phone"),
                    city = o.getString("city"),
                    activePickups = o.optInt("activePickups", 0),
                ),
            )
        }
    }
}
