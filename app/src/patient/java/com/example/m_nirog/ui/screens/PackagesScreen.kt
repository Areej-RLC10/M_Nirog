package com.example.m_nirog.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.m_nirog.core.NepalTime
import com.example.m_nirog.ui.components.AnimatedPricePill
import com.example.m_nirog.ui.components.BookingStepProgress
import com.example.m_nirog.ui.components.EmptyStateCard
import com.example.m_nirog.ui.components.ErrorText
import com.example.m_nirog.ui.components.HimalayanRidgeBackdrop
import com.example.m_nirog.ui.components.InfoCard
import com.example.m_nirog.ui.components.LoadingSkeletonCard
import com.example.m_nirog.ui.components.MetadataPill
import com.example.m_nirog.ui.components.NirogIcons
import com.example.m_nirog.ui.components.NirogScaffold
import com.example.m_nirog.ui.components.PrimaryButton
import com.example.m_nirog.ui.components.SecondaryButton
import com.example.m_nirog.ui.design.NirogTokens
import com.example.m_nirog.ui.viewmodels.BookingViewModel

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PackagesScreen(vm: BookingViewModel, onSelect: () -> Unit) {
    val s by vm.state.collectAsState()
    LaunchedEffect(Unit) { vm.loadPackages() }

    NirogScaffold(
        title = "M-Nirog",
        showBrand = true,
        isRefreshing = s.busy && s.packages.isNotEmpty(),
        onRefresh = vm::refreshPackages,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(NirogTokens.CardRadius))
                .background(NirogTokens.HeroMint),
        ) {
            HimalayanRidgeBackdrop(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(68.dp)
                    .align(Alignment.BottomCenter),
            )
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        "${NepalTime.greetingForHour()} · Choose a checkup",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = NirogTokens.DeepText,
                    )
                    Text(
                        "Home blood collection across Kathmandu & Pokhara",
                        style = MaterialTheme.typography.bodySmall,
                        color = NirogTokens.Primary,
                        fontWeight = FontWeight.Medium,
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    HowItWorksStep(NirogIcons.Calendar, "Book")
                    HowItWorksStep(NirogIcons.HomeVisit, "Home pickup")
                    HowItWorksStep(NirogIcons.LabFlask, "Lab report")
                    HowItWorksStep(NirogIcons.MedicalBag, "Doctor advice")
                }
            }
        }

        BookingStepProgress(step = 1, label = "Choose a package")
        ErrorText(s.error, onRetry = vm::refreshPackages)

        if (s.busy && s.packages.isEmpty()) {
            LoadingSkeletonCard()
            LoadingSkeletonCard()
        } else if (s.packages.isEmpty() && s.error.isNullOrBlank()) {
            EmptyStateCard(
                icon = NirogIcons.LabFlask,
                title = "No packages available right now",
                body = "Pull down or tap refresh to check the latest diagnostic packages.",
                actionLabel = "Refresh packages",
                onAction = vm::refreshPackages,
            )
        }

        s.packages.forEach { pkg ->
            if (pkg.isActive) {
                InfoCard(
                    modifier = Modifier
                        .clip(RoundedCornerShape(NirogTokens.CardRadius))
                        .clickable {
                            vm.selectPackage(pkg)
                            onSelect()
                        },
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            pkg.name,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f),
                        )
                        AnimatedPricePill(pkg.pricePaisa)
                    }
                    Text(pkg.description, color = NirogTokens.SecondaryText)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        MetadataPill("At home", icon = NirogIcons.HomeVisit)
                        MetadataPill("${pkg.includedTests.size} tests", icon = NirogIcons.LabFlask)
                    }
                    if (pkg.includedTests.isNotEmpty()) {
                        Text(
                            "Includes: ${pkg.includedTests.joinToString(", ")}",
                            style = MaterialTheme.typography.bodySmall,
                            color = NirogTokens.SecondaryText,
                        )
                    }
                    PrimaryButton("Select package", onClick = { vm.selectPackage(pkg); onSelect() })
                }
            } else {
                InfoCard(containerColor = NirogTokens.MutedCard) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            pkg.name,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = NirogTokens.SecondaryText,
                            modifier = Modifier.weight(1f),
                        )
                        MetadataPill(
                            text = "Coming soon",
                            containerColor = NirogTokens.MarigoldContainer,
                            contentColor = NirogTokens.DeepText,
                        )
                    }
                    Text(
                        pkg.description,
                        color = NirogTokens.SecondaryText.copy(alpha = 0.85f),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        }
    }
}

@Composable
private fun HowItWorksStep(icon: ImageVector, label: String) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.9f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = NirogTokens.Primary, modifier = Modifier.size(19.dp))
        }
        Text(label, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium, color = NirogTokens.DeepText)
    }
}
