package com.example.ui.screens

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Contactless
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Nfc
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.domain.AfcCryptoEngine
import com.example.domain.FareMode
import com.example.domain.TransportMedium
import com.example.domain.ValidationOutcome
import com.example.domain.formatCents
import com.example.nfc.NfcReadResult
import com.example.nfc.NfcReaderController
import com.example.ui.AfcUiState
import com.example.ui.components.ProtocolInspectorCard
import com.example.ui.components.StatusPill
import com.example.ui.theme.GateApproved
import com.example.ui.theme.GateDenied
import com.example.ui.theme.GateWarning
import com.example.ui.theme.MonoFontFamily
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import java.util.concurrent.Executors

@Composable
fun ValidatorScreen(
    uiState: AfcUiState,
    onSelectValidatorStation: (String) -> Unit,
    onQrDetected: (String) -> Unit,
    onNfcTagRead: (NfcReadResult) -> Unit,
    onNfcError: (String) -> Unit,
    onSimulateScanActivePass: (TransportMedium) -> Unit,
    onClearOutcome: () -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedModeTab by remember { mutableIntStateOf(0) } // 0 = QR Scanner, 1 = NFC Reader
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val activeStation = uiState.stations.find { it.code == uiState.activeValidatorStationCode }
    val activeFareMode = remember(uiState.fareRules?.fareMode) {
        runCatching { FareMode.valueOf(uiState.fareRules?.fareMode ?: "") }.getOrDefault(FareMode.ZONE_BASED)
    }

    // Trigger haptic cue whenever a new validation outcome arrives
    LaunchedEffect(uiState.lastValidationOutcome?.timestampMs) {
        if (uiState.lastValidationOutcome != null) {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        }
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
            // 1. Gate Terminal Header Banner
            item {
                Card(
                    shape = MaterialTheme.shapes.large,
                    elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(modifier = Modifier.fillMaxWidth()) {
                        Image(
                            painter = painterResource(id = R.drawable.img_gate_terminal_banner),
                            contentDescription = "Automated transit gate terminal",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.matchParentSize()
                        )
                        Box(
                            modifier = Modifier
                                .matchParentSize()
                                .background(
                                    Brush.horizontalGradient(
                                        colors = listOf(Color(0xEA081529), Color(0xAA0D2442))
                                    )
                                )
                        )
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(
                                        text = "GATE VALIDATOR • ${activeStation?.code ?: uiState.activeValidatorStationCode}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = Color(0xFF5EEAD4)
                                    )
                                    Text(
                                        text = activeStation?.name ?: "Innovation Hub",
                                        style = MaterialTheme.typography.headlineSmall,
                                        color = Color.White
                                    )
                                }
                                StatusPill(
                                    label = "Zone ${activeStation?.zone ?: 2}",
                                    color = Color(0xFF38BDF8)
                                )
                            }
                            Text(
                                text = "Active Tariff: ${activeFareMode.label} • ${uiState.scannerStatusMessage}",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFFCBD5E1)
                            )
                        }
                    }
                }
            }

            // 2. Gate Location Selector Chips
            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Select Validator Gate Station",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        uiState.stations.forEach { st ->
                            FilterChip(
                                selected = st.code == uiState.activeValidatorStationCode,
                                onClick = { onSelectValidatorStation(st.code) },
                                label = { Text("${st.code} • ${st.name} (Z${st.zone})") },
                                modifier = Modifier.testTag("validator_station_${st.code}")
                            )
                        }
                    }
                }
            }

            // 3. Instant Gate Open / Denied Feedback Card
            uiState.lastValidationOutcome?.let { outcome ->
                item {
                    GateFeedbackCard(
                        outcome = outcome,
                        onDismiss = onClearOutcome
                    )
                }
            }

            // 4. Reader Mode Switcher
            item {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = selectedModeTab == 0,
                        onClick = { selectedModeTab = 0 },
                        shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                        icon = { Icon(Icons.Default.QrCodeScanner, contentDescription = null) },
                        modifier = Modifier.testTag("tab_validator_qr")
                    ) {
                        Text("QR Camera Gate")
                    }
                    SegmentedButton(
                        selected = selectedModeTab == 1,
                        onClick = { selectedModeTab = 1 },
                        shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                        icon = { Icon(Icons.Default.Nfc, contentDescription = null) },
                        modifier = Modifier.testTag("tab_validator_nfc")
                    ) {
                        Text("NFC Reader Mode")
                    }
                }
            }

            if (selectedModeTab == 0) {
                item {
                    QrScannerGateCard(
                        onQrDetected = onQrDetected,
                        onSimulateQrScan = { onSimulateScanActivePass(TransportMedium.QR) }
                    )
                }
            } else {
                item {
                    NfcReaderGateCard(
                        context = context,
                        onNfcTagRead = onNfcTagRead,
                        onNfcError = onNfcError,
                        onSimulateNfcRead = { onSimulateScanActivePass(TransportMedium.NFC_HCE) }
                    )
                }
            }

            // 5. Protocol & Payload Inspector
            item {
                ProtocolInspectorCard(
                    title = "Gate Protocol & Validation Trace",
                    subtitle = "Step-by-step signature, expiry, replay nonce & fare engine audit",
                    payload = uiState.lastValidationOutcome?.payload ?: uiState.activePassPayload,
                    apduLog = uiState.apduLog,
                    validationOutcome = uiState.lastValidationOutcome,
                    initiallyExpanded = uiState.lastValidationOutcome != null
                )
            }

            // 6. Live Gate Feed
            item {
                Text(
                    text = "Recent Gate Logs",
                    style = MaterialTheme.typography.titleLarge
                )
            }

            items(uiState.transactions.take(8), key = { it.id }) { tx ->
                TransactionLedgerRow(tx = tx)
            }
        }
    }
}

