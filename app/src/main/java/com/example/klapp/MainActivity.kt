package com.example.klapp

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import com.example.klapp.ui.theme.KLappTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

// ─── Activity ─────────────────────────────────────────────────────────────────

class MainActivity : ComponentActivity() {
    private var udpSocket: DatagramSocket? = null
    private var esp32IP = "192.168.4.1"
    private val esp32Port = 9999

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            KLappTheme {
                Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
                    ControlScreen(
                        modifier = Modifier.padding(innerPadding),
                        onSendCommand = { command -> sendUDP(command) },
                        onIPChange    = { ip -> esp32IP = ip }
                    )
                }
            }
        }
    }

    /** Send a UDP datagram to the ESP32 on a background thread. */
    private fun sendUDP(command: String) {
        GlobalScope.launch(Dispatchers.IO) {
            try {
                if (udpSocket == null) udpSocket = DatagramSocket()
                val address = InetAddress.getByName(esp32IP)
                val data    = command.toByteArray()
                udpSocket?.send(DatagramPacket(data, data.size, address, esp32Port))
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        udpSocket?.close()
    }
}

// ─── Reusable Components ───────────────────────────────────────────────────────

/**
 * A large, hold-to-activate button.
 * Calls [onHold] on finger-down and [onRelease] on finger-up/cancel.
 */
@Composable
fun HoldButton(
    label: String,
    color: Color = Color(0xFF1565C0),
    pressColor: Color = Color(0xFF00C853),
    modifier: Modifier = Modifier,
    onHold: () -> Unit,
    onRelease: () -> Unit
) {
    var isPressed by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(if (isPressed) pressColor else color)
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    isPressed = true
                    onHold()
                    // Wait until all pointers lifted
                    do {
                        val event = awaitPointerEvent()
                    } while (event.changes.any { it.pressed })
                    isPressed = false
                    onRelease()
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text  = label,
            fontSize   = 22.sp,
            fontWeight = FontWeight.Bold,
            color      = Color.White,
            textAlign  = TextAlign.Center
        )
    }
}

/**
 * A circular joystick pad.
 *
 * Reports normalised (x, y) values in the range −1..1:
 *   • x: left = −1, right = +1
 *   • y: down = −1, up    = +1  (screen-Y is inverted so "up" feels natural)
 *
 * When the finger is lifted, (0, 0) is reported and the thumb snaps back to centre.
 */
@Composable
fun JoystickPad(
    modifier: Modifier = Modifier,
    thumbColor: Color  = Color(0xFF29B6F6),
    onMove: (x: Float, y: Float) -> Unit
) {
    var thumbOffset by remember { mutableStateOf(Offset.Zero) }
    var padRadius   by remember { mutableFloatStateOf(1f) }

    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(Color(0xFF1A2332))
            .onSizeChanged { size ->
                // Use 85 % of the smaller dimension so the thumb never clips
                padRadius = min(size.width.toFloat(), size.height.toFloat()) / 2f * 0.85f
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val event  = awaitPointerEvent()
                        val pos    = event.changes.firstOrNull()?.position ?: break
                        val center = Offset(size.width / 2f, size.height / 2f)
                        val raw    = pos - center
                        val dist   = sqrt(raw.x * raw.x + raw.y * raw.y)
                        // Clamp displacement to the pad radius
                        val clamped = if (dist > padRadius) raw * (padRadius / dist) else raw
                        thumbOffset = clamped
                        // Normalise: invert Y so up == positive
                        val normX = (clamped.x / padRadius).coerceIn(-1f, 1f)
                        val normY = (-clamped.y / padRadius).coerceIn(-1f, 1f)
                        onMove(normX, normY)
                        event.changes.forEach { it.consume() }
                    } while (event.changes.any { it.pressed })
                    // Snap back to centre on release
                    thumbOffset = Offset.Zero
                    onMove(0f, 0f)
                }
            }
    ) {
        // Guide circles and cross-hair drawn on a canvas underneath the thumb
        Canvas(modifier = Modifier.fillMaxSize()) {
            val r = padRadius
            val cx = size.width  / 2f
            val cy = size.height / 2f
            val guideColor = Color(0xFF37474F)
            val strokePx   = 1.5.dp.toPx()

            // Inner ring (50 % radius)
            drawCircle(color = guideColor, radius = r * 0.5f,
                style = Stroke(width = strokePx), center = Offset(cx, cy))
            // Outer ring
            drawCircle(color = guideColor, radius = r,
                style = Stroke(width = strokePx), center = Offset(cx, cy))
            // Vertical axis
            drawLine(guideColor, Offset(cx, cy - r), Offset(cx, cy + r), strokeWidth = strokePx)
            // Horizontal axis
            drawLine(guideColor, Offset(cx - r, cy), Offset(cx + r, cy), strokeWidth = strokePx)
        }

        // Draggable thumb circle, offset from centre by thumbOffset
        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .offset {
                    IntOffset(
                        thumbOffset.x.roundToInt(),
                        thumbOffset.y.roundToInt()
                    )
                }
                .size(52.dp)
                .clip(CircleShape)
                .background(thumbColor.copy(alpha = 0.90f))
        )
    }
}

