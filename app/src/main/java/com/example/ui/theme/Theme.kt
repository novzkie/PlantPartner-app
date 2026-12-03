package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

@Immutable
data class PlantStatusColors(
    val healthy: Color,
    val healthyContainer: Color,
    val nutrient: Color,
    val nutrientContainer: Color,
    val overwatered: Color,
    val overwateredContainer: Color,
    val pest: Color,
    val pestContainer: Color,
    val disease: Color,
    val diseaseContainer: Color,
    val weed: Color,
    val weedContainer: Color,
    val inconclusive: Color,
    val inconclusiveContainer: Color
)

private val LightPlantStatusColors = PlantStatusColors(
    healthy = StatusHealthyLight,
    healthyContainer = StatusHealthyContainerLight,
    nutrient = StatusNutrientLight,
    nutrientContainer = StatusNutrientContainerLight,
    overwatered = StatusOverwateredLight,
    overwateredContainer = StatusOverwateredContainerLight,
    pest = StatusPestLight,
    pestContainer = StatusPestContainerLight,
    disease = StatusDiseaseLight,
    diseaseContainer = StatusDiseaseContainerLight,
    weed = StatusWeedLight,
    weedContainer = StatusWeedContainerLight,
    inconclusive = StatusInconclusiveLight,
    inconclusiveContainer = StatusInconclusiveContainerLight
)

private val DarkPlantStatusColors = PlantStatusColors(
    healthy = StatusHealthyDark,
    healthyContainer = StatusHealthyContainerDark,
    nutrient = StatusNutrientDark,
    nutrientContainer = StatusNutrientContainerDark,
    overwatered = StatusOverwateredDark,
    overwateredContainer = StatusOverwateredContainerDark,
    pest = StatusPestDark,
    pestContainer = StatusPestContainerDark,
    disease = StatusDiseaseDark,
    diseaseContainer = StatusDiseaseContainerDark,
    weed = StatusWeedDark,
    weedContainer = StatusWeedContainerDark,
    inconclusive = StatusInconclusiveDark,
    inconclusiveContainer = StatusInconclusiveContainerDark
)

val LocalPlantStatusColors = staticCompositionLocalOf { LightPlantStatusColors }

private val DarkColorScheme = darkColorScheme(
    primary = DarkSproutPrimary,
    onPrimary = DarkOnPrimary,
    primaryContainer = DarkPrimaryContainer,
    onPrimaryContainer = DarkOnPrimaryContainer,
    secondary = DarkTerracottaSecondary,
    onSecondary = DarkOnSecondary,
    secondaryContainer = DarkSecondaryContainer,
    onSecondaryContainer = DarkOnSecondaryContainer,
    tertiary = DarkHarvestTertiary,
    onTertiary = DarkOnTertiary,
    tertiaryContainer = DarkTertiaryContainer,
    onTertiaryContainer = DarkOnTertiaryContainer,
    background = DarkBackground,
    onBackground = DarkOnBackground,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkOnSurfaceVariant,
    surfaceContainer = DarkSurfaceContainer,
    surfaceContainerHigh = DarkSurfaceContainerHigh,
    outline = DarkOutline,
    outlineVariant = DarkOutlineVariant
)

private val LightColorScheme = lightColorScheme(
    primary = ForestPrimary,
    onPrimary = ForestOnPrimary,
    primaryContainer = SagePrimaryContainer,
    onPrimaryContainer = ForestOnPrimaryContainer,
    inversePrimary = LightGreenAccent,
    secondary = TerracottaSecondary,
    onSecondary = TerracottaOnSecondary,
    secondaryContainer = SandSecondaryContainer,
    onSecondaryContainer = TerracottaOnSecondaryContainer,
    tertiary = HarvestTertiary,
    onTertiary = HarvestOnTertiary,
    tertiaryContainer = SunTertiaryContainer,
    onTertiaryContainer = HarvestOnTertiaryContainer,
    error = ErrorCrimson,
    onError = ErrorOnCrimson,
    errorContainer = ErrorContainerLight,
    onErrorContainer = OnErrorContainerLight,
    background = BotanicalBackground,
    onBackground = BotanicalOnBackground,
    surface = BotanicalSurface,
    onSurface = BotanicalOnSurface,
    surfaceVariant = BotanicalSurfaceVariant,
    onSurfaceVariant = BotanicalOnSurfaceVariant,
    surfaceContainer = BotanicalSurfaceContainer,
    surfaceContainerHigh = BotanicalSurfaceContainerHigh,
    outline = BotanicalOutline,
    outlineVariant = BotanicalOutlineVariant
)

val PlantDocShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun PlantDocTheme(
    darkTheme: Boolean = false,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }

    val statusColors = if (darkTheme) DarkPlantStatusColors else LightPlantStatusColors

    CompositionLocalProvider(LocalPlantStatusColors provides statusColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            shapes = PlantDocShapes,
            content = content
        )
    }
}
