package com.example.m_nirog.navigation

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.m_nirog.R
import com.example.m_nirog.core.NirogNotifications
import com.example.m_nirog.core.SessionStore
import com.example.m_nirog.core.SupportHelper
import com.example.m_nirog.data.RemoteBookingRepository
import com.example.m_nirog.ui.components.NirogIcons
import com.example.m_nirog.ui.design.NirogTokens
import com.example.m_nirog.ui.screens.*
import com.example.m_nirog.ui.viewmodels.*

object Routes {
    const val ONBOARDING = "onboarding"
    const val LOGIN = "login"
    const val CONSENT = "consent"
    const val PACKAGES = "packages"
    const val SLOT = "slot"
    const val SUMMARY = "summary"
    const val STATUS = "status"

    const val VERIFYING_PAYMENT = "verifying_payment"
    const val PAYMENT_SUCCESS = "payment_success"
    const val VERIFY_SUCCESS = "verify_success"
    const val PAYMENT_FAILED = "payment_failed"
    const val MY_BOOKINGS = "my_bookings"
    const val ALERTS = "alerts"
    const val PROFILE = "profile"
    const val HEALTH_RECORDS = "health_records"
    const val ADD_RECORD = "add_record"
    const val NEW_SAMPLE_NEEDED = "new_sample_needed"
    const val PICKUP_MISSED = "pickup_missed"

    const val VERIFY_RESULTS = "verify_results/{bookingId}"
    const val REPORT_DETAIL = "report_detail/{bookingId}"
    const val URGENT_RESULT = "urgent_result/{bookingId}"

    fun verifyResults(bookingId: String) = "verify_results/$bookingId"
    fun reportDetail(bookingId: String) = "report_detail/$bookingId"
    fun urgentResult(bookingId: String) = "urgent_result/$bookingId"
}

