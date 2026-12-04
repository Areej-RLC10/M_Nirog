package com.example.m_nirog.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.ui.text.TextStyle
import android.content.Context
import android.provider.Settings
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.m_nirog.ui.design.NirogTokens
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NirogScaffold(
    title: String,
    onBack: (() -> Unit)? = null,
    showBrand: Boolean = false,
    isRefreshing: Boolean = false,
    onRefresh: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
    bottomBar: @Composable () -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = bottomBar,
        topBar = {
            TopAppBar(
                title = {
                    if (showBrand) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            MNirogLogoMark(size = 32.dp)
                            Text(title, fontWeight = FontWeight.Bold, color = NirogTokens.DeepText)
                        }
                    } else {
                        Text(title, fontWeight = FontWeight.Bold, color = NirogTokens.DeepText)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    titleContentColor = MaterialTheme.colorScheme.onSurface,
                ),
                navigationIcon = {
                    if (onBack != null) {
                        IconButton(onClick = onBack) {
                            Icon(
                                imageVector = NirogIcons.ArrowBack,
                                contentDescription = "Back",
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                },
                actions = actions,
            )
        },
    ) { inner ->
        val isOnline by rememberIsOnline()
        val body: @Composable () -> Unit = {
            Column(
                modifier = Modifier
                    .padding(NirogTokens.CardPadding)
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                OfflineConnectivityBanner(visible = !isOnline)
                content()
            }
        }
        if (onRefresh != null) {
            PullToRefreshBox(
                isRefreshing = isRefreshing,
                onRefresh = onRefresh,
                modifier = Modifier
                    .padding(inner)
                    .fillMaxSize(),
            ) {
                body()
            }
        } else {
            Box(
                modifier = Modifier
                    .padding(inner)
                    .fillMaxSize(),
            ) {
                body()
            }
        }
    }
}

@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false,
    urgent: Boolean = false,
    khalti: Boolean = false,
) {
    val active = enabled && !loading
    val haptic = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && active) 0.98f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "primaryBtnScale",
    )
    val gradient = when {
        urgent -> Brush.horizontalGradient(listOf(NirogTokens.UrgentDeep, NirogTokens.Urgent))
        khalti -> Brush.horizontalGradient(listOf(NirogTokens.KhaltiPrimary, NirogTokens.KhaltiBright))
        else -> Brush.horizontalGradient(listOf(NirogTokens.PrimaryDeep, NirogTokens.Primary))
    }
    Button(
        onClick = {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onClick()
        },
        enabled = active,
        interactionSource = interactionSource,
        shape = CircleShape,
        contentPadding = PaddingValues(0.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = Color.Transparent,
            contentColor = Color.White,
            disabledContainerColor = Color(0xFFD6E3E0),
            disabledContentColor = NirogTokens.SecondaryText,
        ),
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 50.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .then(if (active) Modifier.shadow(2.dp, CircleShape, clip = false) else Modifier)
            .clip(CircleShape)
            .then(
                if (active) Modifier.background(gradient, CircleShape)
                else Modifier.background(Color(0xFFD6E3E0), CircleShape),
            ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 13.dp),
            contentAlignment = Alignment.Center,
        ) {
            AnimatedContent(
                targetState = loading,
                transitionSpec = { fadeIn(tween(150)) togetherWith fadeOut(tween(150)) },
                label = "primaryBtnContent",
            ) { isLoading ->
                if (isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp,
                        color = Color.White,
                    )
                } else {
                    Text(
                        text = text,
                        color = if (active) Color.White else NirogTokens.SecondaryText,
                        fontWeight = FontWeight.SemiBold,
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }
    }
}

