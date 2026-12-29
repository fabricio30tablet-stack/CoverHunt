package com.coverhunt.mobile

import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import net.schmizz.sshj.SSHClient
import net.schmizz.sshj.sftp.OpenMode
import net.schmizz.sshj.transport.verification.HostKeyVerifier
import java.security.PublicKey
import java.security.MessageDigest
import java.util.Base64
import java.util.EnumSet

private val Pink = Color(0xFFFF1593)
private val Ink = Color(0xFF09070D)
private val Panel = Color(0xFF17121D)
private val Muted = Color(0xFFB7AAB8)
private const val REMOTE_DIR = "/roms/ports/coverhunt/mis_imagenes/"

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { CoverHuntScreen() }
    }
}

@Composable
private fun CoverHuntScreen() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val prefs = remember { context.getSharedPreferences("coverhunt", Context.MODE_PRIVATE) }
    var host by remember { mutableStateOf(prefs.getString("host", "192.168.100.25") ?: "192.168.100.25") }
    var username by remember { mutableStateOf(prefs.getString("username", "ark") ?: "ark") }
    var port by remember { mutableStateOf("22") }
    var password by remember { mutableStateOf("") }
    var fingerprint by remember { mutableStateOf(prefs.getString("fingerprint", "") ?: "") }
    var images by remember { mutableStateOf(listOf<Uri>()) }
    var status by remember { mutableStateOf("Listo para conectar") }
    var sending by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var progressText by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) {
        if (it.isNotEmpty()) images = (images + it).distinct()
    }

    MaterialTheme(colorScheme = darkColorScheme(primary = Pink, secondary = Pink, background = Ink, surface = Panel)) {
        Scaffold(containerColor = Ink) { insets ->
            LazyColumn(
                Modifier.fillMaxSize().padding(insets),
                contentPadding = PaddingValues(18.dp),
                verticalArrangement = Arrangement.spacedBy(15.dp)
            ) {
                item {
                    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("CoverHunt", fontSize = 34.sp, fontWeight = FontWeight.Black, color = Color.White)
                        Text("IMAGE TRANSFER", color = Pink, letterSpacing = 4.sp, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        Text("Envía tus imágenes a tu R36 Ultra", color = Muted, fontSize = 13.sp)
                    }
                }
                item {
                    Section("CONEXIÓN SSH", Icons.Default.Wifi) {
                        OutlinedTextField(host, { host = it }, label = { Text("IP de la consola") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(username, { username = it }, label = { Text("Usuario") }, singleLine = true, modifier = Modifier.weight(1f))
                            OutlinedTextField(port, { port = it }, label = { Text("Puerto") }, singleLine = true, modifier = Modifier.width(90.dp))
                        }
                        OutlinedTextField(password, { password = it }, label = { Text("Contraseña SSH") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(fingerprint, { fingerprint = it }, label = { Text("Huella SSH SHA256 verificada") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        Text("Primera conexión: deja la huella vacía. La app bloqueará el envío y mostrará la huella detectada. Verifícala en la consola antes de pegarla aquí.", color = Muted, fontSize = 11.sp)
                        Text("Destino: $REMOTE_DIR", color = Pink, fontSize = 11.sp)
                    }
                }
                item {
                    Section("IMÁGENES", Icons.Default.Image) {
                        Button(onClick = { picker.launch(arrayOf("image/*")) }, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = Pink)) {
                            Icon(Icons.Default.AddPhotoAlternate, null)
                            Spacer(Modifier.width(8.dp))
                            Text("Seleccionar imágenes")
                        }
                        Text("${images.size} imagen(es) seleccionada(s)", color = Muted, fontSize = 12.sp)
                    }
                }
                items(images) { uri ->
                    Row(Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(12.dp)).padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Image, null, tint = Pink)
                        Spacer(Modifier.width(8.dp))
                        Text(displayName(context, uri), modifier = Modifier.weight(1f), maxLines = 2, fontSize = 13.sp)
                        IconButton(onClick = { images = images - uri }) { Icon(Icons.Default.Delete, null, tint = Muted) }
                    }
                }
                item {
                    Button(
                        onClick = {
                            val validPort = port.toIntOrNull()
                            if (images.isEmpty()) { status = "Selecciona al menos una imagen."; return@Button }
                            if (host.isBlank() || username.isBlank() || password.isBlank()) { status = "Completa los datos de conexión."; return@Button }
                            if (validPort == null || validPort !in 1..65535) { status = "Puerto no válido."; return@Button }
                            val selected = images.toList()
                            sending = true
                            progress = 0f
                            status = "Conectando con $host…"
                            scope.launch {
                                try {
                                    val count = withContext(Dispatchers.IO) {
                                        transfer(context, host, validPort, username, password, fingerprint.trim(), selected) { done, total, name ->
                                            progress = done.toFloat() / total.coerceAtLeast(1)
                                            progressText = "Enviando $done/$total: $name"
                                        }
                                    }
                                    status = "Transferencia completada: $count archivo(s)."
                                    images = emptyList()
                                    prefs.edit().putString("host", host).putString("username", username).putString("fingerprint", fingerprint.trim()).apply()
                                } catch (e: Exception) {
                                    status = e.message ?: "Error de transferencia."
                                } finally { sending = false }
                            }
                        },
                        enabled = !sending,
                        modifier = Modifier.fillMaxWidth().height(54.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Pink)
                    ) {
                        Icon(Icons.Default.Send, null)
                        Spacer(Modifier.width(8.dp))
                        Text(if (sending) "ENVIANDO…" else "ENVIAR A MI R36 ULTRA", fontWeight = FontWeight.Bold)
                    }
                }
                item {
                    Column(Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(14.dp)).padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("ESTADO", color = Pink, fontWeight = FontWeight.Bold)
                        Text(status, color = Color.White, fontSize = 13.sp)
                        if (sending) {
                            LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth(), color = Pink)
                            Text(progressText, color = Muted, fontSize = 11.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Section(title: String, icon: androidx.compose.ui.graphics.vector.ImageVector, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxWidth().border(1.dp, Color(0xFF43203A), RoundedCornerShape(16.dp))
            .background(Panel, RoundedCornerShape(16.dp)).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = Pink)
            Spacer(Modifier.width(8.dp))
            Text(title, color = Pink, fontWeight = FontWeight.Bold, fontSize = 12.sp, letterSpacing = 1.sp)
        }
        content()
    }
}

private fun displayName(context: Context, uri: Uri): String =
    context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
        val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
        if (cursor.moveToFirst() && index >= 0) cursor.getString(index) else null
    } ?: uri.lastPathSegment ?: "imagen"

private fun transfer(
    context: Context, host: String, port: Int, username: String, password: String,
    expectedFingerprint: String, uris: List<Uri>, onProgress: (Int, Int, String) -> Unit
): Int {
    val ssh = SSHClient()
    var detected = ""
    ssh.addHostKeyVerifier(object : HostKeyVerifier {
        override fun verify(hostname: String, port: Int, key: PublicKey): Boolean {
            val digest = MessageDigest.getInstance("SHA-256").digest(key.encoded)
            detected = "SHA256:" + Base64.getEncoder().withoutPadding().encodeToString(digest)
            return expectedFingerprint.isNotBlank() && detected == expectedFingerprint
        }

        override fun findExistingAlgorithms(hostname: String, port: Int): List<String> = emptyList()
    })
    try {
        try { ssh.connect(host, port) } catch (e: Exception) {
            if (detected.isNotBlank()) {
                if (expectedFingerprint.isBlank()) throw IllegalStateException("Primera conexión bloqueada. Huella detectada: $detected. Verifícala en la R36 y vuelve a intentar.")
                throw IllegalStateException("La huella SSH no coincide. Detectada: $detected")
            }
            throw e
        }
        ssh.authPassword(username, password)
        ssh.newSFTPClient().use { sftp ->
            uris.forEachIndexed { index, uri ->
                val safeName = displayName(context, uri).replace(Regex("[\\\\/:*?\"<>|]"), "_")
                val remote = sftp.open(REMOTE_DIR + safeName, EnumSet.of(OpenMode.WRITE, OpenMode.CREAT, OpenMode.TRUNC))
                try {
                    val input = context.contentResolver.openInputStream(uri) ?: error("No se pudo leer $safeName")
                    input.use { stream ->
                        val buffer = ByteArray(65536)
                        var offset = 0L
                        while (true) {
                            val count = stream.read(buffer)
                            if (count < 0) break
                            remote.write(offset, buffer, 0, count)
                            offset += count
                        }
                    }
                } finally { remote.close() }
                onProgress(index + 1, uris.size, safeName)
            }
        }
        return uris.size
    } finally {
        try { ssh.disconnect() } catch (_: Exception) {}
        ssh.close()
    }
}
