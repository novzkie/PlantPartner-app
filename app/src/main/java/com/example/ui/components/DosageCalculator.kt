package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.model.AppLanguage
import com.example.ui.i18n.ResultUiStrings
import com.example.ui.i18n.resultStringsFor
import java.util.Locale

enum class DosageInputMode {
    AREA_SQM,
    PLANT_COUNT
}

enum class DoseUnit(val label: String) {
    TBSP("tbsp"),
    ML("mL"),
    GRAMS("g");

    fun localizedLabel(strings: ResultUiStrings): String = when (this) {
        TBSP -> strings.calcUnitTbsp
        ML -> "mL"
        GRAMS -> "g"
    }
}

data class DosageResult(
    val totalWaterLiters: Double,
    val totalDose: Double,
    val secondaryEquivalentText: String?,
    val sprayerLoads: Double
)

object DosageMath {
    const val DEFAULT_LITERS_PER_SQM = 0.05 // 16 L per 320 sqm standard knapsack coverage
    const val ML_PER_TBSP = 15.0

    fun compute(
        mode: DosageInputMode,
        areaSqm: Double,
        plantCount: Double,
        litersPerPlant: Double,
        labelDosePerTank: Double,
        doseUnit: DoseUnit,
        tankLiters: Double
    ): DosageResult? {
        if (labelDosePerTank <= 0.0 || tankLiters <= 0.0) return null

        val totalWater = when (mode) {
            DosageInputMode.AREA_SQM -> if (areaSqm > 0.0) areaSqm * DEFAULT_LITERS_PER_SQM else return null
            DosageInputMode.PLANT_COUNT -> if (plantCount > 0.0 && litersPerPlant > 0.0) plantCount * litersPerPlant else return null
        }

        val sprayerLoads = totalWater / tankLiters
        val totalDose = sprayerLoads * labelDosePerTank

        val secondary = when (doseUnit) {
            DoseUnit.TBSP -> String.format(Locale.US, "≈ %.0f mL", totalDose * ML_PER_TBSP)
            DoseUnit.ML -> String.format(Locale.US, "≈ %.1f tbsp", totalDose / ML_PER_TBSP)
            DoseUnit.GRAMS -> null
        }

        return DosageResult(
            totalWaterLiters = totalWater,
            totalDose = totalDose,
            secondaryEquivalentText = secondary,
            sprayerLoads = sprayerLoads
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DosageCalculatorCard(
    modifier: Modifier = Modifier,
    language: AppLanguage = AppLanguage.ENGLISH
) {
    val strings = resultStringsFor(language)
    var mode by remember { mutableStateOf(DosageInputMode.PLANT_COUNT) }
    var areaInput by remember { mutableStateOf("100") }
    var plantCountInput by remember { mutableStateOf("20") }
    var litersPerPlant by remember { mutableDoubleStateOf(0.25) }
    var waterMixOverrideInput by remember { mutableStateOf("5") }
    var useCustomWaterMix by remember { mutableStateOf(false) }
    var doseAmountInput by remember { mutableStateOf("2") }
    var tankLitersInput by remember { mutableStateOf("16") }
    var doseUnit by remember { mutableStateOf(DoseUnit.TBSP) }

    val effectiveLitersPerPlant = remember(mode, plantCountInput, litersPerPlant, waterMixOverrideInput, useCustomWaterMix) {
        val count = plantCountInput.toDoubleOrNull() ?: 0.0
        val overrideWater = waterMixOverrideInput.toDoubleOrNull() ?: 0.0
        if (mode == DosageInputMode.PLANT_COUNT && useCustomWaterMix && count > 0.0 && overrideWater > 0.0) {
            overrideWater / count
        } else {
            litersPerPlant
        }
    }

    val calculation = remember(
        mode,
        areaInput,
        plantCountInput,
        effectiveLitersPerPlant,
        doseAmountInput,
        tankLitersInput,
        doseUnit
    ) {
        DosageMath.compute(
            mode = mode,
            areaSqm = areaInput.toDoubleOrNull() ?: 0.0,
            plantCount = plantCountInput.toDoubleOrNull() ?: 0.0,
            litersPerPlant = effectiveLitersPerPlant,
            labelDosePerTank = doseAmountInput.toDoubleOrNull() ?: 0.0,
            doseUnit = doseUnit,
            tankLiters = tankLitersInput.toDoubleOrNull() ?: 0.0
        )
    }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
        focusedBorderColor = MaterialTheme.colorScheme.primary,
        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
    )

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = modifier
            .fillMaxWidth()
            .testTag("dosage_calculator_card")
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = strings.calcTitle,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = strings.calcSubtitle,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.secondary
                )
            }