@Composable
fun SecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    urgent: Boolean = false,
) {
    val tint = when {
        !enabled -> MaterialTheme.colorScheme.onSurfaceVariant
        urgent -> NirogTokens.UrgentDeep
        else -> NirogTokens.Primary
    }
    val container = when {
        !enabled -> NirogTokens.MutedCard
        urgent -> NirogTokens.UrgentContainer.copy(alpha = 0.45f)
        else -> NirogTokens.HeroMint
    }
    val borderTint = when {
        !enabled -> MaterialTheme.colorScheme.outline
        urgent -> NirogTokens.Urgent.copy(alpha = 0.45f)
        else -> NirogTokens.Primary.copy(alpha = 0.35f)
    }
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.98f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "secondaryBtnScale",
    )
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        interactionSource = interactionSource,
        shape = CircleShape,
        border = BorderStroke(1.2.dp, borderTint),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = container,
            contentColor = tint,
            disabledContainerColor = NirogTokens.MutedCard,
            disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        ),
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            },
    ) {
        Text(text, color = tint, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
fun SelectionPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val bg by animateColorAsState(
        targetValue = when {
            !enabled -> NirogTokens.MutedCard
            selected -> NirogTokens.Primary
            else -> Color.White
        },
        animationSpec = tween(200),
        label = "pillBg",
    )
    val fg by animateColorAsState(
        targetValue = when {
            !enabled -> NirogTokens.SecondaryText.copy(alpha = 0.6f)
            selected -> Color.White
            else -> NirogTokens.DeepText
        },
        animationSpec = tween(200),
        label = "pillFg",
    )
    val border = when {
        !enabled -> BorderStroke(1.dp, Color(0xFFE0E8E6))
        selected -> null
        else -> BorderStroke(1.dp, NirogTokens.CardBorder)
    }
    val haptic = LocalHapticFeedback.current
    Surface(
        color = bg,
        shape = CircleShape,
        border = border,
        modifier = modifier
            .clip(CircleShape)
            .animateContentSize()
            .then(
                if (enabled) {
                    Modifier.clickable {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onClick()
                    }
                } else Modifier,
            ),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            AnimatedVisibility(
                visible = selected,
                enter = fadeIn(tween(150)) + scaleIn(initialScale = 0.7f),
                exit = fadeOut(tween(120)) + scaleOut(targetScale = 0.7f),
            ) {
                Icon(
                    imageVector = NirogIcons.CheckMark,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(14.dp),
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = fg,
            )
        }
    }
}

@Composable
fun ErrorText(
    message: String?,
    onRetry: (() -> Unit)? = null,
    retryLabel: String = "Retry",
) {
    var latestMessage by remember { mutableStateOf("") }
    if (!message.isNullOrBlank()) {
        latestMessage = message
    }
    AnimatedVisibility(
        visible = !message.isNullOrBlank(),
        enter = fadeIn(tween(220)) + expandVertically(tween(220)),
        exit = fadeOut(tween(180)) + shrinkVertically(tween(180)),
    ) {
        Surface(
            color = NirogTokens.UrgentContainer,
            shape = RoundedCornerShape(NirogTokens.BannerRadius),
            border = BorderStroke(1.dp, NirogTokens.Urgent.copy(alpha = 0.25f)),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = NirogIcons.Warning,
                    contentDescription = null,
                    tint = NirogTokens.Urgent,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = latestMessage,
                    color = Color(0xFF991B1B),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.weight(1f),
                )
                if (onRetry != null) {
                    Surface(
                        color = Color.White,
                        shape = CircleShape,
                        border = BorderStroke(1.dp, NirogTokens.Urgent.copy(alpha = 0.35f)),
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable(onClick = onRetry),
                    ) {
                        Text(
                            text = retryLabel,
                            color = NirogTokens.UrgentDeep,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        )
                    }
                }
            }
        }
    }
}


