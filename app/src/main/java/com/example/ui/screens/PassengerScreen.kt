package com.example.ui.screens

import android.nfc.NfcAdapter
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Contactless
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material.icons.outlined.Train
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.StationEntity
import com.example.data.local.TransactionEntity
import com.example.data.local.UserAccountEntity
import com.example.domain.AfcCryptoEngine
import com.example.domain.GateDecision
import com.example.domain.formatCents
import com.example.ui.AfcUiState
import com.example.ui.components.ProtocolInspectorCard
import com.example.ui.components.QrCodeImage
import com.example.ui.components.StatusPill
import com.example.ui.theme.GateApproved
import com.example.ui.theme.GateDenied
import com.example.ui.theme.GateWarning
import com.example.ui.theme.MonoFontFamily
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun PassengerScreen(
    uiState: AfcUiState,
    onSelectPassenger: (String) -> Unit,
    onSelectOriginStation: (String) -> Unit,
    onTopUp: (Long) -> Unit,
    onRefreshPass: () -> Unit,
    onToggleExpired: (Boolean) -> Unit,
    onToggleTampered: (Boolean) -> Unit,
    onToggleHceEnabled: (Boolean) -> Unit,
    onSimulateVirtualNfcTap: () -> Unit,
    onDismissOutcome: () -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedPassTab by remember { mutableIntStateOf(0) } // 0 = QR, 1 = NFC HCE
    val activePassenger = uiState.activePassenger
    val passengerTransactions = remember(uiState.transactions, activePassenger?.userId) {
        if (activePassenger == null) emptyList()
        else uiState.transactions.filter { it.userId == activePassenger.userId }
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 1. Passenger Demo Account Switcher
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Active Passenger Account",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        uiState.passengers.forEach { passenger ->
                            val selected = passenger.userId == activePassenger?.userId
                            FilterChip(
                                selected = selected,
                                onClick = { onSelectPassenger(passenger.userId) },
                                label = {
                                    Text("${passenger.displayName} (${formatCents(passenger.balanceCents)})")
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Default.CreditCard,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                },
                                modifier = Modifier.testTag("passenger_chip_${passenger.userId}")
                            )
                        }
                    }
                }
            }

            // 2. Smartcard Wallet Hero Card
            if (activePassenger != null) {
                item {
                    SmartcardWalletCard(
                        passenger = activePassenger,
                        onTopUp = onTopUp
                    )
                }
            }

            // 3. Feedback Banner if a virtual NFC tap was triggered from Passenger view
            uiState.lastValidationOutcome?.let { outcome ->
                item {
                    val isApproved = outcome.decision.isApproved
                    val accent = if (isApproved) GateApproved else GateDenied
                    Card(
                        colors = CardDefaults.cardColors(containerColor = accent.copy(alpha = 0.12f)),
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (isApproved) Icons.Default.CheckCircle else Icons.Default.Error,
                                contentDescription = outcome.decision.title,
                                tint = accent,
                                modifier = Modifier.size(28.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${outcome.decision.title} • ${outcome.direction.label}",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = accent
                                )
                                Text(
                                    text = outcome.reason,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            OutlinedButton(
                                onClick = onDismissOutcome,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text("Clear")
                            }
                        }
                    }
                }
            }

            // 4. Pass Presentation Mode (QR vs NFC HCE)
            item {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = selectedPassTab == 0,
                        onClick = { selectedPassTab = 0 },
                        shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                        icon = { Icon(Icons.Default.QrCode2, contentDescription = null) },
                        modifier = Modifier.testTag("tab_passenger_qr")
                    ) {
                        Text("Dynamic QR Pass")
                    }
                    SegmentedButton(
                        selected = selectedPassTab == 1,
                        onClick = { selectedPassTab = 1 },
                        shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                        icon = { Icon(Icons.Default.Contactless, contentDescription = null) },
                        modifier = Modifier.testTag("tab_passenger_nfc")
                    ) {
                        Text("NFC HCE Card")
                    }
                }
            }

            if (selectedPassTab == 0) {
                item {
                    PassengerQrPassCard(
                        uiState = uiState,
                        stations = uiState.stations,
                        onSelectOriginStation = onSelectOriginStation,
                        onRefreshPass = onRefreshPass,
                        onToggleExpired = onToggleExpired,
                        onToggleTampered = onToggleTampered
                    )
                }
            } else {
                item {
                    PassengerNfcHceCard(
                        uiState = uiState,
                        onToggleHceEnabled = onToggleHceEnabled,
                        onRefreshPass = onRefreshPass,
                        onSimulateVirtualTap = onSimulateVirtualNfcTap
                    )
                }
            }

            // 5. Protocol & Payload Inspector
            item {
                ProtocolInspectorCard(
                    title = "Protocol & Payload Inspector",
                    subtitle = if (selectedPassTab == 0) {
                        "Inspect signed JSON ticket, HMAC-SHA256 & replay nonce"
                    } else {
                        "Inspect ISO 7816-4 APDU frames, AID F05452414E534954 & NDEF"
                    },
                    payload = uiState.activePassPayload,
                    apduLog = uiState.apduLog,
                    validationOutcome = uiState.lastValidationOutcome
                )
            }

            // 6. Passenger Fare Ledger
            item {
                Text(
                    text = "E-Wallet & Fare Ledger",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }

            if (passengerTransactions.isEmpty()) {
                item {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Train,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(36.dp)
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "No fare events yet for this passenger.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                items(passengerTransactions, key = { it.id }) { tx ->
                    TransactionLedgerRow(tx = tx)
                }
            }
        }
    }
}

