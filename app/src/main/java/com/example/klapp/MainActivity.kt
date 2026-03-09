package com.example.klapp

import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.klapp.ui.theme.KLappTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.launch
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress

class MainActivity : ComponentActivity() {
    private var udpSocket: DatagramSocket? = null
    private var esp32IP = "192.168.4.1"  // Default IP của ESP32 AP mode
    private val esp32Port = 9999

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            KLappTheme {
                Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
                    ControlScreen(
                        modifier = Modifier.padding(innerPadding),
                        onSendCommand = { command -> sendUDPCommand(command) },
                        onIPChange = { ip -> esp32IP = ip }
                    )
                }
            }
        }
    }

    private fun sendUDPCommand(command: String) {
        GlobalScope.launch(Dispatchers.IO) {
            try {
                if (udpSocket == null) {
                    udpSocket = DatagramSocket()
                }
                val address = InetAddress.getByName(esp32IP)
                val data = command.toByteArray()
                val packet = DatagramPacket(data, data.size, address, esp32Port)
                udpSocket?.send(packet)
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

@Composable
fun PressableButton(
    modifier: Modifier = Modifier,
    label: String,
    fontSize: Int = 20,
    onPress: () -> Unit,
    onRelease: () -> Unit
) {
    var isPressed by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .background(
                color = if (isPressed) Color.Green else Color.Blue,
                shape = androidx.compose.foundation.shape.RoundedCornerShape(8.dp)
            )
            .pointerInput(Unit) {
                detectTapGestures(
                    onPress = {
                        isPressed = true
                        onPress()
                        tryAwaitRelease()
                        isPressed = false
                        onRelease()
                    }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        Text(label, fontSize = fontSize.sp, color = Color.White)
    }
}

@Composable
fun ControlScreen(
    modifier: Modifier = Modifier,
    onSendCommand: (String) -> Unit,
    onIPChange: (String) -> Unit
) {
    var ipAddress by remember { mutableStateOf(TextFieldValue("192.168.4.1")) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.SpaceEvenly,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // IP Configuration
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("IP ESP32:", fontSize = 16.sp)
            Spacer(modifier = Modifier.width(8.dp))
            TextField(
                value = ipAddress,
                onValueChange = {
                    ipAddress = it
                    onIPChange(it.text)
                },
                modifier = Modifier.width(200.dp),
                singleLine = true
            )
        }

        Spacer(modifier = Modifier.height(20.dp))

        // Forward Button
        PressableButton(
            modifier = Modifier
                .width(120.dp)
                .height(80.dp),
            label = "↑ TIẾN",
            fontSize = 20,
            onPress = { onSendCommand("FORWARD") },
            onRelease = { onSendCommand("STOP") }
        )

        Spacer(modifier = Modifier.height(20.dp))

        // Left, Stop, Right Buttons
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            PressableButton(
                modifier = Modifier
                    .width(120.dp)
                    .height(80.dp),
                label = "← TRÁI",
                fontSize = 20,
                onPress = { onSendCommand("LEFT") },
                onRelease = { onSendCommand("STOP") }
            )

            Spacer(modifier = Modifier.width(20.dp))

            Button(
                onClick = { onSendCommand("STOP") },
                modifier = Modifier
                    .width(120.dp)
                    .height(80.dp)
            ) {
                Text("⏹ DỪNG", fontSize = 20.sp)
            }

            Spacer(modifier = Modifier.width(20.dp))

            PressableButton(
                modifier = Modifier
                    .width(120.dp)
                    .height(80.dp),
                label = "PHẢI →",
                fontSize = 20,
                onPress = { onSendCommand("RIGHT") },
                onRelease = { onSendCommand("STOP") }
            )
        }

        Spacer(modifier = Modifier.height(20.dp))

        // Backward Button
        PressableButton(
            modifier = Modifier
                .width(120.dp)
                .height(80.dp),
            label = "↓ LÙI",
            fontSize = 20,
            onPress = { onSendCommand("BACKWARD") },
            onRelease = { onSendCommand("STOP") }
        )
    }
}

@Preview(showBackground = true)
@Composable
fun ControlScreenPreview() {
    KLappTheme {
        ControlScreen(
            onSendCommand = {},
            onIPChange = {}
        )
    }
}