@Composable
fun SuccessBanner(
    message: String?,
    onDismiss: (() -> Unit)? = null,
    autoDismissMs: Long = 6000L,
) {
    var latestMessage by remember { mutableStateOf("") }
    if (!message.isNullOrBlank()) {
        latestMessage = message
    }
    LaunchedEffect(message) {
        if (!message.isNullOrBlank() && onDismiss != null && autoDismissMs > 0L) {
            delay(autoDismissMs)
            onDismiss()
        }
    }
    AnimatedVisibility(
        visible = !message.isNullOrBlank(),
        enter = fadeIn(tween(220)) + expandVertically(tween(220)),
        exit = fadeOut(tween(180)) + shrinkVertically(tween(180)),
    ) {
        Surface(
            color = NirogTokens.SuccessContainer,
            shape = RoundedCornerShape(NirogTokens.BannerRadius),
            border = BorderStroke(1.dp, NirogTokens.Success.copy(alpha = 0.22f)),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = NirogIcons.CheckMark,
                    contentDescription = null,
                    tint = NirogTokens.Success,
                    modifier = Modifier.size(17.dp),
                )
                Text(
                    text = latestMessage,
                    color = NirogTokens.Success,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.weight(1f),
                )
                if (onDismiss != null) {
                    Text(
                        text = "Dismiss",
                        color = NirogTokens.Success,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onDismiss)
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                    )
                }
            }
        }
    }
}

@Composable
fun InfoCard(
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    content: @Composable ColumnScope.() -> Unit,
) {
    OutlinedCard(
        modifier = modifier
            .fillMaxWidth()
            .animateContentSize(animationSpec = spring(stiffness = Spring.StiffnessMediumLow)),
        shape = RoundedCornerShape(NirogTokens.CardRadius),
        border = BorderStroke(1.dp, NirogTokens.CardBorder),
        colors = CardDefaults.outlinedCardColors(containerColor = containerColor),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            content = content,
        )
    }
}

@Composable
fun MetadataPill(
    text: String,
    containerColor: Color = NirogTokens.MintSurface,
    contentColor: Color = NirogTokens.Primary,
    icon: ImageVector? = null,
) {
    val animatedBg by animateColorAsState(containerColor, tween(240), label = "metaBg")
    val animatedFg by animateColorAsState(contentColor, tween(240), label = "metaFg")
    Surface(
        color = animatedBg,
        shape = CircleShape,
    ) {
        Row(
            modifier = Modifier
                .animateContentSize()
                .padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = animatedFg,
                    modifier = Modifier.size(14.dp),
                )
                Spacer(Modifier.width(5.dp))
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium,
                color = animatedFg,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

@Composable
fun rememberAnimationsEnabled(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        runCatching {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f,
            ) > 0f
        }.getOrDefault(true)
    }
}

@Composable
fun StickyActionBar(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        shadowElevation = 6.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding(),
        ) {
            HorizontalDivider(color = NirogTokens.CardBorder)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = NirogTokens.CardPadding, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                content = content,
            )
        }
    }
}

@Composable
fun LoadingSkeletonCard(modifier: Modifier = Modifier) {
    val animationsEnabled = rememberAnimationsEnabled()
    val shimmerBrush = if (animationsEnabled) {
        val transition = rememberInfiniteTransition(label = "shimmer")
        val shift by transition.animateFloat(
            initialValue = -300f,
            targetValue = 900f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1150, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "shimmerShift",
        )
        Brush.linearGradient(
            colors = listOf(
                NirogTokens.HeroMint,
                NirogTokens.MintSurface,
                Color.White,
                NirogTokens.MintSurface,
                NirogTokens.HeroMint,
            ),
            start = Offset(shift, 0f),
            end = Offset(shift + 320f, 160f),
        )
    } else {
        Brush.linearGradient(
            colors = listOf(NirogTokens.HeroMint, NirogTokens.MintSurface),
        )
    }
    InfoCard(modifier = modifier, containerColor = Color.White) {
        Box(
            modifier = Modifier
                .fillMaxWidth(0.55f)
                .height(18.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(shimmerBrush),
        )
        Box(
            modifier = Modifier
                .fillMaxWidth(0.85f)
                .height(14.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(shimmerBrush),
        )
        Box(
            modifier = Modifier
                .fillMaxWidth(0.45f)
                .height(14.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(shimmerBrush),
        )
    }
}


@Composable
fun BookingStepProgress(
    step: Int,
    totalSteps: Int = 3,
    label: String,
    modifier: Modifier = Modifier,
) {
    val progress by animateFloatAsState(
        targetValue = (step.toFloat() / totalSteps.coerceAtLeast(1)).coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 360, easing = FastOutSlowInEasing),
        label = "bookingStepProgress",
    )
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Step $step of $totalSteps",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = NirogTokens.Primary,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = NirogTokens.SecondaryText,
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(CircleShape)
                .background(NirogTokens.MintSurface),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(progress)
                    .height(6.dp)
                    .clip(CircleShape)
                    .background(Brush.horizontalGradient(listOf(NirogTokens.PrimaryDeep, NirogTokens.Primary))),
            )
        }
    }
}