@Composable
private fun SmartcardWalletCard(
    passenger: UserAccountEntity,
    onTopUp: (Long) -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Image(
                painter = painterResource(id = R.drawable.img_transit_card_bg),
                contentDescription = "Contactless smart card artwork",
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize()
            )
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color(0xCC07152B),
                                Color(0xEB0B1D3A)
                            )
                        )
                    )
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = passenger.displayName,
                            style = MaterialTheme.typography.titleLarge,
                            color = Color.White
                        )
                        Text(
                            text = "${passenger.universityId} • UID ${passenger.cardUid}",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = MonoFontFamily,
                            color = Color(0xFF93C5FD)
                        )
                    }
                    Surface(
                        shape = CircleShape,
                        color = if (passenger.activeTripStationCode != null) {
                            Color(0xFF00BFA5).copy(alpha = 0.25f)
                        } else {
                            Color.White.copy(alpha = 0.14f)
                        }
                    ) {
                        Text(
                            text = if (passenger.activeTripStationCode != null) {
                                "IN TRANSIT • ${passenger.activeTripStationCode}"
                            } else {
                                "READY TO BOARD"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = if (passenger.activeTripStationCode != null) Color(0xFF5EEAD4) else Color.White,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom
                ) {
                    Column {
                        Text(
                            text = "E-WALLET BALANCE",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color(0xFF94A3B8)
                        )
                        Text(
                            text = formatCents(passenger.balanceCents),
                            style = MaterialTheme.typography.displaySmall,
                            color = Color.White,
                            modifier = Modifier.testTag("wallet_balance_text")
                        )
                    }
                    Icon(
                        imageVector = Icons.Default.AccountBalanceWallet,
                        contentDescription = null,
                        tint = Color(0xFF38BDF8),
                        modifier = Modifier.size(32.dp)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(500L to "+$5", 1000L to "+$10", 2000L to "+$20").forEach { (cents, label) ->
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onTopUp(cents) }
                                .testTag("topup_$cents"),
                            color = Color.White.copy(alpha = 0.14f)
                        ) {
                            Row(
                                modifier = Modifier.padding(vertical = 10.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Add,
                                    contentDescription = "Top up $label",
                                    tint = Color(0xFF5EEAD4),
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = Color.White
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PassengerQrPassCard(
    uiState: AfcUiState,
    stations: List<StationEntity>,
    onSelectOriginStation: (String) -> Unit,
    onRefreshPass: () -> Unit,
    onToggleExpired: (Boolean) -> Unit,
    onToggleTampered: (Boolean) -> Unit
) {
    val payload = uiState.activePassPayload
    val totalWindow = (uiState.fareRules?.qrValiditySeconds ?: 45).coerceAtLeast(1)
    val remaining = uiState.passRemainingSeconds
    val isExpired = remaining <= 0L
    val progress = (remaining.toFloat() / totalWindow.toFloat()).coerceIn(0f, 1f)

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Dynamic Transit QR Pass",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = "Single-use nonce + HMAC-SHA256 signed token",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                StatusPill(
                    label = when {
                        uiState.simulateTampered -> "TAMPERED"
                        isExpired -> "EXPIRED"
                        else -> "${remaining}s LIVE"
                    },
                    color = when {
                        uiState.simulateTampered || isExpired -> GateDenied
                        remaining <= 10 -> GateWarning
                        else -> GateApproved
                    }
                )
            }

            // Origin station chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                stations.forEach { st ->
                    FilterChip(
                        selected = st.code == uiState.selectedOriginStationCode,
                        onClick = { onSelectOriginStation(st.code) },
                        label = { Text("${st.code} (Z${st.zone})") }
                    )
                }
            }

            if (payload != null) {
                val qrJson = remember(payload) { AfcCryptoEngine.encodeCompactJson(payload) }
                QrCodeImage(
                    content = qrJson,
                    sizeDp = 220.dp,
                    modifier = Modifier.testTag("passenger_qr_image")
                )
                Text(
                    text = "Ticket ${payload.ticketId} • Nonce ${payload.nonce}",
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = MonoFontFamily,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(CircleShape),
                color = when {
                    isExpired -> GateDenied
                    remaining <= 10 -> GateWarning
                    else -> MaterialTheme.colorScheme.secondary
                }
            )

            // Classroom Demo Tamper / Expiry Toggles
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.WarningAmber,
                            contentDescription = null,
                            tint = GateWarning,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Classroom Security Fault Injection",
                            style = MaterialTheme.typography.titleSmall
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Simulate Expired QR Token",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Switch(
                            checked = uiState.simulateExpired,
                            onCheckedChange = onToggleExpired,
                            modifier = Modifier.testTag("toggle_simulate_expired")
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Simulate Tampered HMAC Signature",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Switch(
                            checked = uiState.simulateTampered,
                            onCheckedChange = onToggleTampered,
                            modifier = Modifier.testTag("toggle_simulate_tampered")
                        )
                    }
                }
            }

            Button(
                onClick = onRefreshPass,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("refresh_qr_button")
            ) {
                Icon(Icons.Default.Refresh, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Generate Fresh Dynamic Pass")
            }
        }
    }
}