@Composable
private fun GateFeedbackCard(
    outcome: ValidationOutcome,
    onDismiss: () -> Unit
) {
    val approved = outcome.decision.isApproved
    val accent = if (approved) GateApproved else GateDenied

    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = accent),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("gate_feedback_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = if (approved) Icons.Default.CheckCircle else Icons.Default.Error,
                        contentDescription = outcome.decision.title,
                        tint = Color.White,
                        modifier = Modifier.size(32.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = outcome.decision.title,
                            style = MaterialTheme.typography.headlineSmall,
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${outcome.direction.label} • ${outcome.medium.label}",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White.copy(alpha = 0.9f)
                        )
                    }
                }
                Surface(
                    shape = CircleShape,
                    color = Color.White.copy(alpha = 0.2f)
                ) {
                    Text(
                        text = if (outcome.fareChargedCents > 0) "-${formatCents(outcome.fareChargedCents)}" else "$0.00",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }

            Text(
                text = "${outcome.passengerName} • ${outcome.routeLabel}",
                style = MaterialTheme.typography.titleSmall,
                color = Color.White
            )
            Text(
                text = outcome.reason,
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.95f)
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Remaining Balance: ${formatCents(outcome.balanceAfterCents)}",
                    style = MaterialTheme.typography.labelLarge,
                    color = Color.White
                )
                OutlinedButton(
                    onClick = onDismiss,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)
                ) {
                    Text("Dismiss")
                }
            }
        }
    }
}

@Composable
private fun QrScannerGateCard(
    onQrDetected: (String) -> Unit,
    onSimulateQrScan: () -> Unit
) {
    val context = LocalContext.current
    var cameraEnabled by remember { mutableStateOf(false) }
    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
        if (granted) {
            cameraEnabled = true
        }
    }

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
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "CameraX + ML Kit QR Gate",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = "Point camera at a Passenger phone QR code or test with simulator",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                StatusPill(
                    label = if (cameraEnabled && hasCameraPermission) "LIVE CAM" else "STANDBY",
                    color = if (cameraEnabled && hasCameraPermission) GateApproved else MaterialTheme.colorScheme.tertiary
                )
            }

            if (cameraEnabled && hasCameraPermission) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(260.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color.Black)
                ) {
                    CameraQrPreview(
                        onQrCodeDetected = onQrDetected,
                        modifier = Modifier.matchParentSize()
                    )
                    Box(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .size(170.dp)
                            .border(2.dp, Color(0xFF00E5FF), RoundedCornerShape(16.dp))
                    )
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(170.dp)
                ) {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.CameraAlt,
                            contentDescription = "QR Scanner standby",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(42.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = if (hasCameraPermission) {
                                "Tap Start Camera Scanner for live 2-device QR validation"
                            } else {
                                "Camera permission required to scan physical QR screens"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        if (!hasCameraPermission) {
                            permissionLauncher.launch(Manifest.permission.CAMERA)
                        } else {
                            cameraEnabled = !cameraEnabled
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("toggle_camera_scanner_button")
                ) {
                    Icon(Icons.Default.QrCodeScanner, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (cameraEnabled && hasCameraPermission) "Stop Camera" else "Start Camera")
                }

                Button(
                    onClick = onSimulateQrScan,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary),
                    modifier = Modifier
                        .weight(1.2f)
                        .testTag("simulate_qr_scan_button")
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Scan Active Pass")
                }
            }
        }
    }
}

