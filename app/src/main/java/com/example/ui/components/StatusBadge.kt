package com.example.ui.components

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Coronavirus
import androidx.compose.material.icons.rounded.Grass
import androidx.compose.material.icons.rounded.Spa
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.AppLanguage
import com.example.data.model.PlantStatus
import com.example.ui.i18n.resultStringsFor
import com.example.ui.theme.LocalPlantStatusColors
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

data class StatusVisuals(
    val label: String,
    val icon: ImageVector,
    val contentColor: Color,
    val containerColor: Color
)

@Composable
fun rememberStatusVisuals(
    status: PlantStatus,
    language: AppLanguage = AppLanguage.ENGLISH
): StatusVisuals {
    val statusColors = LocalPlantStatusColors.current
    val label = resultStringsFor(language).statusLabel(status)
    return when (status) {
        PlantStatus.HEALTHY -> StatusVisuals(
            label = label,
            icon = Icons.Rounded.CheckCircle,
            contentColor = statusColors.healthy,
            containerColor = statusColors.healthyContainer
        )
        PlantStatus.NUTRIENT_DEFICIENCY -> StatusVisuals(
            label = label,
            icon = Icons.Rounded.Spa,
            contentColor = statusColors.nutrient,
            containerColor = statusColors.nutrientContainer
        )
        PlantStatus.OVERWATERED -> StatusVisuals(
            label = label,
            icon = Icons.Rounded.WaterDrop,
            contentColor = statusColors.overwatered,
            containerColor = statusColors.overwateredContainer
        )
        PlantStatus.PEST -> StatusVisuals(
            label = label,
            icon = Icons.Rounded.BugReport,
            contentColor = statusColors.pest,
            containerColor = statusColors.pestContainer
        )
        PlantStatus.DISEASE -> StatusVisuals(
            label = label,
            icon = Icons.Rounded.Coronavirus,
            contentColor = statusColors.disease,
            containerColor = statusColors.diseaseContainer
        )
        PlantStatus.WEED -> StatusVisuals(
            label = label,
            icon = Icons.Rounded.Grass,
            contentColor = statusColors.weed,
            containerColor = statusColors.weedContainer
        )
        PlantStatus.INCONCLUSIVE -> StatusVisuals(
            label = label,
            icon = Icons.AutoMirrored.Rounded.HelpOutline,
            contentColor = statusColors.inconclusive,
            containerColor = statusColors.inconclusiveContainer
        )
    }
}

@Composable
fun StatusBadge(
    status: PlantStatus,
    modifier: Modifier = Modifier,
    language: AppLanguage = AppLanguage.ENGLISH
) {
    val visuals = rememberStatusVisuals(status = status, language = language)
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = visuals.containerColor
    ) {
        Text(
            text = visuals.label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = visuals.contentColor,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
        )
    }
}

fun formatScanTimestamp(millis: Long): String {
    val formatter = SimpleDateFormat("MMM d, yyyy · h:mm a", Locale.getDefault())
    return formatter.format(Date(millis))
}

fun formatShortScanDate(millis: Long): String {
    val formatter = SimpleDateFormat("MMM d, yyyy", Locale.getDefault())
    return formatter.format(Date(millis))
}

fun formatRelativeScanDate(millis: Long): String {
    val target = Calendar.getInstance().apply { timeInMillis = millis }
    val today = Calendar.getInstance()
    val yesterday = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -1) }
    return when {
        target.get(Calendar.YEAR) == today.get(Calendar.YEAR) &&
            target.get(Calendar.DAY_OF_YEAR) == today.get(Calendar.DAY_OF_YEAR) -> "Today"
        target.get(Calendar.YEAR) == yesterday.get(Calendar.YEAR) &&
            target.get(Calendar.DAY_OF_YEAR) == yesterday.get(Calendar.DAY_OF_YEAR) -> "Yesterday"
        else -> formatShortScanDate(millis)
    }
}
