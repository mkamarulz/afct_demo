package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AttachMoney
import androidx.compose.material.icons.filled.ConfirmationNumber
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.AfcCryptoEngine
import com.example.domain.FareMode
import com.example.domain.GateDecision
import com.example.domain.TripDirection
import com.example.domain.formatCents
import com.example.ui.AfcUiState
import com.example.ui.theme.GateApproved
import com.example.ui.theme.GateDenied
import com.example.ui.theme.MonoFontFamily

@Composable
fun AdminScreen(
    uiState: AfcUiState,
    onUpdateFareMode: (FareMode) -> Unit,
    onUpdateFareConfig: (
        flatFareCents: Long,
        baseZoneFareCents: Long,
        perExtraZoneCents: Long,
        perStopCents: Long,
        qrValiditySeconds: Int
    ) -> Unit,
    onResetDemoData: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showResetDialog by remember { mutableStateOf(false) }
    var txFilter by remember { mutableIntStateOf(0) } // 0=All, 1=Approved, 2=Declined, 3=Top-Up

    val totalRevenueCents = remember(uiState.transactions) {
        uiState.transactions
            .filter { it.status == GateDecision.APPROVED.name && it.direction != TripDirection.TOP_UP.name }
            .sumOf { it.amountCents }
    }
    val approvedCount = remember(uiState.transactions) {
        uiState.transactions.count {
            it.status == GateDecision.APPROVED.name && it.direction != TripDirection.TOP_UP.name
        }
    }
    val declinedCount = remember(uiState.transactions) {
        uiState.transactions.count {
            it.status != GateDecision.APPROVED.name && it.direction != TripDirection.TOP_UP.name
        }
    }
    val activeRidersCount = remember(uiState.passengers) {
        uiState.passengers.count { it.activeTripStationCode != null }
    }

    val filteredTransactions = remember(uiState.transactions, txFilter) {
        when (txFilter) {
            1 -> uiState.transactions.filter {
                it.status == GateDecision.APPROVED.name && it.direction != TripDirection.TOP_UP.name
            }
            2 -> uiState.transactions.filter { it.status != GateDecision.APPROVED.name }
            3 -> uiState.transactions.filter { it.direction == TripDirection.TOP_UP.name }
            else -> uiState.transactions
        }
    }

    if (showResetDialog) {
        AlertDialog(
            onDismissRequest = { showResetDialog = false },
            title = { Text("Reset Classroom Demo Data?") },
            text = {
                Text(
                    "This restores the 3 sample passengers (Maya, Arjun, Elena), default zone fare rules, and clears custom transactions."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showResetDialog = false
                        onResetDemoData()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = GateDenied)
                ) {
                    Text("Reset & Seed")
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 1. Telemetry KPIs
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Fleet & Revenue Telemetry",
                            style = MaterialTheme.typography.titleLarge
                        )
                        OutlinedButton(
                            onClick = { showResetDialog = true },
                            modifier = Modifier.testTag("admin_reset_demo_button")
                        ) {
                            Icon(Icons.Default.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Reset Demo")
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        MetricCard(
                            label = "Fare Revenue",
                            value = formatCents(totalRevenueCents),
                            accent = MaterialTheme.colorScheme.secondary,
                            icon = Icons.Default.AttachMoney,
                            modifier = Modifier.weight(1f)
                        )
                        MetricCard(
                            label = "Gate Approved",
                            value = "$approvedCount",
                            accent = GateApproved,
                            icon = Icons.Default.ConfirmationNumber,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        MetricCard(
                            label = "Gate Denied",
                            value = "$declinedCount",
                            accent = GateDenied,
                            icon = Icons.Default.Tune,
                            modifier = Modifier.weight(1f)
                        )
                        MetricCard(
                            label = "In Transit Now",
                            value = "$activeRidersCount",
                            accent = MaterialTheme.colorScheme.tertiary,
                            icon = Icons.Default.Route,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // 2. Fare Rule Configuration Card
            uiState.fareRules?.let { rules ->
                item {
                    val activeMode = runCatching { FareMode.valueOf(rules.fareMode) }.getOrDefault(FareMode.ZONE_BASED)
                    Card(
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = "Tariff & Fare Rule Engine",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FareMode.entries.forEach { mode ->
                                    FilterChip(
                                        selected = mode == activeMode,
                                        onClick = { onUpdateFareMode(mode) },
                                        label = { Text(mode.label) },
                                        modifier = Modifier.testTag("fare_mode_${mode.name}")
                                    )
                                }
                            }
                            Text(
                                text = activeMode.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))

                            FareStepperRow(
                                label = "Flat Boarding Fare",
                                valueLabel = formatCents(rules.flatFareCents),
                                onDecrease = {
                                    onUpdateFareConfig(
                                        rules.flatFareCents - 25L,
                                        rules.baseZoneFareCents,
                                        rules.perExtraZoneCents,
                                        rules.perStopCents,
                                        rules.qrValiditySeconds
                                    )
                                },
                                onIncrease = {
                                    onUpdateFareConfig(
                                        rules.flatFareCents + 25L,
                                        rules.baseZoneFareCents,
                                        rules.perExtraZoneCents,
                                        rules.perStopCents,
                                        rules.qrValiditySeconds
                                    )
                                }
                            )
                            FareStepperRow(
                                label = "Base Zone / Entry Fare",
                                valueLabel = formatCents(rules.baseZoneFareCents),
                                onDecrease = {
                                    onUpdateFareConfig(
                                        rules.flatFareCents,
                                        rules.baseZoneFareCents - 20L,
                                        rules.perExtraZoneCents,
                                        rules.perStopCents,
                                        rules.qrValiditySeconds
                                    )
                                },
                                onIncrease = {
                                    onUpdateFareConfig(
                                        rules.flatFareCents,
                                        rules.baseZoneFareCents + 20L,
                                        rules.perExtraZoneCents,
                                        rules.perStopCents,
                                        rules.qrValiditySeconds
                                    )
                                }
                            )
                            FareStepperRow(
                                label = "Per-Extra-Zone Surcharge",
                                valueLabel = formatCents(rules.perExtraZoneCents),
                                onDecrease = {
                                    onUpdateFareConfig(
                                        rules.flatFareCents,
                                        rules.baseZoneFareCents,
                                        rules.perExtraZoneCents - 15L,
                                        rules.perStopCents,
                                        rules.qrValiditySeconds
                                    )
                                },
                                onIncrease = {
                                    onUpdateFareConfig(
                                        rules.flatFareCents,
                                        rules.baseZoneFareCents,
                                        rules.perExtraZoneCents + 15L,
                                        rules.perStopCents,
                                        rules.qrValiditySeconds
                                    )
                                }
                            )
                            FareStepperRow(
                                label = "Per-Stop Distance Step",
                                valueLabel = formatCents(rules.perStopCents),
                                onDecrease = {
                                    onUpdateFareConfig(
                                        rules.flatFareCents,
                                        rules.baseZoneFareCents,
                                        rules.perExtraZoneCents,
                                        rules.perStopCents - 15L,
                                        rules.qrValiditySeconds
                                    )
                                },
                                onIncrease = {
                                    onUpdateFareConfig(
                                        rules.flatFareCents,
                                        rules.baseZoneFareCents,
                                        rules.perExtraZoneCents,
                                        rules.perStopCents + 15L,
                                        rules.qrValiditySeconds
                                    )
                                }
                            )
                            FareStepperRow(
                                label = "Dynamic QR Lifetime",
                                valueLabel = "${rules.qrValiditySeconds}s",
                                onDecrease = {
                                    onUpdateFareConfig(
                                        rules.flatFareCents,
                                        rules.baseZoneFareCents,
                                        rules.perExtraZoneCents,
                                        rules.perStopCents,
                                        rules.qrValiditySeconds - 15
                                    )
                                },
                                onIncrease = {
                                    onUpdateFareConfig(
                                        rules.flatFareCents,
                                        rules.baseZoneFareCents,
                                        rules.perExtraZoneCents,
                                        rules.perStopCents,
                                        rules.qrValiditySeconds + 15
                                    )
                                }
                            )
                        }
                    }
                }
            }

            // 3. Transit Route & Zone Table
            item {
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Blue Campus Line • Zone & Station Table",
                            style = MaterialTheme.typography.titleMedium
                        )
                        uiState.stations.forEach { st ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${st.stopIndex + 1}. ${st.code} — ${st.name}",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                Text(
                                    text = "Zone ${st.zone}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.secondary
                                )
                            }
                        }
                    }
                }
            }

            // 4. Classroom Two-Device Setup & Architecture Guide
            item {
                ClassroomSetupGuideCard()
            }

            // 5. System-wide Transaction Log
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "System-Wide Transaction Ledger",
                        style = MaterialTheme.typography.titleLarge
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf("All", "Approved", "Declined", "Top-Ups").forEachIndexed { idx, label ->
                            FilterChip(
                                selected = txFilter == idx,
                                onClick = { txFilter = idx },
                                label = { Text(label) }
                            )
                        }
                    }
                }
            }

            items(filteredTransactions, key = { it.id }) { tx ->
                TransactionLedgerRow(tx = tx)
            }
        }
    }
}