@OptIn(ExperimentalGetImage::class)
@Composable
private fun CameraQrPreview(
    onQrCodeDetected: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val executor = remember { Executors.newSingleThreadExecutor() }
    val barcodeScanner = remember {
        BarcodeScanning.getClient(
            BarcodeScannerOptions.Builder()
                .setBarcodeFormats(Barcode.FORMAT_QR_CODE)
                .build()
        )
    }

    DisposableEffect(Unit) {
        onDispose {
            executor.shutdown()
            barcodeScanner.close()
        }
    }

    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            val previewView = PreviewView(ctx)
            val cameraProviderFuture = ProcessCameraProvider.getInstance(ctx)
            cameraProviderFuture.addListener({
                runCatching {
                    val cameraProvider = cameraProviderFuture.get()
                    val preview = Preview.Builder().build().also {
                        it.surfaceProvider = previewView.surfaceProvider
                    }
                    val imageAnalysis = ImageAnalysis.Builder()
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .build()

                    imageAnalysis.setAnalyzer(executor) { imageProxy ->
                        val mediaImage = imageProxy.image
                        if (mediaImage != null) {
                            val inputImage = InputImage.fromMediaImage(
                                mediaImage,
                                imageProxy.imageInfo.rotationDegrees
                            )
                            barcodeScanner.process(inputImage)
                                .addOnSuccessListener { barcodes ->
                                    val raw = barcodes.firstOrNull()?.rawValue
                                    if (!raw.isNullOrBlank()) {
                                        onQrCodeDetected(raw)
                                    }
                                }
                                .addOnCompleteListener {
                                    imageProxy.close()
                                }
                        } else {
                            imageProxy.close()
                        }
                    }

                    cameraProvider.unbindAll()
                    cameraProvider.bindToLifecycle(
                        lifecycleOwner,
                        CameraSelector.DEFAULT_BACK_CAMERA,
                        preview,
                        imageAnalysis
                    )
                }
            }, ContextCompat.getMainExecutor(context))
            previewView
        }
    )
}

@Composable
private fun NfcReaderGateCard(
    context: Context,
    onNfcTagRead: (NfcReadResult) -> Unit,
    onNfcError: (String) -> Unit,
    onSimulateNfcRead: () -> Unit
) {
    val activity = remember(context) { context.findActivity() }
    val hasNfc = remember(activity) { activity != null && NfcReaderController.isNfcSupported(activity) }
    val isNfcOn = remember(activity) { activity != null && NfcReaderController.isNfcEnabled(activity) }
    var readerArmed by remember { mutableStateOf(false) }

    DisposableEffect(activity, readerArmed) {
        if (activity != null && readerArmed && isNfcOn) {
            NfcReaderController.enableReaderMode(
                activity = activity,
                onTagRead = onNfcTagRead,
                onError = onNfcError
            )
        }
        onDispose {
            if (activity != null) {
                NfcReaderController.disableReaderMode(activity)
            }
        }
    }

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
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "NFC Reader Mode (ISO-DEP / NDEF)",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = "Selects AID ${AfcCryptoEngine.TRANSIT_AID_HEX} & reads smartcard",
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = MonoFontFamily,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                StatusPill(
                    label = when {
                        !hasNfc -> "NO RADIO"
                        readerArmed && isNfcOn -> "LISTENING"
                        else -> "IDLE"
                    },
                    color = when {
                        !hasNfc -> GateWarning
                        readerArmed && isNfcOn -> GateApproved
                        else -> MaterialTheme.colorScheme.tertiary
                    }
                )
            }

            Box(
                modifier = Modifier
                    .size(132.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Sensors,
                    contentDescription = "NFC Reader pad",
                    tint = if (readerArmed && isNfcOn) GateApproved else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(56.dp)
                )
            }

            Text(
                text = when {
                    !hasNfc -> "No NFC hardware found on this device. Use Virtual NFC Tap below to test ISO 7816-4 APDU validation."
                    !isNfcOn -> "NFC is turned off in system settings. Turn NFC on to tap another phone or smartcard."
                    readerArmed -> "Reader Mode Active: Tap Passenger device (HCE) or physical NFC transit card now."
                    else -> "Arm NFC Reader Mode to poll for ISO-DEP HCE passes and NDEF tags."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = { readerArmed = !readerArmed },
                    enabled = hasNfc && isNfcOn,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("toggle_nfc_reader_button")
                ) {
                    Icon(Icons.Default.Nfc, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (readerArmed) "Disarm Reader" else "Arm Reader")
                }

                Button(
                    onClick = onSimulateNfcRead,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary),
                    modifier = Modifier
                        .weight(1.2f)
                        .testTag("simulate_nfc_read_button")
                ) {
                    Icon(Icons.Default.Contactless, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Simulate NFC Tap")
                }
            }
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