@Composable
fun EmptyStateCard(
    icon: ImageVector,
    title: String,
    body: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    InfoCard(modifier = modifier, containerColor = NirogTokens.HeroMint) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(NirogTokens.InputRadius))
                .background(NirogTokens.HeroMint),
        ) {
            HimalayanRidgeBackdrop(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(64.dp)
                    .align(Alignment.BottomCenter),
            )
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(NirogTokens.MintSurface),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = NirogTokens.Primary,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = NirogTokens.DeepText,
                )
                Text(
                    text = body,
                    style = MaterialTheme.typography.bodyMedium,
                    color = NirogTokens.SecondaryText,
                )
            }
        }
        if (!actionLabel.isNullOrBlank() && onAction != null) {
            SecondaryButton(text = actionLabel, onClick = onAction)
        }
    }
}


@Composable
fun rememberIsOnline(): State<Boolean> {
    val context = LocalContext.current
    val state = remember {
        val cm = runCatching {
            context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        }.getOrNull()
        val initial = runCatching {
            val caps = cm?.getNetworkCapabilities(cm.activeNetwork)
            caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
        }.getOrDefault(true)
        mutableStateOf(initial)
    }
    DisposableEffect(context) {
        val cm = runCatching {
            context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        }.getOrNull()
        if (cm == null) {
            onDispose { }
        } else {
            val callback = object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    state.value = true
                }

                override fun onLost(network: Network) {
                    val hasOther = runCatching {
                        val caps = cm.getNetworkCapabilities(cm.activeNetwork)
                        caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
                    }.getOrDefault(false)
                    state.value = hasOther
                }
            }
            val registered = runCatching {
                cm.registerNetworkCallback(NetworkRequest.Builder().build(), callback)
                true
            }.getOrDefault(false)
            onDispose {
                if (registered) {
                    runCatching { cm.unregisterNetworkCallback(callback) }
                }
            }
        }
    }
    return state
}

@Composable
fun OfflineConnectivityBanner(visible: Boolean) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(220)) + expandVertically(tween(220)),
        exit = fadeOut(tween(180)) + shrinkVertically(tween(180)),
    ) {
        Surface(
            color = NirogTokens.WarningContainer,
            shape = RoundedCornerShape(NirogTokens.BannerRadius),
            border = BorderStroke(1.dp, NirogTokens.Warning.copy(alpha = 0.35f)),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = NirogIcons.Warning,
                    contentDescription = null,
                    tint = NirogTokens.Warning,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = "No internet connection · Pull down or tap Retry when back online.",
                    color = NirogTokens.DeepText,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
    }
}

@Composable
fun SearchFilterBar(
    query: String,
    onQueryChange: (String) -> Unit,
    placeholder: String = "Search patient, phone, or barcode",
    modifier: Modifier = Modifier,
) {
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        placeholder = { Text(placeholder, style = MaterialTheme.typography.bodyMedium) },
        singleLine = true,
        shape = RoundedCornerShape(NirogTokens.InputRadius),
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = Color.White,
            unfocusedContainerColor = Color.White,
            focusedBorderColor = NirogTokens.Primary,
            unfocusedBorderColor = NirogTokens.CardBorder,
        ),
        trailingIcon = {
            if (query.isNotEmpty()) {
                Text(
                    text = "Clear",
                    style = MaterialTheme.typography.labelMedium,
                    color = NirogTokens.Primary,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onQueryChange("") }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                )
            }
        },
        modifier = modifier.fillMaxWidth(),
    )
}