// ─── Main Screen ──────────────────────────────────────────────────────────────

/**
 * Command protocol (ESP32 side):  "<speed>,<steer>"
 *   speed : −255 … +255   (positive = forward)
 *   steer : −100 … +100   (negative = left, positive = right)
 *
 * The app streams a new command every 20 ms (50 Hz).
 * The ESP32 applies a trapezoidal velocity profile, so these raw values are
 * never applied instantly – the firmware ramps toward them gradually.
 */
@Composable
fun ControlScreen(
    modifier: Modifier = Modifier,
    onSendCommand: (String) -> Unit,
    onIPChange:    (String) -> Unit
) {
    // ── Input states ──────────────────────────────────────────────────────────
    // Speed contribution from the left-panel hold buttons  (−1, 0, or +1)
    val leftSpeedInput  = remember { mutableFloatStateOf(0f) }
    // Joystick X and Y, each in −1..1 (X=steer, Y=speed supplement)
    val joystickX       = remember { mutableFloatStateOf(0f) }
    val joystickY       = remember { mutableFloatStateOf(0f) }

    // ── Continuous command stream (20 ms period = 50 Hz) ─────────────────────
    // finalSpeed combines button input and joystick Y:
    //   • Use either or both; coerceIn keeps the result valid.
    // finalSteer comes exclusively from joystick X.
    LaunchedEffect(Unit) {
        while (true) {
            delay(20L)
            val finalSpeed = (leftSpeedInput.floatValue + joystickY.floatValue)
                .coerceIn(-1f, 1f)
            val finalSteer = joystickX.floatValue

            val speedCmd = (finalSpeed * 255f).toInt().coerceIn(-255, 255)
            val steerCmd = (finalSteer * 100f).toInt().coerceIn(-100, 100)
            onSendCommand("$speedCmd,$steerCmd")
        }
    }

    var ipAddress by remember { mutableStateOf(TextFieldValue("192.168.4.1")) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF0D1B2A))
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        // ── IP configuration row ───────────────────────────────────────────
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text      = "ESP32 IP:",
                color     = Color.White,
                fontSize  = 14.sp,
                modifier  = Modifier.padding(end = 8.dp)
            )
            TextField(
                value       = ipAddress,
                onValueChange = { value ->
                    ipAddress = value
                    onIPChange(value.text)
                },
                modifier    = Modifier.weight(1f),
                singleLine  = true,
                textStyle   = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp)
            )
        }

        // ── Label row ─────────────────────────────────────────────────────
        Row(modifier = Modifier.fillMaxWidth()) {
            Text(
                "SPEED (hold)",
                modifier  = Modifier.weight(1f),
                color     = Color(0xFF90A4AE),
                fontSize  = 12.sp,
                textAlign = TextAlign.Center,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.width(12.dp))
            Text(
                "STEER + SPEED (drag)",
                modifier  = Modifier.weight(1f),
                color     = Color(0xFF90A4AE),
                fontSize  = 12.sp,
                textAlign = TextAlign.Center,
                fontWeight = FontWeight.SemiBold
            )
        }

        Spacer(Modifier.height(6.dp))

        // ── Control panels ─────────────────────────────────────────────────
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            // ── LEFT: Forward / Backward hold buttons ──────────────────────
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .padding(end = 6.dp)
            ) {
                // Forward button (top half)
                HoldButton(
                    label     = "↑\nTIẾN",
                    color     = Color(0xFF0D47A1),
                    pressColor = Color(0xFF00E676),
                    modifier  = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    onHold    = { leftSpeedInput.floatValue = 1f },
                    onRelease = { leftSpeedInput.floatValue = 0f }
                )

                Spacer(Modifier.height(8.dp))

                // Backward button (bottom half)
                HoldButton(
                    label     = "↓\nLÙI",
                    color     = Color(0xFF4A148C),
                    pressColor = Color(0xFFFF6D00),
                    modifier  = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    onHold    = { leftSpeedInput.floatValue = -1f },
                    onRelease = { leftSpeedInput.floatValue = 0f }
                )
            }

            // ── RIGHT: Circular joystick ────────────────────────────────────
            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .padding(start = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                // Square area sized to the shorter dimension so the circle is round
                val padSize = min(this.maxWidth, this.maxHeight)
                JoystickPad(
                    modifier  = Modifier.size(padSize),
                    onMove    = { x, y ->
                        joystickX.floatValue = x
                        joystickY.floatValue = y
                    }
                )
            }
        }

        // ── Bottom hint bar ────────────────────────────────────────────────
        Spacer(Modifier.height(6.dp))
        Text(
            text      = "Hold left buttons for speed  •  Drag joystick to steer (and add speed via Y-axis)",
            modifier  = Modifier.fillMaxWidth(),
            color     = Color(0xFF546E7A),
            fontSize  = 10.sp,
            textAlign = TextAlign.Center
        )
    }
}

// ─── Preview ──────────────────────────────────────────────────────────────────

@Preview(showBackground = true, widthDp = 390, heightDp = 844)
@Composable
fun ControlScreenPreview() {
    KLappTheme {
        ControlScreen(
            onSendCommand = {},
            onIPChange    = {}
        )
    }
}