@Composable
fun AppNav() {
    val context = LocalContext.current
    val nav = rememberNavController()
    val bookingRepo = remember(context) { RemoteBookingRepository(SessionStore(context)) }
    val auth: AuthViewModel = viewModel()
    val authState by auth.state.collectAsState()
    val booking: BookingViewModel = viewModel { BookingViewModel(bookingRepo) }
    val bookingState by booking.state.collectAsState()
    val bookingsVm: BookingsViewModel = viewModel { BookingsViewModel(bookingRepo) }
    val bookingsListState by bookingsVm.state.collectAsState()
    val reportVm: ReportViewModel = viewModel()
    val profileVm: ProfileViewModel = viewModel()
    val profileState by profileVm.state.collectAsState()
    val pendingDeepLink by NirogNotifications.pendingDeepLink.collectAsState()

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            NirogNotifications.syncTokenIfLoggedIn(context)
        }
    }

    LaunchedEffect(
        authState.loggedIn,
        bookingState.booking?.id,
        bookingState.booking?.status,
        bookingState.booking?.slotLabel,
        bookingsListState.items,
    ) {
        if (authState.loggedIn) {
            profileVm.loadNotifications()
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
        val seenOnboarding = SessionStore(context).hasSeenOnboarding()
        when {
            !a.loggedIn && !seenOnboarding -> Routes.ONBOARDING
            !a.loggedIn || a.role != "PATIENT" -> Routes.LOGIN
            !a.consented -> Routes.CONSENT
            else -> Routes.PACKAGES
        }
    }

    val performSignOut: () -> Unit = {
        val accessToken = SessionStore(context).accessToken()
        NirogNotifications.clearTokenForAccessToken(accessToken)
        auth.logout()
        booking.reset()
        bookingsVm.reset()
        profileVm.reset()
        bookingRepo.clearCache()
        nav.navigate(Routes.LOGIN) {
            popUpTo(0) { inclusive = true }
        }
    }

    val routeAlert: (String?, String?, String?) -> Unit = { bookingId, category, title ->
        val bId = bookingId?.takeIf { it.isNotBlank() }
        if (bId != null) {
            booking.openBooking(bId)
            val t = title.orEmpty()
            when {
                category == "URGENT_RESULT" -> nav.navigate(Routes.urgentResult(bId))
                category == "NO_SHOW" -> nav.navigate(Routes.PICKUP_MISSED)
                category == "RECOLLECTION" -> nav.navigate(Routes.NEW_SAMPLE_NEEDED)
                category == "REPORT" && t.contains("verify", ignoreCase = true) ->
                    nav.navigate(Routes.verifyResults(bId))
                category == "REPORT" && (
                    t.contains("ready", ignoreCase = true) ||
                        t.contains("complete", ignoreCase = true) ||
                        t.contains("doctor", ignoreCase = true)
                    ) -> nav.navigate(Routes.reportDetail(bId))
                else -> nav.navigate(Routes.STATUS) { launchSingleTop = true }
            }
        }
    }

    val backStack by nav.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route
    val showBottomBar = currentRoute in setOf(
        Routes.PACKAGES,
        Routes.MY_BOOKINGS,
        Routes.ALERTS,
        Routes.PROFILE,
    )

    LaunchedEffect(pendingDeepLink, authState.loggedIn, currentRoute) {
        val link = pendingDeepLink ?: return@LaunchedEffect
        if (!authState.loggedIn || currentRoute == null || currentRoute == Routes.LOGIN || currentRoute == Routes.CONSENT) {
            return@LaunchedEffect
        }
        NirogNotifications.consumeDeepLink()
        link.notificationId?.let { profileVm.markNotificationRead(it) }
        routeAlert(link.bookingId, link.category, null)
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            if (showBottomBar) {
                NirogBottomBar(
                    currentRoute = currentRoute,
                    unreadAlerts = profileState.unreadNotificationsCount,
                    onSelect = { target ->
                        nav.navigate(target) {
                            popUpTo(Routes.PACKAGES) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                )
            }
        },
    ) { innerPadding ->
        val tabRoutes = remember {
            setOf(Routes.PACKAGES, Routes.MY_BOOKINGS, Routes.ALERTS, Routes.PROFILE)
        }
        NavHost(
            navController = nav,
            startDestination = start,
            modifier = Modifier.padding(innerPadding),
            enterTransition = {
                val fromTab = initialState.destination.route in tabRoutes
                val toTab = targetState.destination.route in tabRoutes
                if (fromTab && toTab) {
                    fadeIn(tween(180))
                } else {
                    slideInHorizontally(tween(260, easing = FastOutSlowInEasing)) { it / 5 } + fadeIn(tween(220))
                }
            },
            exitTransition = {
                val fromTab = initialState.destination.route in tabRoutes
                val toTab = targetState.destination.route in tabRoutes
                if (fromTab && toTab) {
                    fadeOut(tween(140))
                } else {
                    slideOutHorizontally(tween(260, easing = FastOutSlowInEasing)) { -it / 6 } + fadeOut(tween(180))
                }
            },
            popEnterTransition = {
                val fromTab = initialState.destination.route in tabRoutes
                val toTab = targetState.destination.route in tabRoutes
                if (fromTab && toTab) {
                    fadeIn(tween(180))
                } else {
                    slideInHorizontally(tween(260, easing = FastOutSlowInEasing)) { -it / 6 } + fadeIn(tween(220))
                }
            },
            popExitTransition = {
                val fromTab = initialState.destination.route in tabRoutes
                val toTab = targetState.destination.route in tabRoutes
                if (fromTab && toTab) {
                    fadeOut(tween(140))
                } else {
                    slideOutHorizontally(tween(260, easing = FastOutSlowInEasing)) { it / 5 } + fadeOut(tween(180))
                }
            },
        ) {
            composable(Routes.ONBOARDING) {
                OnboardingScreen(
                    onFinished = {
                        nav.navigate(Routes.LOGIN) {
                            popUpTo(Routes.ONBOARDING) { inclusive = true }
                        }
                    },
                )
            }
            composable(Routes.LOGIN) {
                LoginScreen(auth) {
                    val a = auth.state.value
                    val next = if (a.consented) Routes.PACKAGES else Routes.CONSENT
                    nav.navigate(next) { popUpTo(Routes.LOGIN) { inclusive = true } }
                }
            }
            composable(Routes.CONSENT) {
                ConsentScreen(auth) {
                    nav.navigate(Routes.PACKAGES) { popUpTo(Routes.CONSENT) { inclusive = true } }
                }
            }
            composable(Routes.PACKAGES) {
                PackagesScreen(booking) { nav.navigate(Routes.SLOT) }
            }
            composable(Routes.SLOT) {
                SlotAddressScreen(booking, profileVm, onBack = { nav.popBackStack() }) {
                    nav.navigate(Routes.SUMMARY)
                }
            }
            composable(Routes.SUMMARY) {
                OrderSummaryScreen(
                    vm = booking,
                    onBack = { nav.popBackStack() },
                    onVerifyingPayment = { nav.navigate(Routes.VERIFYING_PAYMENT) },
                ) {
                    nav.navigate(Routes.PAYMENT_SUCCESS) { popUpTo(Routes.PACKAGES) }
                }
            }
            composable(Routes.STATUS) {
                StatusScreen(
                    vm = booking,
                    onBack = { nav.popBackStack() },
                    onVerifyingPayment = { nav.navigate(Routes.VERIFYING_PAYMENT) },
                    onVerifyResults = { id ->
                        nav.navigate(Routes.verifyResults(id.ifBlank { "demo-1" }))
                    },
                    onViewReport = { id ->
                        nav.navigate(Routes.reportDetail(id.ifBlank { "demo-1" }))
                    },
                    onNewSampleNeeded = {
                        nav.navigate(Routes.NEW_SAMPLE_NEEDED)
                    },
                    onUrgentResult = { id ->
                        nav.navigate(Routes.urgentResult(id.ifBlank { "demo-1" }))
                    },
                    onBookAgain = {
                        nav.navigate(Routes.PACKAGES) { popUpTo(Routes.PACKAGES) { inclusive = true } }
                    },
                )
            }
            composable(Routes.VERIFYING_PAYMENT) {
                VerifyingPaymentScreen(
                    vm = booking,
                    onRefresh = { booking.refreshOrVerifyKhalti() },
                    onPaid = { nav.navigate(Routes.PAYMENT_SUCCESS) { popUpTo(Routes.PACKAGES) } },
                    onPaymentFailed = { nav.navigate(Routes.PAYMENT_FAILED) },
                )
            }
            composable(Routes.PAYMENT_SUCCESS) {
                com.example.m_nirog.ui.components.PeakSuccessScreen(
                    title = stringResource(R.string.payment_confirmed_title),
                    subtitle = stringResource(R.string.payment_confirmed_subtitle),
                    primaryLabel = stringResource(R.string.track_pickup_status),
                    onPrimary = { nav.navigate(Routes.STATUS) { popUpTo(Routes.PACKAGES) } },
                )
            }
            composable(Routes.PAYMENT_FAILED) {
                PaymentFailedScreen(
                    vm = booking,
                    onTryAgain = { booking.consumePaymentFailed(); nav.popBackStack() },
                    onChooseAnotherSlot = {
                        nav.navigate(Routes.SLOT) { popUpTo(Routes.PACKAGES) }
                    },
                )
            }
            composable(Routes.MY_BOOKINGS) {
                MyBookingsScreen(
                    vm = bookingsVm,
                    profileVm = profileVm,
                    onBookCheckup = { nav.navigate(Routes.PACKAGES) },
                    onOpenBooking = { id ->
                        booking.openBooking(id)
                        nav.navigate(Routes.STATUS)
                    },
                    onAddRecord = { nav.navigate(Routes.ADD_RECORD) },
                )
            }
            composable(Routes.ALERTS) {
                AlertsScreen(
                    vm = profileVm,
                    onOpenNotification = { item ->
                        routeAlert(item.bookingId, item.category, item.title)
                    },
                )
            }
            composable(Routes.PROFILE) {
                ProfileScreen(
                    vm = profileVm,
                    onSignOut = performSignOut,
                )
            }
            composable(Routes.HEALTH_RECORDS) {
                HealthRecordsScreen(
                    vm = profileVm,
                    onBack = { nav.popBackStack() },
                    onOpenRecord = { },
                    onAddRecord = { nav.navigate(Routes.ADD_RECORD) },
                )
            }
            composable(Routes.ADD_RECORD) {
                AddRecordScreen(
                    vm = profileVm,
                    onBack = { nav.popBackStack() },
                    onScanWithCamera = { },
                    onChooseFile = { },
                )
            }
            composable(Routes.NEW_SAMPLE_NEEDED) {
                NewSampleNeededScreen(
                    labReason = bookingState.booking?.recollectionReason ?: "Sample unusable",
                    onBack = { nav.popBackStack() },
                    onViewBooking = {
                        if (!nav.popBackStack(Routes.STATUS, inclusive = false)) {
                            nav.navigate(Routes.STATUS)
                        }
                    },
                )
            }
            composable(Routes.PICKUP_MISSED) {
                PickupMissedScreen(
                    onBack = { nav.popBackStack() },
                    onBookAgain = {
                        nav.navigate(Routes.PACKAGES) { popUpTo(Routes.PACKAGES) { inclusive = true } }
                    },
                    onContactSupport = { SupportHelper.contactSupport(context) },
                )
            }
            composable(
                route = Routes.VERIFY_RESULTS,
                arguments = listOf(navArgument("bookingId") { type = NavType.StringType }),
            ) { entry ->
                val bookingId = entry.arguments?.getString("bookingId").orEmpty()
                VerifyResultsScreen(
                    bookingId = bookingId,
                    vm = reportVm,
                    onBack = { nav.popBackStack() },
                    onDone = { confirmed ->
                        booking.refresh()
                        if (confirmed) {
                            nav.navigate(Routes.VERIFY_SUCCESS) {
                                popUpTo(Routes.VERIFY_RESULTS) { inclusive = true }
                            }
                        } else {
                            nav.popBackStack()
                        }
                    },
                )
            }
            composable(Routes.VERIFY_SUCCESS) {
                com.example.m_nirog.ui.components.PeakSuccessScreen(
                    title = stringResource(R.string.results_verified_title),
                    subtitle = stringResource(R.string.results_verified_subtitle),
                    primaryLabel = stringResource(R.string.back_to_booking_status),
                    onPrimary = { nav.popBackStack() },
                )
            }
            composable(
                route = Routes.REPORT_DETAIL,
                arguments = listOf(navArgument("bookingId") { type = NavType.StringType }),
            ) { entry ->
                val bookingId = entry.arguments?.getString("bookingId").orEmpty()
                ReportAndAdviceScreen(
                    bookingId = bookingId,
                    vm = reportVm,
                    onBack = { nav.popBackStack() },
                )
            }
            composable(
                route = Routes.URGENT_RESULT,
                arguments = listOf(navArgument("bookingId") { type = NavType.StringType }),
            ) { entry ->
                val bookingId = entry.arguments?.getString("bookingId").orEmpty()
                UrgentResultScreen(
                    onCallSupport = { SupportHelper.contactSupport(context) },
                    onOpenReport = {
                        nav.navigate(Routes.reportDetail(bookingId.ifBlank { "demo-1" })) {
                            popUpTo(Routes.URGENT_RESULT) { inclusive = true }
                        }
                    },
                    onDismiss = { nav.popBackStack() },
                )
            }
        }
    }
}

@Composable
private fun NirogBottomBar(
    currentRoute: String?,
    unreadAlerts: Int,
    onSelect: (String) -> Unit,
) {
    Surface(color = MaterialTheme.colorScheme.surface) {
        Column(modifier = Modifier.fillMaxWidth().navigationBarsPadding()) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                BottomTab(
                    label = stringResource(R.string.tab_home),
                    icon = NirogIcons.HomeVisit,
                    selected = currentRoute == Routes.PACKAGES,
                    modifier = Modifier.weight(1f),
                ) { onSelect(Routes.PACKAGES) }
                BottomTab(
                    label = stringResource(R.string.tab_bookings),
                    icon = NirogIcons.Calendar,
                    selected = currentRoute == Routes.MY_BOOKINGS,
                    modifier = Modifier.weight(1f),
                ) { onSelect(Routes.MY_BOOKINGS) }
                BottomTab(
                    label = stringResource(R.string.tab_alerts),
                    icon = NirogIcons.Bell,
                    selected = currentRoute == Routes.ALERTS,
                    badgeCount = unreadAlerts,
                    modifier = Modifier.weight(1f),
                ) { onSelect(Routes.ALERTS) }
                BottomTab(
                    label = stringResource(R.string.tab_profile),
                    icon = NirogIcons.Person,
                    selected = currentRoute == Routes.PROFILE,
                    modifier = Modifier.weight(1f),
                ) { onSelect(Routes.PROFILE) }
            }
        }
    }
}

