package com.example.zeroedition.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp

/** Static skeletons avoid animation work and remain deterministic for accessibility/tests. */
@Composable private fun SkeletonLine(fraction: Float = 1f, height: Int = 16) {
    Box(Modifier.fillMaxWidth(fraction).height(height.dp)
        .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.09f), RoundedCornerShape(6.dp)))
}
@Composable fun NewsSkeletons() {
    Column(Modifier.fillMaxWidth().clearAndSetSemantics {
        contentDescription = "Cargando noticias"; progressBarRangeInfo = ProgressBarRangeInfo.Indeterminate
    }, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        repeat(3) {
            OutlinedCard(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    SkeletonLine(0.35f, 12); SkeletonLine(1f, 24); SkeletonLine(0.75f, 24)
                    SkeletonLine(1f, 14); SkeletonLine(0.6f, 14)
                    Spacer(Modifier.height(8.dp)); SkeletonLine(0.3f, 20)
                }
            }
        }
    }
}
@Composable fun ReaderSkeleton(modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(24.dp).clearAndSetSemantics {
        contentDescription = "Preparando una lectura limpia"; progressBarRangeInfo = ProgressBarRangeInfo.Indeterminate
    }, verticalArrangement = Arrangement.spacedBy(22.dp)) {
        SkeletonLine(0.4f, 14); SkeletonLine(1f, 34); SkeletonLine(0.8f, 34)
        Spacer(Modifier.height(12.dp))
        repeat(2) { Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            repeat(4) { SkeletonLine() }; SkeletonLine(0.65f)
        } }
    }
}
@OptIn(ExperimentalLayoutApi::class)
@Composable fun RecoveryBanner(title: String, body: String, action: String, onAction: () -> Unit,
    secondary: String? = null, onSecondary: () -> Unit = {}, enabled: Boolean = true,
    onDismiss: (() -> Unit)? = null) {
    Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = MaterialTheme.shapes.medium) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(Modifier.fillMaxWidth()) {
                Text(title, style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.weight(1f).semantics { heading() })
                if (onDismiss != null) IconButton(onClick = onDismiss) {
                    Icon(Icons.Outlined.Close, contentDescription = "Cerrar aviso")
                }
            }
            Text(body, style = MaterialTheme.typography.bodyMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = onAction, enabled = enabled) { Text(action) }
                if (secondary != null) TextButton(onClick = onSecondary) { Text(secondary) }
            }
        }
    }
}