            // Area (sqm) vs No. of plants Pill Toggle (matching Figma Design Kit)
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    val tabs = listOf(
                        DosageInputMode.AREA_SQM to strings.calcModeArea,
                        DosageInputMode.PLANT_COUNT to strings.calcModePlants
                    )
                    tabs.forEach { (tabMode, label) ->
                        val selected = mode == tabMode
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) MaterialTheme.colorScheme.surface else Color.Transparent,
                            shadowElevation = if (selected) 1.dp else 0.dp,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { mode = tabMode }
                                .testTag(if (tabMode == DosageInputMode.AREA_SQM) "calc_mode_area" else "calc_mode_plants")
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp)
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                    maxLines = 2
                                )
                            }
                        }
                    }
                }
            }

            if (mode == DosageInputMode.AREA_SQM) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = strings.calcAreaInput,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = areaInput,
                        onValueChange = { input ->
                            if (input.isEmpty() || input.matches(Regex("^\\d*\\.?\\d*$"))) {
                                areaInput = input
                            }
                        },
                        suffix = { Text("sqm") },
                        supportingText = { Text(strings.calcAreaSupporting) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = fieldColors,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("calc_area_field")
                    )
                }
            } else {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = strings.calcPlantsInput,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedTextField(
                            value = plantCountInput,
                            onValueChange = { input ->
                                if (input.isEmpty() || input.matches(Regex("^\\d*$"))) {
                                    plantCountInput = input
                                    if (!useCustomWaterMix) {
                                        val count = input.toDoubleOrNull() ?: 0.0
                                        waterMixOverrideInput = formatCleanNumber(count * litersPerPlant)
                                    }
                                }
                            },
                            suffix = { Text(strings.calcPlantsSuffix) },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            colors = fieldColors,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("calc_plants_field")
                        )
                    }

                    Column(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = strings.calcWaterMixInput,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedTextField(
                            value = waterMixOverrideInput,
                            onValueChange = { input ->
                                if (input.isEmpty() || input.matches(Regex("^\\d*\\.?\\d*$"))) {
                                    waterMixOverrideInput = input
                                    useCustomWaterMix = true
                                }
                            },
                            suffix = { Text("L") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            colors = fieldColors,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("calc_water_mix_field")
                        )
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = strings.calcPlantSizeLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        val sizeOptions = listOf(
                            0.10 to strings.calcSizeSmall,
                            0.25 to strings.calcSizeMed,
                            0.50 to strings.calcSizeTree
                        )
                        sizeOptions.forEach { (rate, label) ->
                            val selected = !useCustomWaterMix && litersPerPlant == rate
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    litersPerPlant = rate
                                    useCustomWaterMix = false
                                    val count = plantCountInput.toDoubleOrNull() ?: 0.0
                                    waterMixOverrideInput = formatCleanNumber(count * rate)
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                                ),
                                label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            )
                        }
                    }
                }
            }

            // Label Dose + Per Water (2-column grid matching Figma Design Kit)
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = strings.calcDoseAmount,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = doseAmountInput,
                        onValueChange = { input ->
                            if (input.isEmpty() || input.matches(Regex("^\\d*\\.?\\d*$"))) {
                                doseAmountInput = input
                            }
                        },
                        suffix = { Text(doseUnit.localizedLabel(strings)) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = fieldColors,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("calc_dose_field")
                    )
                }
                Column(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = strings.calcTankLiters,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = tankLitersInput,
                        onValueChange = { input ->
                            if (input.isEmpty() || input.matches(Regex("^\\d*\\.?\\d*$"))) {
                                tankLitersInput = input
                            }
                        },
                        suffix = { Text("L") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = fieldColors,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("calc_tank_field")
                    )
                }
            }

            // Dose Unit Selector
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                DoseUnit.entries.forEach { unit ->
                    FilterChip(
                        selected = doseUnit == unit,
                        onClick = { doseUnit = unit },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        label = { Text(unit.localizedLabel(strings)) },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("calc_unit_${unit.name.lowercase()}")
                    )
                }
            }

            // Computed Result Display
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("calc_output_box")
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = strings.calcResultTitle,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    if (calculation != null) {
                        val doseFormatted = formatCleanNumber(calculation.totalDose)
                        val waterFormatted = formatCleanNumber(calculation.totalWaterLiters)
                        val loadsFormatted = formatCleanNumber(calculation.sprayerLoads)
                        val tankFormatted = tankLitersInput.ifBlank { "16" }
                        val localizedUnit = doseUnit.localizedLabel(strings)
                        val equivText = when (doseUnit) {
                            DoseUnit.TBSP -> strings.calcEquivMl(
                                String.format(Locale.US, "%.0f", calculation.totalDose * DosageMath.ML_PER_TBSP)
                            )
                            DoseUnit.ML -> strings.calcEquivTbsp(
                                String.format(Locale.US, "%.1f", calculation.totalDose / DosageMath.ML_PER_TBSP)
                            )
                            DoseUnit.GRAMS -> null
                        }

                        Text(
                            text = buildString {
                                append("$doseFormatted $localizedUnit")
                                if (equivText != null) {
                                    append(" ($equivText)")
                                }
                                append(" · $waterFormatted L ${strings.calcWaterWord}")
                            },
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.testTag("calc_result_summary")
                        )
                        Text(
                            text = strings.calcTankEquivalent(loadsFormatted, tankFormatted),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Text(
                            text = strings.calcInvalidInput,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Mandatory Label + Agriculturist Warning
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.tertiaryContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("calc_warning_banner")
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.WarningAmber,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onTertiaryContainer,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.size(2.dp))
                    Text(
                        text = strings.calcWarningLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onTertiaryContainer
                    )
                }
            }
        }
    }
}

private fun formatCleanNumber(value: Double): String {
    if (value <= 0.0) return "0"
    return String.format(Locale.US, "%.2f", value)
        .trimEnd('0')
        .trimEnd('.')
}