@Composable
private fun PassengerNfcHceCard(
    uiState: AfcUiState,
    onToggleHceEnabled: (Boolean) -> Unit,
    onRefreshPass: () -> Unit,
    onSimulateVirtualTap: () -> Unit
) {
    val context = LocalContext.current
    val nfcAdapter = remember(context) { NfcAdapter.getDefaultAdapter(context) }
    val hasNfcHardware = nfcAdapter != null
    val isNfcEnabled = nfcAdapter?.isEnabled == true

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "NFC Host Card Emulation (HCE)",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = "ISO 7816-4 AID: ${AfcCryptoEngine.TRANSIT_AID_HEX}",
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = MonoFontFamily,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                StatusPill(
                    label = if (uiState.hceEnabled) "HCE ACTIVE" else "PAUSED",
                    color = if (uiState.hceEnabled) GateApproved else GateWarning
                )
            }

            // Contactless Tap Graphic
            Box(
                modifier = Modifier
                    .size(148.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                MaterialTheme.colorScheme.secondary.copy(alpha = 0.28f),
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.12f)
                            )
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Sensors,
                    contentDescription = "NFC contactless field active",
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(64.dp)
                )
            }

            Text(
                text = when {
                    !hasNfcHardware -> "No NFC radio detected on this device/emulator. Use Virtual NFC Tap Simulator below for single-device or classroom projection demos."
                    !isNfcEnabled -> "NFC hardware present, but NFC is turned off in Android Settings. Enable NFC to tap against a second Validator phone."
                    else -> "NFC Ready: Hold the back of this phone against the Validator device running NFC Reader Mode."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Allow HCE Service Responses",
                    style = MaterialTheme.typography.bodyMedium
                )
                Switch(
                    checked = uiState.hceEnabled,
                    onCheckedChange = onToggleHceEnabled,
                    modifier = Modifier.testTag("toggle_hce_enabled")
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onRefreshPass,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Rotate Nonce")
                }
                if (!com.example.BuildConfig.PASSENGER_ONLY) {
                    Button(
                        onClick = onSimulateVirtualTap,
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary),
                        modifier = Modifier
                            .weight(1.3f)
                            .testTag("virtual_nfc_tap_button")
                    ) {
                        Icon(Icons.Default.Contactless, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Virtual NFC Tap")
                    }
                }
            }
        }
    }
}

@Composable
fun TransactionLedgerRow(tx: TransactionEntity) {
    val statusDecision = runCatching { GateDecision.valueOf(tx.status) }.getOrNull()
    val isTopUp = tx.direction == "TOP_UP"
    val accent = when {
        isTopUp -> MaterialTheme.colorScheme.tertiary
        statusDecision?.isApproved == true -> GateApproved
        else -> GateDenied
    }
    val formatter = remember { SimpleDateFormat("HH:mm:ss", Locale.US) }
    val timeStr = remember(tx.timestampMs) { formatter.format(Date(tx.timestampMs)) }

    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(accent.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (tx.medium.startsWith("NFC")) Icons.Default.Contactless else Icons.Default.QrCode2,
                    contentDescription = tx.medium,
                    tint = accent,
                    modifier = Modifier.size(22.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${tx.direction} • ${tx.passengerName}",
                    style = MaterialTheme.typography.titleSmall
                )
                Text(
                    text = tx.routeDescription,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "$timeStr • ${tx.medium} • ${statusDecision?.title ?: tx.status}",
                    style = MaterialTheme.typography.labelSmall,
                    color = accent
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                val amountLabel = when {
                    isTopUp -> "+${formatCents(tx.amountCents)}"
                    tx.amountCents > 0 -> "-${formatCents(tx.amountCents)}"
                    else -> "$0.00"
                }
                Text(
                    text = amountLabel,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = accent
                )
                Text(
                    text = "Bal ${formatCents(tx.balanceAfterCents)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
