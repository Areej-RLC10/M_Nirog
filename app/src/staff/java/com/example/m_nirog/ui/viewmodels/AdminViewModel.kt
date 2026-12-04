package com.example.m_nirog.ui.viewmodels

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.m_nirog.core.ApiClient
import com.example.m_nirog.core.SessionStore
import com.example.m_nirog.data.friendlyMessage
import com.example.m_nirog.models.AdminAuditLogItem
import com.example.m_nirog.models.AdminBookingItem
import com.example.m_nirog.models.AdminRefundItem
import com.example.m_nirog.models.AdminSlotItem
import com.example.m_nirog.models.AdminUserItem
import com.example.m_nirog.models.PickerSummary
import com.example.m_nirog.models.StaffLabValue
import com.example.m_nirog.models.StaffReportPreview
import com.example.m_nirog.models.StaffSessionInfo
import java.net.URLEncoder
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

data class AdminPackageItem(
    val id: String,
    val name: String,
    val priceNpr: Int,
    val fastingHours: Int,
    val description: String,
    val includedTests: List<String>,
    val isActive: Boolean = true,
)

data class AdminUiState(
    val session: StaffSessionInfo = StaffSessionInfo(),
    val users: List<AdminUserItem> = emptyList(),
    val bookings: List<AdminBookingItem> = emptyList(),
    val refunds: List<AdminRefundItem> = emptyList(),
    val packages: List<AdminPackageItem> = emptyList(),
    val slots: List<AdminSlotItem> = emptyList(),
    val auditLogs: List<AdminAuditLogItem> = emptyList(),
    val activePickers: List<PickerSummary> = emptyList(),
    val reportPreview: StaffReportPreview? = null,
    val lastReportReason: String = "",
    val pdfBytes: ByteArray? = null,
    val pdfLoading: Boolean = false,
    val showPdfDialog: Boolean = false,
    val busy: Boolean = false,
    val error: String? = null,
    val message: String? = null,
)

class AdminViewModel(app: Application) : AndroidViewModel(app) {
    private val store = SessionStore(app)
    private val api = ApiClient(store)

    private val _state = MutableStateFlow(AdminUiState())
    val state: StateFlow<AdminUiState> = _state.asStateFlow()