@Composable
fun BiomarkerRangeBar(
    valueText: String,
    refLowText: String,
    refHighText: String,
    isCritical: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val numVal = valueText.trim().replace(",", "").toDoubleOrNull()
    val low = refLowText.trim().replace(",", "").toDoubleOrNull()
    val high = refHighText.trim().replace(",", "").toDoubleOrNull()
    if (numVal == null || low == null || high == null || high <= low) return

    val span = high - low
    val minDisplay = low - span * 0.45
    val maxDisplay = high + span * 0.45
    val total = (maxDisplay - minDisplay).coerceAtLeast(0.001)
    val normalStart = ((low - minDisplay) / total).toFloat().coerceIn(0.05f, 0.45f)
    val normalEnd = ((high - minDisplay) / total).toFloat().coerceIn(0.55f, 0.95f)
    val targetFraction = ((numVal - minDisplay) / total).toFloat().coerceIn(0.03f, 0.97f)
    var revealed by remember(valueText, refLowText, refHighText) { mutableStateOf(false) }
    LaunchedEffect(valueText, refLowText, refHighText) { revealed = true }
    val bandReveal by animateFloatAsState(
        targetValue = if (revealed) 1f else 0f,
        animationSpec = tween(durationMillis = 500, easing = FastOutSlowInEasing),
        label = "biomarkerBandReveal",
    )
    val animatedFraction by animateFloatAsState(
        targetValue = if (revealed) targetFraction else 0.03f,
        animationSpec = tween(durationMillis = 680, delayMillis = 60, easing = FastOutSlowInEasing),
        label = "biomarkerDot",
    )
    val dotColor = when {
        isCritical -> NirogTokens.Urgent
        numVal < low || numVal > high -> NirogTokens.Warning
        else -> NirogTokens.Success
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(18.dp),
        ) {
            val trackH = 7.dp.toPx()
            val y = (size.height - trackH) / 2f
            val w = size.width
            val r = CornerRadius(trackH / 2f, trackH / 2f)
            drawRoundRect(
                color = NirogTokens.WarningContainer,
                topLeft = Offset(0f, y),
                size = Size(w, trackH),
                cornerRadius = r,
            )
            drawRoundRect(
                color = NirogTokens.SuccessContainer,
                topLeft = Offset(w * normalStart, y),
                size = Size(w * (normalEnd - normalStart) * bandReveal, trackH),
                cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx()),
            )
            val cx = (w * animatedFraction).coerceIn(7.dp.toPx(), w - 7.dp.toPx())
            val cy = size.height / 2f
            drawRoundRect(
                color = dotColor.copy(alpha = 0.28f),
                topLeft = Offset(0f, y),
                size = Size(cx.coerceAtLeast(trackH), trackH),
                cornerRadius = r,
            )
            drawCircle(color = Color.White, radius = 7.5.dp.toPx(), center = Offset(cx, cy))
            drawCircle(color = dotColor, radius = 5.5.dp.toPx(), center = Offset(cx, cy))
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "Ref low: $refLowText",
                style = MaterialTheme.typography.labelSmall,
                color = NirogTokens.SecondaryText,
            )
            Text(
                text = "Normal",
                style = MaterialTheme.typography.labelSmall,
                color = NirogTokens.Success,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = "Ref high: $refHighText",
                style = MaterialTheme.typography.labelSmall,
                color = NirogTokens.SecondaryText,
            )
        }
    }
}

