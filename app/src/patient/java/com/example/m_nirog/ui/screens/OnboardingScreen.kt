package com.example.m_nirog.ui.screens

import androidx.compose.animation.animateColor
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.m_nirog.R
import com.example.m_nirog.core.SessionStore
import com.example.m_nirog.ui.components.ClinicalSpotIllustration
import com.example.m_nirog.ui.components.HimalayanRidgeBackdrop
import com.example.m_nirog.ui.components.InfoCard
import com.example.m_nirog.ui.components.MNirogBrandHeader
import com.example.m_nirog.ui.components.NirogIcons
import com.example.m_nirog.ui.components.PrimaryButton
import com.example.m_nirog.ui.components.SpotArtKind
import com.example.m_nirog.ui.design.NirogTokens
import kotlinx.coroutines.launch

@Composable
fun OnboardingScreen(
    onFinished: () -> Unit,
) {
    val context = LocalContext.current
    val pagerState = rememberPagerState(pageCount = { 3 })
    val scope = rememberCoroutineScope()
    val ambientTransition = rememberInfiniteTransition(label = "onboardingAmbient")
    val skyTop by ambientTransition.animateColor(
        initialValue = NirogTokens.HeroMint,
        targetValue = Color(0xFFE5F6F1),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 5600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "onboardingSkyTop",
    )
    val skyBottom by ambientTransition.animateColor(
        initialValue = Color(0xFFECF8F5),
        targetValue = NirogTokens.HeroMint,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 5600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "onboardingSkyBottom",
    )

    val slides = listOf(
        Triple(
            stringResource(R.string.onboarding_title_1),
            stringResource(R.string.onboarding_body_1),
            0,
        ),
        Triple(
            stringResource(R.string.onboarding_title_2),
            stringResource(R.string.onboarding_body_2),
            1,
        ),
        Triple(
            stringResource(R.string.onboarding_title_3),
            stringResource(R.string.onboarding_body_3),
            2,
        ),
    )

    val completeOnboarding: () -> Unit = {
        SessionStore(context).setHasSeenOnboarding(true)
        onFinished()
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = NirogTokens.Background,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = completeOnboarding) {
                    Text(
                        stringResource(R.string.onboarding_skip),
                        color = NirogTokens.SecondaryText,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }

            HorizontalPager(
                state = pagerState,
                modifier = Modifier.weight(1f),
            ) { page ->
                val (title, body, kindIdx) = slides[page]
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(NirogTokens.CardRadius))
                            .background(Brush.verticalGradient(listOf(skyTop, skyBottom))),
                    ) {
                        HimalayanRidgeBackdrop(
                            animateAmbient = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(104.dp)
                                .align(Alignment.BottomCenter),
                        )
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(18.dp),
                        ) {
                            MNirogBrandHeader(subtitle = "Kathmandu & Pokhara")
                            if (kindIdx == 2) {
                                ClinicalSpotIllustration(
                                    kind = SpotArtKind.REPORT_READY,
                                    modifier = Modifier.size(88.dp),
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(88.dp)
                                        .clip(CircleShape)
                                        .background(Color.White),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = if (kindIdx == 0) NirogIcons.HomeVisit else NirogIcons.LabFlask,
                                        contentDescription = null,
                                        tint = NirogTokens.Primary,
                                        modifier = Modifier.size(40.dp),
                                    )
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(22.dp))

                    InfoCard {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = NirogTokens.DeepText,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Text(
                            text = body,
                            style = MaterialTheme.typography.bodyLarge,
                            color = NirogTokens.SecondaryText,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }

            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    repeat(3) { idx ->
                        val active = idx == pagerState.currentPage
                        val dotWidth by animateDpAsState(
                            targetValue = if (active) 24.dp else 8.dp,
                            animationSpec = tween(220),
                            label = "onboardingDotWidth",
                        )
                        Box(
                            modifier = Modifier
                                .height(8.dp)
                                .width(dotWidth)
                                .clip(CircleShape)
                                .background(if (active) NirogTokens.Primary else NirogTokens.MintSurface),
                        )
                    }
                }

                val isLast = pagerState.currentPage == 2
                PrimaryButton(
                    text = if (isLast) {
                        stringResource(R.string.onboarding_get_started)
                    } else {
                        stringResource(R.string.onboarding_next)
                    },
                    onClick = {
                        if (isLast) {
                            completeOnboarding()
                        } else {
                            scope.launch { pagerState.animateScrollToPage(pagerState.currentPage + 1) }
                        }
                    },
                )
            }
        }
    }
}
