package com.example.m_nirog.ui.components

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.m_nirog.ui.design.NirogTokens

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NirogScaffold(
    title: String,
    onBack: (() -> Unit)? = null,
    showBrand: Boolean = false,
    isRefreshing: Boolean = false,
    onRefresh: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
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
        val body: @Composable () -> Unit = {
            Column(
                modifier = Modifier
                    .padding(16.dp)
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                content = content,
            )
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
    val gradient = when {
        urgent -> Brush.horizontalGradient(listOf(NirogTokens.UrgentDeep, NirogTokens.Urgent))
        khalti -> Brush.horizontalGradient(listOf(NirogTokens.KhaltiPrimary, NirogTokens.KhaltiBright))
        else -> Brush.horizontalGradient(listOf(NirogTokens.PrimaryDeep, NirogTokens.Primary))
    }
    Button(
        onClick = onClick,
        enabled = active,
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
            if (loading) {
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
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        shape = CircleShape,
        border = BorderStroke(1.2.dp, borderTint),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = container,
            contentColor = tint,
            disabledContainerColor = NirogTokens.MutedCard,
            disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        ),
        modifier = modifier.fillMaxWidth().heightIn(min = 48.dp),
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
    val bg = when {
        !enabled -> NirogTokens.MutedCard
        selected -> NirogTokens.Primary
        else -> Color.White
    }
    val fg = when {
        !enabled -> NirogTokens.SecondaryText.copy(alpha = 0.6f)
        selected -> Color.White
        else -> NirogTokens.DeepText
    }
    val border = when {
        !enabled -> BorderStroke(1.dp, Color(0xFFE0E8E6))
        selected -> null
        else -> BorderStroke(1.dp, NirogTokens.CardBorder)
    }
    Surface(
        color = bg,
        shape = CircleShape,
        border = border,
        modifier = modifier
            .clip(CircleShape)
            .then(if (enabled) Modifier.clickable(onClick = onClick) else Modifier),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (selected) {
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
fun ErrorText(message: String?) {
    if (!message.isNullOrBlank()) {
        Surface(
            color = NirogTokens.UrgentContainer,
            shape = RoundedCornerShape(14.dp),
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
                    text = message,
                    color = Color(0xFF991B1B),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                )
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
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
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
    Surface(
        color = containerColor,
        shape = CircleShape,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(14.dp),
                )
                Spacer(Modifier.width(5.dp))
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium,
                color = contentColor,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

@Composable
fun LoadingSkeletonCard(modifier: Modifier = Modifier) {
    InfoCard(modifier = modifier, containerColor = Color.White) {
        Box(
            modifier = Modifier
                .fillMaxWidth(0.55f)
                .height(18.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(NirogTokens.MintSurface),
        )
        Box(
            modifier = Modifier
                .fillMaxWidth(0.85f)
                .height(14.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(NirogTokens.HeroMint),
        )
        Box(
            modifier = Modifier
                .fillMaxWidth(0.45f)
                .height(14.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(NirogTokens.HeroMint),
        )
    }
}

@Composable
fun SummaryRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
        Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        Text(value, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
    }
}