@Composable
private fun BottomTab(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    badgeCount: Int = 0,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val tint by animateColorAsState(
        targetValue = if (selected) NirogTokens.Primary else NirogTokens.SecondaryText,
        animationSpec = tween(200),
        label = "tabTint",
    )
    val pillBg by animateColorAsState(
        targetValue = if (selected) NirogTokens.MintSurface else Color.Transparent,
        animationSpec = tween(200),
        label = "tabPillBg",
    )
    Column(
        modifier = modifier
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Box(
            modifier = Modifier
                .clip(CircleShape)
                .background(pillBg)
                .padding(horizontal = 16.dp, vertical = 4.dp),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier.width(34.dp).height(24.dp),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = tint,
                    modifier = Modifier.size(20.dp),
                )
                androidx.compose.animation.AnimatedVisibility(
                    visible = badgeCount > 0,
                    enter = scaleIn(tween(180)) + fadeIn(tween(180)),
                    exit = scaleOut(tween(140)) + fadeOut(tween(140)),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = 4.dp, y = (-3).dp),
                ) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(NirogTokens.Urgent)
                            .border(1.5.dp, if (selected) NirogTokens.MintSurface else Color.White, CircleShape)
                            .padding(horizontal = 5.dp, vertical = 1.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = if (badgeCount > 99) "99+" else badgeCount.toString(),
                            color = Color.White,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            lineHeight = 11.sp,
                        )
                    }
                }
            }
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = tint,
        )
    }
}
