package com.tombytee.releasefetch.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.tombytee.releasefetch.R
import com.tombytee.releasefetch.ui.theme.LocalLiquidGlassColors
import com.tombytee.releasefetch.ui.theme.MonoFontFamily
import com.tombytee.releasefetch.ui.theme.liquidGlassSurface

private val SkeletonPillShape = RoundedCornerShape(999.dp)
private val SkeletonIconShape = RoundedCornerShape(10.dp)

@Composable
fun LoadingAnalysisCard(
    repoFullName: String,
    modifier: Modifier = Modifier,
) {
    val glass = LocalLiquidGlassColors.current
    val cardShape = MaterialTheme.shapes.large
    val skeletonColor = glass.glassSurfaceSubtle
    val subtleSkeletonColor = glass.glassSurfaceSubtle.copy(alpha = 0.6f)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("loading_analysis_card"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .liquidGlassSurface(
                    shape = cardShape,
                    containerColor = glass.glassSurface,
                    borderWidth = 1.dp,
                    shimmer = true,
                )
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(26.dp),
                    strokeWidth = 2.5.dp,
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Analyzing $repoFullName…",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "Fetching releases and matching compatible binaries",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    modifier = Modifier
                        .width(86.dp)
                        .height(26.dp)
                        .background(skeletonColor, SkeletonPillShape),
                )
                Box(
                    modifier = Modifier
                        .width(64.dp)
                        .height(26.dp)
                        .background(subtleSkeletonColor, SkeletonPillShape),
                )
            }
        }

        repeat(3) {
            AssetSkeletonCard()
        }
    }
}

@Composable
fun AssetSkeletonCard(
    modifier: Modifier = Modifier,
) {
    val glass = LocalLiquidGlassColors.current
    val cardShape = MaterialTheme.shapes.medium
    val skeletonColor = glass.glassSurfaceSubtle
    val subtleSkeletonColor = glass.glassSurfaceSubtle.copy(alpha = 0.6f)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .liquidGlassSurface(
                shape = cardShape,
                containerColor = glass.glassSurface,
                borderWidth = 1.dp,
                shimmer = true,
            )
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .background(skeletonColor, SkeletonIconShape),
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.72f)
                        .height(16.dp)
                        .background(skeletonColor, SkeletonPillShape),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(
                        modifier = Modifier
                            .width(48.dp)
                            .height(18.dp)
                            .background(subtleSkeletonColor, SkeletonPillShape),
                    )
                    Box(
                        modifier = Modifier
                            .width(74.dp)
                            .height(18.dp)
                            .background(subtleSkeletonColor, SkeletonPillShape),
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .width(120.dp)
                    .height(14.dp)
                    .background(subtleSkeletonColor, SkeletonPillShape),
            )
            Box(
                modifier = Modifier
                    .width(92.dp)
                    .height(34.dp)
                    .background(skeletonColor, CircleShape),
            )
        }
    }
}

@Composable
fun NoReleasesStateCard(
    canonicalFullName: String,
    ownerAvatarUrl: String?,
    onAnalyzeAnother: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val glass = LocalLiquidGlassColors.current
    val context = LocalContext.current
    val cardShape = MaterialTheme.shapes.large
    val emptyArtRequest = remember(context) {
        ImageRequest.Builder(context)
            .data(R.drawable.img_empty_releases_1794586424007)
            .size(640, 360)
            .crossfade(false)
            .build()
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .liquidGlassSurface(
                shape = cardShape,
                containerColor = glass.glassSurface,
                borderWidth = 1.dp,
            )
            .padding(24.dp)
            .testTag("no_releases_card"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        AsyncImage(
            model = emptyArtRequest,
            contentDescription = stringResource(R.string.cd_empty_releases_art),
            modifier = Modifier
                .fillMaxWidth()
                .height(150.dp)
                .clip(MaterialTheme.shapes.medium)
                .border(0.85.dp, glass.specularRimMid, MaterialTheme.shapes.medium),
            contentScale = ContentScale.Crop,
        )

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            RepoAvatar(
                avatarUrl = ownerAvatarUrl,
                ownerName = canonicalFullName.substringBefore('/'),
                sizeDp = 28,
            )
            Text(
                text = canonicalFullName,
                style = MaterialTheme.typography.labelLarge,
                fontFamily = MonoFontFamily,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Text(
            text = stringResource(R.string.no_releases_title),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )

        Text(
            text = stringResource(R.string.no_releases_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )

        OutlinedButton(
            onClick = onAnalyzeAnother,
            modifier = Modifier.minimumInteractiveComponentSize(),
        ) {
            Text("Try Another Repository")
        }
    }
}

@Composable
fun ErrorAnalysisCard(
    message: String,
    onRetry: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val glass = LocalLiquidGlassColors.current
    val cardShape = MaterialTheme.shapes.large
    Column(
        modifier = modifier
            .fillMaxWidth()
            .liquidGlassSurface(
                shape = cardShape,
                containerColor = glass.errorGlassFill,
                borderWidth = 1.dp,
                rimColors = listOf(glass.errorRim, glass.specularRimMid, glass.errorRim),
            )
            .padding(20.dp)
            .testTag("error_state_card"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = Icons.Filled.ErrorOutline,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
            )
            Text(
                text = "Unable to Analyze Repository",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onErrorContainer,
            )
        }

        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onErrorContainer,
        )

        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Button(
                onClick = onRetry,
                modifier = Modifier.minimumInteractiveComponentSize(),
            ) {
                Icon(
                    imageVector = Icons.Filled.Refresh,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.action_retry))
            }
            OutlinedButton(
                onClick = onBack,
                modifier = Modifier.minimumInteractiveComponentSize(),
            ) {
                Text("Back")
            }
        }
    }
}
