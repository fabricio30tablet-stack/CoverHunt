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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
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

private val Pink = Color(0xFFFF269B)
private val PinkSoft = Color(0xFFFF75BC)
private val Ink = Color(0xFF08070C)
private val Panel = Color(0xFF17131D)
private val PanelLight = Color(0xFF211A28)
private val Muted = Color(0xFFB7AAB8)
private val Border = Color(0xFF382536)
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
    var status by remember { mutableStateOf("Listo para conectar con tu consola") }
    var sending by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var progressText by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) {
        if (it.isNotEmpty()) images = (images + it).distinct()
    }

    MaterialTheme(colorScheme = darkColorScheme(
        primary = Pink, secondary = PinkSoft, background = Ink, surface = Panel,
        onPrimary = Color.White, onSurface = Color.White, onBackground = Color.White
    )) {
        Scaffold(containerColor = Ink) { insets ->
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(insets)
                    .background(Brush.verticalGradient(listOf(Color(0xFF1A0C19), Ink, Ink))),
                contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 18.dp, bottom = 30.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                item { Header() }
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(15.dp))
                            .background(Color(0xFF201323)).border(1.dp, Color(0xFF61304D), RoundedCornerShape(15.dp))
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(Modifier.size(34.dp).clip(CircleShape).background(Color(0xFF3A1830)), contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.Wifi, null, tint = Pink, modifier = Modifier.size(18.dp))
                        }
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text("R36 ULTRA", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Color.White)
                            Text("192.168.100.25  •  SSH / SFTP", color = Muted, fontSize = 11.sp)
                        }
                        Box(Modifier.clip(CircleShape).background(Color(0xFF173528)).padding(horizontal = 10.dp, vertical = 5.dp)) {
                            Text("LAN", color = Color(0xFF8BE0B1), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                item {
                    SectionCard("01", "Conexión segura", "Credenciales de tu consola", Icons.Default.Lock) {
                        OutlinedTextField(host, { host = it }, label = { Text("Dirección IP") }, singleLine = true,
                            modifier = Modifier.fillMaxWidth(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri), colors = fieldColors())
                        Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                            OutlinedTextField(username, { username = it }, label = { Text("Usuario") }, singleLine = true,
                                modifier = Modifier.weight(1f), colors = fieldColors())
                            OutlinedTextField(port, { port = it.filter(Char::isDigit).take(5) }, label = { Text("Puerto") }, singleLine = true,
                                modifier = Modifier.width(94.dp), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), colors = fieldColors())
                        }
                        OutlinedTextField(password, { password = it }, label = { Text("Contraseña SSH") }, singleLine = true,
                            visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth(), colors = fieldColors())
                        OutlinedTextField(fingerprint, { fingerprint = it }, label = { Text("Huella SSH SHA256") }, singleLine = true,
                            modifier = Modifier.fillMaxWidth(), colors = fieldColors())
                        Text("La primera conexión se bloquea hasta verificar la huella directamente en la R36 Ultra.",
                            color = Muted, fontSize = 11.sp, lineHeight = 16.sp)
                    }
                }
                item {
                    SectionCard("02", "Biblioteca de imágenes", "Elige las carátulas que quieres enviar", Icons.Default.FolderOpen) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("\${images.size}", color = Color.White, fontSize = 32.sp, fontWeight = FontWeight.ExtraBold)
                                Text(if (images.size == 1) "imagen seleccionada" else "imágenes seleccionadas", color = Muted, fontSize = 11.sp)
                            }
                            Button(onClick = { picker.launch(arrayOf("image/*")) }, shape = RoundedCornerShape(13.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Pink),
                                contentPadding = PaddingValues(horizontal = 15.dp, vertical = 12.dp)) {
                                Icon(Icons.Default.AddPhotoAlternate, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(7.dp))
                                Text("Añadir", fontWeight = FontWeight.Bold)
                            }
                        }
                        if (images.isEmpty()) {
                            Column(
                                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                                    .background(Color(0xFF100D14)).border(1.dp, Border, RoundedCornerShape(14.dp))
                                    .padding(vertical = 22.dp, horizontal = 12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(Icons.Default.Image, null, tint = PinkSoft, modifier = Modifier.size(30.dp))
                                Spacer(Modifier.height(7.dp))
                                Text("Tu selección aparecerá aquí", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                                Text("Puedes elegir varias imágenes a la vez", color = Muted, fontSize = 11.sp)
                            }
                        }
                    }
                }
                items(images) { uri ->
                    Row(
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(PanelLight)
                            .border(1.dp, Border, RoundedCornerShape(12.dp)).padding(start = 12.dp, end = 5.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(Modifier.size(38.dp).clip(RoundedCornerShape(10.dp)).background(Color(0xFF3A1830)), contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.Image, null, tint = PinkSoft)
                        }
                        Spacer(Modifier.width(10.dp))
                        Text(displayName(context, uri), modifier = Modifier.weight(1f), color = Color.White, maxLines = 2, fontSize = 12.sp)
                        IconButton(onClick = { images = images - uri }) { Icon(Icons.Default.DeleteOutline, null, tint = Muted) }
                    }
                }
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                        Button(
                            onClick = {
                                val validPort = port.toIntOrNull()
                                if (images.isEmpty()) { status = "Añade al menos una imagen."; return@Button }
                                if (host.isBlank() || username.isBlank() || password.isBlank()) { status = "Completa los datos de conexión."; return@Button }
                                if (validPort == null || validPort !in 1..65535) { status = "El puerto no es válido."; return@Button }
                                val selected = images.toList()
                                sending = true
                                progress = 0f
                                status = "Conectando con $host…"
                                scope.launch {
                                    try {
                                        val count = withContext(Dispatchers.IO) {
                                            transfer(context, host, validPort, username, password, fingerprint.trim(), selected) { done, total, name ->
                                                progress = done.toFloat() / total.coerceAtLeast(1)
                                                progressText = "Enviando $done de $total · $name"
                                            }
                                        }
                                        status = "Transferencia completada: $count archivo(s)."
                                        images = emptyList()
                                        prefs.edit().putString("host", host).putString("username", username).putString("fingerprint", fingerprint.trim()).apply()
                                    } catch (e: Exception) {
                                        status = e.message ?: "No se pudo completar la transferencia."
                                    } finally { sending = false }
                                }
                            },
                            enabled = !sending, modifier = Modifier.fillMaxWidth().height(56.dp),
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Pink, disabledContainerColor = Color(0xFF713052))
                        ) {
                            Icon(Icons.Default.Send, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(10.dp))
                            Text(if (sending) "ENVIANDO IMÁGENES…" else "ENVIAR A MI R36 ULTRA", fontWeight = FontWeight.ExtraBold, letterSpacing = 0.6.sp)
                        }
                        Text("DESTINO", color = Muted, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                        Text(REMOTE_DIR, color = PinkSoft, fontSize = 10.sp)
                    }
                }
                item {
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Panel)
                        .border(1.dp, Border, RoundedCornerShape(16.dp)).padding(15.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(if (status.startsWith("Transferencia completada")) Icons.Default.CheckCircle else Icons.Default.Wifi,
                                null, tint = Pink, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("ESTADO DE TRANSFERENCIA", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.6.sp)
                        }
                        Text(status, color = Muted, fontSize = 12.sp, lineHeight = 17.sp)
                        if (sending) {
                            LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape),
                                color = Pink, trackColor = Color(0xFF392536))
                            Text(progressText, color = PinkSoft, fontSize = 10.sp)
                        }
                    }
                }
                item {
                    Text("COVERHUNT MOBILE  •  MADE FOR R36 ULTRA", modifier = Modifier.fillMaxWidth(),
                        color = Color(0xFF716574), fontSize = 9.sp, letterSpacing = 1.1.sp)
                }
            }
        }
    }
}