@Composable
fun PeakSuccessScreen(
    title: String,
    subtitle: String,
    primaryLabel: String,
    onPrimary: () -> Unit,
    secondaryLabel: String? = null,
    onSecondary: (() -> Unit)? = null,
) {
    val haptic = LocalHapticFeedback.current
    val badgeScale = remember { Animatable(0.65f) }
    LaunchedEffect(Unit) {
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        badgeScale.animateTo(
            targetValue = 1f,
            animationSpec = spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMediumLow),
        )
    }
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = NirogTokens.Background,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Box(
                modifier = Modifier.graphicsLayer {
                    scaleX = badgeScale.value
                    scaleY = badgeScale.value
                },
                contentAlignment = Alignment.Center,
            ) {
                ClinicalSpotIllustration(kind = SpotArtKind.REPORT_READY)
            }
            Spacer(Modifier.height(18.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                color = NirogTokens.DeepText,
            )
            Spacer(Modifier.height(10.dp))
            InfoCard(containerColor = NirogTokens.HeroMint) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    HimalayanRidgeBackdrop(
                        animateAmbient = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .align(Alignment.BottomCenter),
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodyLarge,
                        color = NirogTokens.DeepText,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 18.dp),
                    )
                }
            }
            Spacer(Modifier.height(20.dp))
            PrimaryButton(text = primaryLabel, onClick = onPrimary)
            if (!secondaryLabel.isNullOrBlank() && onSecondary != null) {
                Spacer(Modifier.height(10.dp))
                SecondaryButton(text = secondaryLabel, onClick = onSecondary)
            }
        }
    }
}

@Composable
fun SummaryRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
        Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        Text(value, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
fun SummaryRow(label: String, valueContent: @Composable () -> Unit) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        valueContent()
    }
}

@Composable
fun AnimatedNprText(
    pricePaisa: Int,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.bodyMedium,
    fontWeight: FontWeight? = FontWeight.SemiBold,
    color: Color = Color.Unspecified,
    startScale: Float = 0f,
) {
    val targetRupees = (pricePaisa / 100).coerceAtLeast(0)
    var revealed by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { revealed = true }
    val initialRupees = (targetRupees * startScale).toInt().coerceAtLeast(0)
    val animatedRupees by animateIntAsState(
        targetValue = if (revealed) targetRupees else initialRupees,
        animationSpec = tween(durationMillis = 520, easing = FastOutSlowInEasing),
        label = "nprPrice",
    )
    Text(
        text = "NPR ${"%,d".format(animatedRupees)}",
        modifier = modifier,
        style = style.copy(fontFeatureSettings = "tnum"),
        fontWeight = fontWeight,
        color = color,
    )
}

@Composable
fun AnimatedPricePill(
    pricePaisa: Int,
    containerColor: Color = NirogTokens.MintSurface,
    contentColor: Color = NirogTokens.Primary,
    startScale: Float = 0.55f,
) {
    Surface(
        color = containerColor,
        shape = CircleShape,
    ) {
        AnimatedNprText(
            pricePaisa = pricePaisa,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = contentColor,
            startScale = startScale,
        )
    }
}

@Composable
fun HoldCountdownCard(
    heldText: String,
    holdLeftSeconds: Long,
    hintText: String,
    totalSeconds: Long = 15L * 60L,
    modifier: Modifier = Modifier,
) {
    var revealed by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { revealed = true }
    val safeTotal = totalSeconds.coerceAtLeast(1L)
    val targetFraction = (holdLeftSeconds.toFloat() / safeTotal.toFloat()).coerceIn(0f, 1f)
    val animatedFraction by animateFloatAsState(
        targetValue = if (revealed) targetFraction else 0f,
        animationSpec = tween(durationMillis = 600, easing = FastOutSlowInEasing),
        label = "holdProgress",
    )
    val isUrgentWindow = holdLeftSeconds in 1L..120L
    val accentColor by animateColorAsState(
        targetValue = if (isUrgentWindow) NirogTokens.Warning else NirogTokens.Primary,
        animationSpec = tween(300),
        label = "holdAccent",
    )
    val pillBg by animateColorAsState(
        targetValue = if (isUrgentWindow) NirogTokens.WarningContainer else NirogTokens.MintSurface,
        animationSpec = tween(300),
        label = "holdPillBg",
    )
    val mins = (holdLeftSeconds / 60L).toInt().coerceAtLeast(0)
    val secs = (holdLeftSeconds % 60L).toInt().coerceAtLeast(0)
    val clockLabel = "%d:%02d".format(mins, secs)

    InfoCard(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = heldText,
                fontWeight = FontWeight.SemiBold,
                color = accentColor,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(8.dp))
            Surface(color = pillBg, shape = CircleShape) {
                AnimatedContent(
                    targetState = clockLabel,
                    modifier = Modifier.clipToBounds(),
                    transitionSpec = {
                        fadeIn(tween(durationMillis = 90, delayMillis = 60)) togetherWith
                            fadeOut(tween(durationMillis = 60))
                    },
                    label = "holdClock",
                ) { label ->
                    Text(
                        text = label,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                        fontWeight = FontWeight.Bold,
                        color = accentColor,
                    )
                }
            }
        }
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp),
        ) {
            val r = CornerRadius(size.height / 2f, size.height / 2f)
            drawRoundRect(
                color = NirogTokens.MintSurface,
                size = size,
                cornerRadius = r,
            )
            if (animatedFraction > 0f) {
                drawRoundRect(
                    color = accentColor,
                    size = Size(size.width * animatedFraction, size.height),
                    cornerRadius = r,
                )
            }
        }
        Text(
            text = hintText,
            style = MaterialTheme.typography.bodySmall,
            color = NirogTokens.SecondaryText,
        )
    }
}

