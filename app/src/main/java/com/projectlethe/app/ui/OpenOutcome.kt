package com.projectlethe.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.projectlethe.app.data.ViewOutcomeV2
import com.projectlethe.app.ui.theme.LetheAmber
import com.projectlethe.app.ui.theme.LetheBlue
import com.projectlethe.app.ui.theme.LetheMuted
import com.projectlethe.app.ui.theme.LetheRose
import com.projectlethe.app.ui.theme.LetheTeal
import com.projectlethe.app.ui.theme.LetheText

@Composable
fun ViewOutcomeCard(
    outcome: ViewOutcomeV2,
    modifier: Modifier = Modifier,
    onViewInApp: (() -> Unit)? = null
) {
    val cleanupPending = !outcome.deletionConfirmed
    LetheCard(
        modifier = modifier,
        containerColor = LetheTeal.copy(alpha = 0.06f),
        borderColor = LetheTeal.copy(alpha = 0.30f)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            StatusChip("View granted", LetheTeal, icon = Icons.Rounded.Visibility)
            StatusChip(
                if (cleanupPending) "Cleanup pending" else if (outcome.keyDestroyed) "Key destroyed" else "${outcome.viewsRemaining} left",
                if (cleanupPending) LetheRose else if (outcome.keyDestroyed) LetheAmber else LetheBlue,
                icon = Icons.Rounded.Lock
            )
        }
        Spacer(Modifier.height(10.dp))
        Text(
            "Decrypted copy ready · ${formatBytes(outcome.stats.plaintextBytes)}",
            style = MaterialTheme.typography.titleSmall,
            color = LetheText
        )
        Spacer(Modifier.height(4.dp))
        Text(
            "${outcome.maxViews - outcome.viewsRemaining} of ${outcome.maxViews} view${if (outcome.maxViews == 1L) "" else "s"} used. " +
                "Recovered ${outcome.stats.plaintextBytes} B in ${outcome.stats.chunkCount} frame(s); policy, manifest digest, manifest MAC and every per-chunk ratchet and GCM tag verified.",
            style = MaterialTheme.typography.bodySmall,
            color = LetheMuted,
            lineHeight = 18.sp
        )
        Spacer(Modifier.height(4.dp))
        Text(
            "Manifest MAC ${outcome.envelope.manifestMac.take(24)}… · session ${outcome.envelope.sessionId.joinToString("") { "%02x".format(it) }.take(16)}…",
            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace, fontSize = 11.sp),
            color = LetheMuted
        )
        if (cleanupPending) {
            Spacer(Modifier.height(10.dp))
            GlassNotice(
                text = outcome.deletionError
                    ?: "Key deletion couldn't be confirmed, so erasure isn't complete yet. Retry cleanup before treating the key as destroyed.",
                tint = LetheRose,
                icon = Icons.Rounded.Lock
            )
        }
        if (onViewInApp != null && outcome.openedFile != null) {
            Spacer(Modifier.height(12.dp))
            PillButton(
                text = "View in Lethe",
                onClick = onViewInApp,
                icon = Icons.Rounded.Visibility,
                modifier = Modifier.fillMaxWidth(),
                minHeight = 50.dp
            )
        }
        Spacer(Modifier.height(10.dp))
        Text(
            "The decrypted copy opens only inside Lethe and is removed from the app cache when you close the viewer. On the final permitted view, the package key is destroyed; the ciphertext that remains is unreadable.",
            style = MaterialTheme.typography.bodySmall,
            color = LetheMuted,
            lineHeight = 18.sp
        )
    }
}

@Composable
fun OpenDeniedCard(message: String, modifier: Modifier = Modifier) {
    LetheCard(
        modifier = modifier,
        containerColor = LetheAmber.copy(alpha = 0.07f),
        borderColor = LetheAmber.copy(alpha = 0.30f)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            val iconShape = RoundedCornerShape(14.dp)
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(iconShape)
                    .background(LetheAmber.copy(alpha = 0.16f), iconShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.Block, contentDescription = null, tint = LetheAmber, modifier = Modifier.size(20.dp))
            }
            Text("Access denied", style = MaterialTheme.typography.titleMedium, color = LetheAmber)
        }
        Spacer(Modifier.height(10.dp))
        Text(
            message,
            style = MaterialTheme.typography.bodyMedium,
            color = LetheText,
            lineHeight = 21.sp
        )
        Spacer(Modifier.height(8.dp))
        Text(
            "The package key is gone: the in-memory buffer was zeroed, the wrapped key slot was removed and its per-package Keystore wrapping key was deleted. The ciphertext that remains is unreadable.",
            style = MaterialTheme.typography.bodySmall,
            color = LetheMuted,
            lineHeight = 18.sp
        )
    }
}

@Composable
fun OpenErrorCard(
    message: String,
    modifier: Modifier = Modifier,
    title: String = "Could not open package",
    note: String = "The gate failed closed. A view may have been consumed before a later failure; the slot remains authoritative."
) {
    LetheCard(
        modifier = modifier,
        containerColor = LetheRose.copy(alpha = 0.07f),
        borderColor = LetheRose.copy(alpha = 0.30f)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            val iconShape = RoundedCornerShape(14.dp)
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(iconShape)
                    .background(LetheRose.copy(alpha = 0.16f), iconShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = LetheRose, modifier = Modifier.size(20.dp))
            }
            Text(title, style = MaterialTheme.typography.titleMedium, color = LetheRose)
        }
        Spacer(Modifier.height(10.dp))
        Text(
            message,
            style = MaterialTheme.typography.bodyMedium,
            color = LetheText,
            lineHeight = 21.sp
        )
        Spacer(Modifier.height(6.dp))
        Text(
            note,
            style = MaterialTheme.typography.bodySmall,
            color = LetheMuted,
            lineHeight = 18.sp
        )
    }
}