@Composable
private fun Header() {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(66.dp).clip(RoundedCornerShape(21.dp))
            .background(Brush.linearGradient(listOf(Color(0xFFFF4BAC), Color(0xFF9B176B), Color(0xFF35152F))))
            .border(1.dp, Color(0xFFFF8BC9), RoundedCornerShape(21.dp)), contentAlignment = Alignment.Center) {
            Icon(Icons.Default.Image, null, tint = Color.White, modifier = Modifier.size(34.dp))
        }
        Spacer(Modifier.height(11.dp))
        Text("CoverHunt", color = Color.White, fontSize = 31.sp, fontWeight = FontWeight.Black, letterSpacing = (-0.8).sp)
        Text("IMAGE TRANSFER", color = Pink, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 4.sp)
        Spacer(Modifier.height(5.dp))
        Text("Tus imágenes. Tu consola. Sin cables.", color = Muted, fontSize = 12.sp)
    }
}

@Composable
private fun SectionCard(
    number: String, title: String, subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(19.dp)).background(Panel)
        .border(1.dp, Border, RoundedCornerShape(19.dp)).padding(15.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(34.dp).clip(RoundedCornerShape(11.dp)).background(Color(0xFF3A1830)), contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = Pink, modifier = Modifier.size(18.dp))
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Text(subtitle, color = Muted, fontSize = 10.sp)
            }
            Text(number, color = Color(0xFF78546C), fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
        content()
    }
}

@Composable
private fun fieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = Pink, unfocusedBorderColor = Border,
    focusedLabelColor = PinkSoft, unfocusedLabelColor = Muted, cursorColor = Pink,
    focusedTextColor = Color.White, unfocusedTextColor = Color.White,
    focusedContainerColor = Color(0xFF100D14), unfocusedContainerColor = Color(0xFF100D14)
)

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
