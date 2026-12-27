package com.aztek.privategallery

import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext
import java.io.File
import java.security.KeyStore
import java.security.MessageDigest
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

private val bg = Color(0xFFF4F4F5)
private val panel = Color(0xFFFFFFFF)
private val blue = Color(0xFF1976D2)
private val ink = Color(0xFF202124)
private val muted = Color(0xFF666A70)
private const val KEY_ALIAS = "aztek_gallery_key"
private val tabs = listOf("All", "Photos", "Videos", "Screenshots", "Audio", "Edited Images", "Secret")

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = android.graphics.Color.rgb(244,244,245)
        window.navigationBarColor = android.graphics.Color.rgb(244,244,245)
        window.decorView.systemUiVisibility = android.view.View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or android.view.View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        setContent { GalleryApp() }
    }
}

@Composable
fun GalleryApp() {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("gallery", Context.MODE_PRIVATE) }
    var pin by remember { mutableStateOf(if (prefs.getString("pin_hash", "").isNullOrEmpty()) "" else "SET") }
    var entered by remember { mutableStateOf("") }
    var unlocked by remember { mutableStateOf(false) }
    var showPin by remember { mutableStateOf(false) }
    var pinError by remember { mutableStateOf(false) }
    var files by remember { mutableStateOf(vaultFiles(context)) }
    var message by remember { mutableStateOf("") }
    var deleteTarget by remember { mutableStateOf<File?>(null) }
    var selectedTab by remember { mutableStateOf("All") }
    var importCategory by remember { mutableStateOf("Photos") }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        var count = 0
        uris.forEach { uri -> try { encryptIntoVault(context, uri, importCategory); count++ } catch (_: Exception) {} }
        files = vaultFiles(context)
        message = "$count item(s) encrypted in $importCategory"
    }

    fun openPicker(category: String) {
        importCategory = category
        val mime = when (category) {
            "Videos" -> arrayOf("video/*")
            "Audio" -> arrayOf("audio/*")
            "Photos", "Screenshots", "Edited Images" -> arrayOf("image/*")
            else -> arrayOf("*/*")
        }
        picker.launch(mime)
    }

    MaterialTheme(colorScheme = lightColorScheme(background = bg, surface = panel, primary = blue, onBackground = ink, onSurface = ink)) {
        Column(Modifier.fillMaxSize().background(bg).padding(horizontal = 18.dp)) {
            Spacer(Modifier.height(14.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column {
                    Text("AZKTEK", color = ink, fontSize = 15.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                    Text("PRIVATE GALLERY", color = muted, fontSize = 10.sp, letterSpacing = 1.4.sp)
                }
                Icon(Icons.Default.Shield, "Private gallery", tint = blue, modifier = Modifier.size(27.dp))
            }
            Spacer(Modifier.height(24.dp))
            Text("Albums", color = ink, fontSize = 24.sp, fontWeight = FontWeight.SemiBold)
            Text("A clean, private space for your media.", color = muted, fontSize = 12.sp)
            Spacer(Modifier.height(16.dp))
            LazyVerticalGrid(columns = GridCells.Fixed(2), modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                item { AlbumTile("All Photos", "Import photos", Icons.Default.PhotoLibrary, Color(0xFF66717E)) { openPicker("Photos") } }
                item { AlbumTile("Videos", "Import videos", Icons.Default.Videocam, Color(0xFF536A78)) { openPicker("Videos") } }
                item { AlbumTile("Screenshots", "Keep screenshots private", Icons.Default.Screenshot, Color(0xFF777080)) { openPicker("Screenshots") } }
                item { AlbumTile("Audio", "Private audio files", Icons.Default.Headphones, Color(0xFF61766F)) { openPicker("Audio") } }
                item { AlbumTile("Edited Images", "Edited picture collection", Icons.Default.Edit, Color(0xFF8A7663)) { openPicker("Edited Images") } }
                item { AlbumTile("Secret", "Other private files", Icons.Default.Lock, Color(0xFF30343B)) { openPicker("Secret") } }
            }
            Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column {
                    Text("Private Vault", color = ink, fontWeight = FontWeight.SemiBold)
                    Text("${files.size} encrypted item(s)", color = muted, fontSize = 11.sp)
                }
                Button(onClick = { if (pin.isEmpty()) showPin = true else unlocked = true }, colors = ButtonDefaults.buttonColors(containerColor = blue)) {
                    Icon(Icons.Default.LockOpen, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Open")
                }
            }
        }

        if (message.isNotBlank()) AlertDialog(onDismissRequest = { message = "" }, confirmButton = { TextButton2("OK") { message = "" } }, title = { Text("AZKTEK") }, text = { Text(message) }, containerColor = panel)

        if (showPin) AlertDialog(
            onDismissRequest = { showPin = false; entered = "" },
            title = { Text(if (pin.isEmpty()) "Create a 4-digit PIN" else "Enter your PIN", color = ink) },
            text = {
                Column {
                    OutlinedTextField(value = entered, onValueChange = { if (it.length <= 4 && it.all(Char::isDigit)) entered = it }, label = { Text("PIN") }, singleLine = true, visualTransformation = PasswordVisualTransformation())
                    if (pinError) Text("Enter the correct 4-digit PIN.", color = Color.Red)
                }
            },
            confirmButton = { TextButton2("Continue") {
                if (entered.length == 4) {
                    if (pin.isEmpty()) { pin = "SET"; prefs.edit().putString("pin_hash", hash(entered)).apply(); showPin = false; unlocked = true; pinError = false }
                    else if (hash(entered) == prefs.getString("pin_hash", "")) { showPin = false; unlocked = true; pinError = false }
                    else pinError = true
                } else pinError = true
            } },
            dismissButton = { TextButton2("Cancel") { showPin = false; entered = "" } },
            containerColor = panel
        )

        if (unlocked) {
            val visibleFiles = files.filter { selectedTab == "All" || categoryOf(it) == selectedTab }
            AlertDialog(
                onDismissRequest = { unlocked = false },
                title = { Text("Private Vault", color = ink) },
                text = {
                    Column(Modifier.fillMaxWidth().heightIn(max = 520.dp).animateContentSize()) {
                        ScrollableTabRow(selectedTabIndex = tabs.indexOf(selectedTab).coerceAtLeast(0), containerColor = panel, contentColor = blue, edgePadding = 0.dp) {
                            tabs.forEach { tab ->
                                Tab(selected = selectedTab == tab, onClick = { selectedTab = tab }, text = { Text(tab, fontSize = 11.sp, maxLines = 1) })
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        AnimatedContent(targetState = selectedTab, label = "vault-tab-transition") { tab ->
                            Column {
                                Text("${visibleFiles.size} item(s)", color = muted, fontSize = 11.sp)
                                if (visibleFiles.isEmpty()) {
                                    Box(Modifier.fillMaxWidth().height(100.dp), contentAlignment = Alignment.Center) {
                                        Text("No files in $tab yet.", color = muted, fontSize = 13.sp)
                                    }
                                } else {
                                    LazyColumn(Modifier.heightIn(max = 300.dp)) {
                                        items(visibleFiles, key = { it.name }) { file ->
                                            AnimatedVisibility(visible = true, enter = fadeIn() + slideInVertically { it / 5 }, exit = fadeOut() + slideOutVertically { it / 5 }) {
                                                Row(Modifier.fillMaxWidth().padding(vertical = 5.dp).clip(RoundedCornerShape(10.dp)).background(bg).padding(horizontal = 9.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                                    Icon(iconFor(categoryOf(file)), null, tint = blue, modifier = Modifier.size(20.dp))
                                                    Spacer(Modifier.width(8.dp))
                                                    Column(Modifier.weight(1f)) {
                                                        Text(displayName(file), color = ink, fontSize = 11.sp, maxLines = 1)
                                                        Text(categoryOf(file), color = muted, fontSize = 9.sp)
                                                    }
                                                    TextButton2("Remove") { deleteTarget = file }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        Button(onClick = { openPicker(if (selectedTab == "All") "Photos" else selectedTab) }, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = blue)) {
                            Icon(Icons.Default.Add, null, modifier = Modifier.size(17.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Add to ${if (selectedTab == "All") "Photos" else selectedTab}")
                        }
                    }
                },
                confirmButton = { TextButton2("Lock vault") { unlocked = false } },
                containerColor = panel
            )
        }

        if (deleteTarget != null) AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("Remove item?", color = ink) },
            text = { Text("This permanently removes the encrypted copy from AZKTEK. The original file on your phone is not deleted.", color = ink) },
            confirmButton = { TextButton2("Remove") { deleteTarget?.delete(); deleteTarget = null; files = vaultFiles(context) } },
            dismissButton = { TextButton2("Cancel") { deleteTarget = null } },
            containerColor = panel
        )
    }
}

@Composable
fun AlbumTile(title: String, subtitle: String, icon: androidx.compose.ui.graphics.vector.ImageVector, color: Color, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(15.dp)).background(panel).clickable { onClick() }.animateContentSize()) {
        Box(Modifier.fillMaxWidth().height(112.dp).background(color), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = Color.White.copy(alpha = .95f), modifier = Modifier.size(39.dp))
        }
        Column(Modifier.padding(10.dp)) {
            Text(title, color = ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Text(subtitle, color = muted, fontSize = 10.sp, maxLines = 1)
        }
    }
}

@Composable
fun TextButton2(label: String, onClick: () -> Unit) {
    TextButton(onClick = onClick) { Text(label, color = blue) }
}

private fun iconFor(category: String) = when (category) {
    "Videos" -> Icons.Default.Videocam
    "Audio" -> Icons.Default.Headphones
    "Screenshots" -> Icons.Default.Screenshot
    "Edited Images", "Photos" -> Icons.Default.Image
    else -> Icons.Default.Lock
}

private fun categoryOf(file: File): String {
    val prefix = file.name.substringBefore('_').replace("-", " ")
    return when (prefix) {
        "Photos", "Videos", "Screenshots", "Audio", "Edited Images", "Secret" -> prefix
        else -> "Secret"
    }
}

private fun displayName(file: File): String = file.name.substringAfter('_').substringAfter('_').substringBeforeLast(".azk")

private fun hash(s: String) = MessageDigest.getInstance("SHA-256").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }

private fun getSecretKey(): SecretKey {
    val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
    (ks.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
    val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
    gen.init(KeyGenParameterSpec.Builder(KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
        .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setRandomizedEncryptionRequired(true).build())
    return gen.generateKey()
}

private fun encryptIntoVault(context: Context, uri: Uri, category: String) {
    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
    cipher.init(Cipher.ENCRYPT_MODE, getSecretKey())
    val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return
    val encrypted = cipher.doFinal(bytes)
    val display = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
        if (c.moveToFirst()) c.getString(0) else null
    } ?: "private_file"
    val safeName = display.replace(Regex("[^A-Za-z0-9._-]"), "_")
    val safeCategory = category.replace(" ", "-")
    val dir = File(context.filesDir, "vault").apply { mkdirs() }
    val target = File(dir, "${safeCategory}_${System.currentTimeMillis()}_${safeName}.azk")
    target.outputStream().use { it.write(cipher.iv); it.write(encrypted) }
}

private fun vaultFiles(context: Context): List<File> = File(context.filesDir, "vault").listFiles()?.sortedByDescending { it.lastModified() } ?: emptyList()
