package com.example.m_nirog.navigation

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.m_nirog.core.NirogNotifications
import com.example.m_nirog.core.SessionStore
import com.example.m_nirog.ui.screens.AdminScreen
import com.example.m_nirog.ui.screens.DispatcherScreen
import com.example.m_nirog.ui.screens.DoctorReviewScreen
import com.example.m_nirog.ui.screens.DoctorScreen
import com.example.m_nirog.ui.screens.LabReportEditorScreen
import com.example.m_nirog.ui.screens.LabScreen
import com.example.m_nirog.ui.screens.LoginScreen
import com.example.m_nirog.ui.screens.PickerPickupDetailScreen
import com.example.m_nirog.ui.screens.PickerPickupsScreen
import com.example.m_nirog.ui.viewmodels.AdminViewModel
import com.example.m_nirog.ui.viewmodels.AuthViewModel
import com.example.m_nirog.ui.viewmodels.DispatcherViewModel
import com.example.m_nirog.ui.viewmodels.DoctorViewModel
import com.example.m_nirog.ui.viewmodels.LabViewModel
import com.example.m_nirog.ui.viewmodels.PickerViewModel

object StaffRoutes {
    const val LOGIN = "staff_login"
    const val PICKER_LIST = "picker_list"
    const val PICKER_DETAIL = "picker_detail/{pickupId}"
    const val DISPATCHER = "dispatcher_home"
    const val LAB = "lab_home"
    const val LAB_EDITOR = "lab_editor/{bookingId}"
    const val DOCTOR = "doctor_home"
    const val DOCTOR_REVIEW = "doctor_review/{bookingId}"
    const val ADMIN = "admin_home"

    fun pickerDetail(pickupId: String) = "picker_detail/$pickupId"
    fun labEditor(bookingId: String) = "lab_editor/$bookingId"
    fun doctorReview(bookingId: String) = "doctor_review/$bookingId"
}

fun homeRouteForStaffRole(role: String): String = when (role.uppercase()) {
    "PICKER" -> StaffRoutes.PICKER_LIST
    "DISPATCHER" -> StaffRoutes.DISPATCHER
    "LAB" -> StaffRoutes.LAB
    "DOCTOR" -> StaffRoutes.DOCTOR
    "ADMIN" -> StaffRoutes.ADMIN
    else -> StaffRoutes.LOGIN
}