@Composable
private fun MetricCard(
    label: String,
    value: String,
    accent: Color,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(22.dp)
            )
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun FareStepperRow(
    label: String,
    valueLabel: String,
    onDecrease: () -> Unit,
    onIncrease: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f)
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onDecrease) {
                Icon(Icons.Default.Remove, contentDescription = "Decrease $label")
            }
            Surface(
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.surfaceVariant
            ) {
                Text(
                    text = valueLabel,
                    style = MaterialTheme.typography.labelLarge,
                    fontFamily = MonoFontFamily,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
            IconButton(onClick = onIncrease) {
                Icon(Icons.Default.Add, contentDescription = "Increase $label")
            }
        }
    }
}

@Composable
private fun ClassroomSetupGuideCard() {
    var expanded by remember { mutableStateOf(false) }

    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded }
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.Info,
                    contentDescription = "Classroom testing guide",
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Classroom 2-Device Setup & Spec Notes",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = "AndroidManifest permissions, HCE AID, and live demo steps",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Icon(
                    imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = if (expanded) "Collapse guide" else "Expand guide"
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                    Text(
                        text = "1. Two-Device QR Demo: Open Passenger role on Phone A (Dynamic QR Pass). Open Validator role on Phone B, tap Start Camera, and scan Phone A's screen. Tap once for Tap-In, switch Validator station (e.g. Z1 -> Z3), refresh pass, and scan again for Tap-Out fare calculation.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        text = "2. Two-Device NFC HCE Demo: Enable NFC on both Android phones. Phone A stays on Passenger -> NFC HCE Card (serves AID ${AfcCryptoEngine.TRANSIT_AID_HEX}). Phone B switches to Validator -> NFC Reader Mode -> Arm Reader, then touch backs together.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        text = "3. Single-Device / Emulator Demo: Use 'Virtual NFC Tap' (Passenger) or 'Scan Active Pass' / 'Simulate NFC Tap' (Validator) plus the 'Simulate Expired QR' and 'Simulate Tampered Signature' toggles.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        text = "4. Manifest & Services: Declares CAMERA, NFC, and VIBRATE permissions, TransitHceService (BIND_NFC_SERVICE + HOST_APDU_SERVICE), and apduservice.xml with custom transit AID F05452414E534954.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