@Composable
fun VerificationCountdownCard(
    deadlineMs: Long?,
    modifier: Modifier = Modifier,
) {
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var revealed by remember { mutableStateOf(false) }
    LaunchedEffect(deadlineMs) {
        revealed = true
        if (deadlineMs != null) {
            while (true) {
                nowMs = System.currentTimeMillis()
                delay(1000L)
            }
        }
    }
    val windowMs = 72L * 3600_000L
    val remainingMs = if (deadlineMs != null) (deadlineMs - nowMs).coerceAtLeast(0L) else windowMs
    val targetFraction = (remainingMs.toFloat() / windowMs.toFloat()).coerceIn(0f, 1f)
    val animatedFraction by animateFloatAsState(
        targetValue = if (revealed) targetFraction else 0f,
        animationSpec = tween(durationMillis = 650, easing = FastOutSlowInEasing),
        label = "verifyProgress",
    )
    val totalSec = remainingMs / 1000L
    val hours = totalSec / 3600L
    val mins = (totalSec % 3600L) / 60L
    val secs = totalSec % 60L
    val isUrgentWindow = deadlineMs != null && remainingMs in 1L..(6L * 3600_000L)
    val accentColor by animateColorAsState(
        targetValue = if (isUrgentWindow) NirogTokens.Warning else NirogTokens.Primary,
        animationSpec = tween(300),
        label = "verifyAccent",
    )
    val pillBg by animateColorAsState(
        targetValue = if (isUrgentWindow) NirogTokens.WarningContainer else NirogTokens.MintSurface,
        animationSpec = tween(300),
        label = "verifyPillBg",
    )
    val badgeText = when {
        deadlineMs == null -> "72h window"
        remainingMs == 0L -> "Auto-forwarding"
        else -> "%dh %02dm %02ds".format(hours, mins, secs)
    }

    InfoCard(modifier = modifier, containerColor = NirogTokens.HeroMint) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "72-hour verification window",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = NirogTokens.DeepText,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(8.dp))
            Surface(color = pillBg, shape = CircleShape) {
                AnimatedContent(
                    targetState = badgeText,
                    modifier = Modifier.clipToBounds(),
                    transitionSpec = {
                        fadeIn(tween(durationMillis = 90, delayMillis = 60)) togetherWith
                            fadeOut(tween(durationMillis = 60))
                    },
                    label = "verifyClock",
                ) { label ->
                    Text(
                        text = label,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                        fontWeight = FontWeight.Bold,
                        color = accentColor,
                    )
                }
            }
        }
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp),
        ) {
            val r = CornerRadius(size.height / 2f, size.height / 2f)
            drawRoundRect(
                color = NirogTokens.MintSurface,
                size = size,
                cornerRadius = r,
            )
            if (animatedFraction > 0f) {
                drawRoundRect(
                    color = accentColor,
                    size = Size(size.width * animatedFraction, size.height),
                    cornerRadius = r,
                )
            }
        }
        Text(
            text = "If you do nothing, results automatically go to the doctor after 72 hours.",
            style = MaterialTheme.typography.bodySmall,
            color = NirogTokens.SecondaryText,
        )
    }
}