@Composable
fun AppNav() {
    val context = LocalContext.current
    val nav = rememberNavController()
    val auth: AuthViewModel = viewModel()
    val authState by auth.state.collectAsState()
    val pickerVm: PickerViewModel = viewModel()
    val dispatcherVm: DispatcherViewModel = viewModel()
    val labVm: LabViewModel = viewModel()
    val doctorVm: DoctorViewModel = viewModel()
    val adminVm: AdminViewModel = viewModel()

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            NirogNotifications.syncTokenIfLoggedIn(context)
        }
    }

    LaunchedEffect(authState.loggedIn) {
        if (authState.loggedIn) {
            NirogNotifications.syncTokenIfLoggedIn(context)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
                PackageManager.PERMISSION_GRANTED
            ) {
                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    val start = remember {
        val a = auth.state.value
        if (!a.loggedIn) StaffRoutes.LOGIN else homeRouteForStaffRole(a.role)
    }

    val performSignOut: () -> Unit = {
        val accessToken = SessionStore(context).accessToken()
        NirogNotifications.clearTokenForAccessToken(accessToken)
        auth.logout()
        pickerVm.reset()
        dispatcherVm.reset()
        labVm.reset()
        doctorVm.reset()
        adminVm.reset()
        nav.navigate(StaffRoutes.LOGIN) {
            popUpTo(0) { inclusive = true }
        }
    }

    val isAdminViewingChild = authState.role.equals("ADMIN", ignoreCase = true)

    Scaffold(containerColor = MaterialTheme.colorScheme.background) { innerPadding ->
        NavHost(
            navController = nav,
            startDestination = start,
            modifier = Modifier.padding(innerPadding),
            enterTransition = {
                slideInHorizontally(tween(260, easing = FastOutSlowInEasing)) { it / 5 } + fadeIn(tween(220))
            },
            exitTransition = {
                slideOutHorizontally(tween(260, easing = FastOutSlowInEasing)) { -it / 6 } + fadeOut(tween(180))
            },
            popEnterTransition = {
                slideInHorizontally(tween(260, easing = FastOutSlowInEasing)) { -it / 6 } + fadeIn(tween(220))
            },
            popExitTransition = {
                slideOutHorizontally(tween(260, easing = FastOutSlowInEasing)) { it / 5 } + fadeOut(tween(180))
            },
        ) {
            composable(StaffRoutes.LOGIN) {
                LoginScreen(auth) {
                    val next = homeRouteForStaffRole(auth.state.value.role)
                    nav.navigate(next) { popUpTo(StaffRoutes.LOGIN) { inclusive = true } }
                }
            }
            composable(StaffRoutes.PICKER_LIST) {
                PickerPickupsScreen(
                    vm = pickerVm,
                    isStaffSession = !isAdminViewingChild,
                    onOpenPickup = { id -> nav.navigate(StaffRoutes.pickerDetail(id)) },
                    onBackToPatient = { nav.popBackStack() },
                    onSignOut = performSignOut,
                )
            }
            composable(
                route = StaffRoutes.PICKER_DETAIL,
                arguments = listOf(navArgument("pickupId") { type = NavType.StringType }),
            ) { entry ->
                val pickupId = entry.arguments?.getString("pickupId").orEmpty()
                PickerPickupDetailScreen(
                    pickupId = pickupId,
                    vm = pickerVm,
                    onBack = { nav.popBackStack() },
                )
            }
            composable(StaffRoutes.DISPATCHER) {
                DispatcherScreen(
                    vm = dispatcherVm,
                    onBack = if (isAdminViewingChild) ({ nav.popBackStack() }) else null,
                    onSignOut = performSignOut,
                )
            }
            composable(StaffRoutes.LAB) {
                LabScreen(
                    vm = labVm,
                    onOpenEditor = { bookingId -> nav.navigate(StaffRoutes.labEditor(bookingId)) },
                    onBack = if (isAdminViewingChild) ({ nav.popBackStack() }) else null,
                    onSignOut = performSignOut,
                )
            }
            composable(
                route = StaffRoutes.LAB_EDITOR,
                arguments = listOf(navArgument("bookingId") { type = NavType.StringType }),
            ) { entry ->
                val bookingId = entry.arguments?.getString("bookingId").orEmpty()
                LabReportEditorScreen(
                    bookingId = bookingId,
                    vm = labVm,
                    onBack = { nav.popBackStack() },
                )
            }
            composable(StaffRoutes.DOCTOR) {
                DoctorScreen(
                    vm = doctorVm,
                    onOpenReview = { bookingId -> nav.navigate(StaffRoutes.doctorReview(bookingId)) },
                    onBack = if (isAdminViewingChild) ({ nav.popBackStack() }) else null,
                    onSignOut = performSignOut,
                )
            }
            composable(
                route = StaffRoutes.DOCTOR_REVIEW,
                arguments = listOf(navArgument("bookingId") { type = NavType.StringType }),
            ) { entry ->
                val bookingId = entry.arguments?.getString("bookingId").orEmpty()
                DoctorReviewScreen(
                    bookingId = bookingId,
                    vm = doctorVm,
                    onBack = { nav.popBackStack() },
                )
            }
            composable(StaffRoutes.ADMIN) {
                AdminScreen(
                    vm = adminVm,
                    onOpenWorkspace = { role -> nav.navigate(homeRouteForStaffRole(role)) },
                    onSignOut = performSignOut,
                )
            }
        }
    }
}