    fun loadAll(silent: Boolean = false) {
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
                val users = parseUsers(JSONArray(api.get("/admin/users")))
                val bookings = parseBookings(JSONArray(api.get("/admin/bookings")))
                val refunds = parseRefunds(JSONArray(api.get("/admin/refunds")))
                val packages = parsePackages(JSONArray(api.get("/admin/packages")))
                val slots = parseSlots(JSONArray(api.get("/admin/slots")))
                val logs = parseAuditLogs(JSONArray(api.get("/admin/audit-logs")))
                val dispatchObj = JSONObject(api.get("/dispatcher/overview"))
                val pickers = parsePickers(dispatchObj.optJSONArray("pickers") ?: JSONArray())
                Triple(session, users, Triple(bookings, refunds, Triple(packages, slots, logs to pickers)))
            }.onSuccess { (session, users, rest) ->
                val (bookings, refunds, catalog) = rest
                val (packages, slots, logAndPickers) = catalog
                _state.update {
                    it.copy(
                        session = session,
                        users = users,
                        bookings = bookings,
                        refunds = refunds,
                        packages = packages,
                        slots = slots,
                        auditLogs = logAndPickers.first,
                        activePickers = logAndPickers.second,
                        busy = if (silent) it.busy else false,
                    )
                }
            }.onFailure { e ->
                if (!silent) _state.update { it.copy(busy = false, error = e.friendlyMessage()) }
            }
        }
    }

    fun createStaff(phone: String, fullName: String, role: String, city: String, nmcNumber: String) {
        viewModelScope.launch {
            _state.update { it.copy(busy = true, error = null, message = null) }
            runCatching {
                val body = JSONObject()
                    .put("phone", phone.trim())
                    .put("fullName", fullName.trim())
                    .put("role", role.trim())
                    .put("city", city.trim())
                    .put("nmcNumber", nmcNumber.trim())
                api.post("/admin/users", body)
            }.onSuccess {
                _state.update { it.copy(message = "Staff account created.") }
                loadAll()
            }.onFailure { e ->
                _state.update { it.copy(busy = false, error = e.friendlyMessage()) }
            }
        }
    }

    fun editStaff(userId: String, fullName: String, role: String, city: String, nmcNumber: String) {
        viewModelScope.launch {
            _state.update { it.copy(busy = true, error = null, message = null) }
            runCatching {
                val body = JSONObject()
                    .put("fullName", fullName.trim())
                    .put("role", role.trim())
                    .put("city", city.trim())
                    .put("nmcNumber", nmcNumber.trim())
                api.put("/admin/users/$userId", body)
            }.onSuccess {
                _state.update { it.copy(message = "Staff profile updated.") }
                loadAll()
            }.onFailure { e ->
                _state.update { it.copy(busy = false, error = e.friendlyMessage()) }
            }
        }
    }

    fun toggleUserActive(userId: String, nextActive: Boolean, reason: String) {
        viewModelScope.launch {
            _state.update { it.copy(busy = true, error = null, message = null) }
            runCatching {
                api.post(
                    "/admin/users/$userId/status",
                    JSONObject().put("active", nextActive).put("reason", reason.trim()),
                )
            }.onSuccess {
                _state.update { it.copy(message = if (nextActive) "User reactivated." else "User deactivated.") }
                loadAll()
            }.onFailure { e ->
                _state.update { it.copy(busy = false, error = e.friendlyMessage()) }
            }
        }
    }

    fun openAuditedReport(bookingId: String, reason: String) {
        viewModelScope.launch {
            _state.update { it.copy(busy = true, error = null, message = null) }
            runCatching {
                val q = URLEncoder.encode(reason.trim(), "UTF-8")
                val o = JSONObject(api.get("/admin/bookings/$bookingId/report?reason=$q"))
                val valsArr = o.optJSONArray("values") ?: JSONArray()
                val vals = buildList {
                    for (i in 0 until valsArr.length()) {
                        val v = valsArr.getJSONObject(i)
                        add(
                            StaffLabValue(
                                id = v.optString("id"),
                                name = v.getString("name"),
                                value = v.getString("value"),
                                unit = v.optString("unit"),
                                referenceLow = v.optString("referenceLow"),
                                referenceHigh = v.optString("referenceHigh"),
                                flag = v.optString("flag", "NORMAL"),
                            ),
                        )
                    }
                }
                StaffReportPreview(
                    bookingId = o.getString("bookingId"),
                    packageName = o.getString("packageName"),
                    dateLabel = o.getString("dateLabel"),
                    values = vals,
                    doctorName = o.optString("doctorName").takeIf { it.isNotBlank() && !o.isNull("doctorName") },
                    doctorNmcNumber = o.optString("doctorNmcNumber").takeIf { it.isNotBlank() && !o.isNull("doctorNmcNumber") },
                    doctorNote = o.optString("doctorNote").takeIf { it.isNotBlank() && !o.isNull("doctorNote") },
                    isUrgent = o.optBoolean("isUrgent", false),
                    hasPdf = o.optBoolean("hasPdf", false),
                )
            }.onSuccess { preview ->
                _state.update { it.copy(reportPreview = preview, lastReportReason = reason.trim(), busy = false) }
            }.onFailure { e ->
                _state.update { it.copy(busy = false, error = e.friendlyMessage()) }
            }
        }
    }

    fun openAuditedPdf(bookingId: String, reason: String) {
        viewModelScope.launch {
            _state.update { it.copy(showPdfDialog = true, pdfLoading = true, pdfBytes = null, error = null) }
            runCatching {
                val q = URLEncoder.encode(reason.trim(), "UTF-8")
                api.getBytes("/admin/bookings/$bookingId/pdf?reason=$q").second
            }.onSuccess { bytes ->
                _state.update { it.copy(pdfLoading = false, pdfBytes = bytes) }
            }.onFailure { e ->
                _state.update { it.copy(pdfLoading = false, showPdfDialog = false, error = e.friendlyMessage()) }
            }
        }
    }

    fun overrideReassign(bookingId: String, pickerId: String, reason: String) {
        viewModelScope.launch {
            _state.update { it.copy(busy = true, error = null, message = null) }
            runCatching {
                api.post(
                    "/admin/bookings/$bookingId/override/reassign",
                    JSONObject().put("pickerId", pickerId).put("reason", reason.trim()),
                )
            }.onSuccess {
                _state.update { it.copy(message = "Override reassignment saved.") }
                loadAll()
            }.onFailure { e ->
                _state.update { it.copy(busy = false, error = e.friendlyMessage()) }
            }
        }
    }

    fun overrideRecollection(bookingId: String, reason: String) {
        viewModelScope.launch {
            _state.update { it.copy(busy = true, error = null, message = null) }
            runCatching {
                api.post("/admin/bookings/$bookingId/override/recollection", JSONObject().put("reason", reason.trim()))
            }.onSuccess {
                _state.update { it.copy(message = "Override recollection issued.") }
                loadAll()
            }.onFailure { e ->
                _state.update { it.copy(busy = false, error = e.friendlyMessage()) }
            }
        }
    }

    fun overrideRefund(bookingId: String, reason: String) {
        viewModelScope.launch {
            _state.update { it.copy(busy = true, error = null, message = null) }
            runCatching {
                api.post("/admin/bookings/$bookingId/override/refund", JSONObject().put("reason", reason.trim()))
            }.onSuccess {
                _state.update { it.copy(message = "Booking cancelled & refund requested.") }
                loadAll()
            }.onFailure { e ->
                _state.update { it.copy(busy = false, error = e.friendlyMessage()) }
            }
        }
    }

    fun settleRefund(paymentId: String, reason: String) {
        viewModelScope.launch {
            _state.update { it.copy(busy = true, error = null, message = null) }
            runCatching {
                api.post("/admin/payments/$paymentId/refund", JSONObject().put("reason", reason.trim()))
            }.onSuccess {
                _state.update { it.copy(message = "Refund marked settled.") }
                loadAll()
            }.onFailure { e ->
                _state.update { it.copy(busy = false, error = e.friendlyMessage()) }
            }
        }
    }

    fun savePackage(
        id: String,
        isNew: Boolean,
        name: String,
        priceNpr: Int,
        fastingHours: Int,
        description: String,
        testsRaw: String,
        isActive: Boolean = true,
    ) {
        viewModelScope.launch {
            _state.update { it.copy(busy = true, error = null, message = null) }
            runCatching {
                val tests = testsRaw.split(",", "|").map { it.trim() }.filter { it.isNotBlank() }
                val arr = JSONArray(tests)
                val body = JSONObject()
                    .put("name", name.trim())
                    .put("priceNpr", priceNpr)
                    .put("fastingHours", fastingHours)
                    .put("description", description.trim())
                    .put("includedTests", arr)
                    .put("isActive", isActive)
                if (isNew) {
                    body.put("id", id.trim())
                    api.post("/admin/packages", body)
                } else {
                    api.put("/admin/packages/$id", body)
                }
            }.onSuccess {
                _state.update { it.copy(message = if (isNew) "Package created." else "Package updated.") }
                loadAll()
            }.onFailure { e ->
                _state.update { it.copy(busy = false, error = e.friendlyMessage()) }
            }
        }
    }

    fun togglePackageActive(packageId: String, nextActive: Boolean) {
        viewModelScope.launch {
            _state.update { it.copy(busy = true, error = null, message = null) }
            runCatching {
                api.post("/admin/packages/$packageId/status", JSONObject().put("active", nextActive))
            }.onSuccess {
                _state.update { it.copy(message = if (nextActive) "Package activated for patients." else "Package hidden from patients.") }
                loadAll()
            }.onFailure { e ->
                _state.update { it.copy(busy = false, error = e.friendlyMessage()) }
            }
        }
    }

    fun updateSlotCapacity(slotId: String, capacity: Int) {
        viewModelScope.launch {
            _state.update { it.copy(busy = true, error = null, message = null) }
            runCatching {
                api.put("/admin/slots/$slotId", JSONObject().put("capacity", capacity))
            }.onSuccess {
                _state.update { it.copy(message = "Slot capacity updated.") }
                loadAll()
            }.onFailure { e ->
                _state.update { it.copy(busy = false, error = e.friendlyMessage()) }
            }
        }
    }

    fun closeDaySlots(dateIso: String, city: String, reason: String) {
        viewModelScope.launch {
            _state.update { it.copy(busy = true, error = null, message = null) }
            runCatching {
                val body = JSONObject()
                    .put("dateIso", dateIso.trim())
                    .put("city", city.trim())
                    .put("reason", reason.trim())
                JSONObject(api.post("/admin/slots/close-day", body))
            }.onSuccess { res ->
                val count = res.optInt("updated", 0)
                _state.update { it.copy(message = "Closed $count slots for ${res.optString("dateIso", dateIso)}.") }
                loadAll()
            }.onFailure { e ->
                _state.update { it.copy(busy = false, error = e.friendlyMessage()) }
            }
        }
    }

    fun generateSlots(startDateIso: String, days: Int, capacity: Int, city: String) {
        viewModelScope.launch {
            _state.update { it.copy(busy = true, error = null, message = null) }
            runCatching {
                val body = JSONObject()
                    .put("startDateIso", startDateIso.trim())
                    .put("days", days)
                    .put("capacity", capacity)
                    .put("city", city.trim())
                JSONObject(api.post("/admin/slots/generate", body))
            }.onSuccess { res ->
                val created = res.optInt("created", 0)
                _state.update { it.copy(message = "Generated $created new slots starting ${res.optString("startDateIso", startDateIso)}.") }
                loadAll()
            }.onFailure { e ->
                _state.update { it.copy(busy = false, error = e.friendlyMessage()) }
            }
        }
    }

    fun closeReportPreview() = _state.update { it.copy(reportPreview = null) }
    fun closePdfDialog() = _state.update { it.copy(showPdfDialog = false, pdfBytes = null) }
    fun clearFeedback() = _state.update { it.copy(error = null, message = null) }
    fun reset() { _state.value = AdminUiState() }

    private fun parseUsers(arr: JSONArray): List<AdminUserItem> = buildList {
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            add(
                AdminUserItem(
                    id = o.getString("id"),
                    phone = o.getString("phone"),
                    fullName = o.optString("fullName"),
                    role = o.getString("role"),
                    city = o.optString("city"),
                    nmcNumber = o.optString("nmcNumber"),
                    isActive = o.optBoolean("isActive", true),
                    isOwner = o.optBoolean("isOwner", false),
                    createdAtMs = o.optLong("createdAtMs", 0L),
                ),
            )
        }
    }

    private fun parseBookings(arr: JSONArray): List<AdminBookingItem> = buildList {
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            add(
                AdminBookingItem(
                    id = o.getString("id"),
                    patientName = o.getString("patientName"),
                    patientPhone = o.getString("patientPhone"),
                    packageName = o.getString("packageName"),
                    city = o.getString("city"),
                    dateLabel = o.getString("dateLabel"),
                    slotLabel = o.getString("slotLabel"),
                    addressLine = o.getString("addressLine"),
                    totalNpr = o.getInt("totalNpr"),
                    status = o.getString("status"),
                    pickerName = o.optString("pickerName").takeIf { it.isNotBlank() && !o.isNull("pickerName") },
                    paymentStatus = o.optString("paymentStatus").takeIf { it.isNotBlank() && !o.isNull("paymentStatus") },
                    paymentProvider = o.optString("paymentProvider").takeIf { it.isNotBlank() && !o.isNull("paymentProvider") },
                    recollectionCount = o.optInt("recollectionCount", 0),
                    updatedAtMs = o.optLong("updatedAtMs", 0L),
                ),
            )
        }
    }

    private fun parseRefunds(arr: JSONArray): List<AdminRefundItem> = buildList {
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            add(
                AdminRefundItem(
                    paymentId = o.getString("paymentId"),
                    bookingId = o.getString("bookingId"),
                    patientName = o.getString("patientName"),
                    patientPhone = o.getString("patientPhone"),
                    packageName = o.getString("packageName"),
                    amountPaisa = o.getInt("amountPaisa"),
                    provider = o.getString("provider"),
                    pidx = o.optString("pidx").takeIf { it.isNotBlank() && !o.isNull("pidx") },
                    paymentStatus = o.getString("paymentStatus"),
                    bookingStatus = o.getString("bookingStatus"),
                    refundReason = o.optString("refundReason").takeIf { it.isNotBlank() && !o.isNull("refundReason") },
                    refundedAtMs = if (o.isNull("refundedAtMs")) null else o.optLong("refundedAtMs"),
                    createdAtMs = o.optLong("createdAtMs", 0L),
                ),
            )
        }
    }

    private fun parsePackages(arr: JSONArray): List<AdminPackageItem> = buildList {
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val t = o.optJSONArray("includedTests") ?: JSONArray()
            val tests = buildList { for (j in 0 until t.length()) add(t.getString(j)) }
            add(
                AdminPackageItem(
                    id = o.getString("id"),
                    name = o.getString("name"),
                    priceNpr = o.getInt("priceNpr"),
                    fastingHours = o.getInt("fastingHours"),
                    description = o.optString("description"),
                    includedTests = tests,
                    isActive = o.optBoolean("isActive", true),
                ),
            )
        }
    }

    private fun parseSlots(arr: JSONArray): List<AdminSlotItem> = buildList {
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            add(
                AdminSlotItem(
                    id = o.getString("id"),
                    city = o.getString("city"),
                    dateIso = o.getString("dateIso"),
                    label = o.getString("label"),
                    capacity = o.getInt("capacity"),
                    bookedCount = o.getInt("bookedCount"),
                    remaining = o.getInt("remaining"),
                ),
            )
        }
    }

    private fun parseAuditLogs(arr: JSONArray): List<AdminAuditLogItem> = buildList {
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            add(
                AdminAuditLogItem(
                    id = o.getString("id"),
                    actorUserId = o.optString("actorUserId").takeIf { it.isNotBlank() && !o.isNull("actorUserId") },
                    actorName = o.optString("actorName").takeIf { it.isNotBlank() && !o.isNull("actorName") },
                    actorRole = o.getString("actorRole"),
                    action = o.getString("action"),
                    targetType = o.getString("targetType"),
                    targetId = o.getString("targetId"),
                    reason = o.optString("reason"),
                    createdAtMs = o.optLong("createdAtMs", 0L),
                ),
            )
        }
    }

    private fun parsePickers(arr: JSONArray): List<PickerSummary> = buildList {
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
