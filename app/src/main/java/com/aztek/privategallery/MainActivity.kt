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
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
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

private val bg = Color(0xFF15171C)
private val panel = Color(0xFF242831)
private val accent = Color(0xFF4C9BE8)
private val ink = Color(0xFFF4F5F7)
private const val KEY_ALIAS = "aztek_gallery_key_v2"
private val sections = listOf("Photos", "Videos", "Screenshots", "Audio", "Edited Images", "Secret")

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = android.graphics.Color.rgb(21, 23, 28)
        window.navigationBarColor = android.graphics.Color.rgb(21, 23, 28)
        setContent { GalleryApp() }
    }
}

@Composable
fun GalleryApp() {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("gallery_secure", Context.MODE_PRIVATE) }
    var active by remember { mutableStateOf<String?>(null) }
    var pinInput by remember { mutableStateOf("") }
    var newPin by remember { mutableStateOf("") }
    var confirmPin by remember { mutableStateOf("") }
    var pinDialog by remember { mutableStateOf(false) }
    var setupMode by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var unlockedSection by remember { mutableStateOf<String?>(null) }
    var refresh by remember { mutableIntStateOf(0) }
    var notice by remember { mutableStateOf("") }

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        val section = active ?: return@rememberLauncherForActivityResult
        var imported = 0
        uris.forEach { uri ->
            try { saveEncrypted(context, uri, section); imported++ } catch (_: Exception) { }
        }
        refresh++
        notice = "$imported file(s) encrypted in $section"
    }

    MaterialTheme(colorScheme = darkColorScheme(background = bg, surface = panel, primary = accent)) {
        Column(Modifier.fillMaxSize().background(bg).padding(horizontal = 18.dp)) {
            Spacer(Modifier.height(18.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column {
                    Text("AZKTEK", color = ink, fontSize = 17.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                    Text("PRIVATE GALLERY", color = Color.LightGray, fontSize = 10.sp, letterSpacing = 1.5.sp)
                }
                Icon(Icons.Default.Shield, contentDescription = "Private and encrypted", tint = accent, modifier = Modifier.size(28.dp))
            }
            Spacer(Modifier.height(26.dp))
            Text("Your private space", color = ink, fontSize = 24.sp, fontWeight = FontWeight.SemiBold)
            Text("Each section locks separately with your shared PIN.", color = Color.LightGray, fontSize = 12.sp)
            Spacer(Modifier.height(18.dp))
            LazyColumn(verticalArrangement = Arrangement.spacedBy(11.dp), modifier = Modifier.weight(1f)) {
                items(sections) { section ->
                    val count = remember(refresh, section) { sectionFiles(context, section).size }
                    val icon = when (section) {
                        "Photos" -> Icons.Default.Photo
                        "Videos" -> Icons.Default.Videocam
                        "Screenshots" -> Icons.Default.PhotoCamera
                        "Audio" -> Icons.Default.Headphones
                        "Edited Images" -> Icons.Default.Edit
                        else -> Icons.Default.Lock
                    }
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(panel).clickable {
                        active = section
                        pinInput = ""
                        error = ""
                        setupMode = prefs.getString("pin_hash", null) == null
                        pinDialog = true
                    }.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(48.dp).clip(RoundedCornerShape(13.dp)).background(Color(0xFF394454)), contentAlignment = Alignment.Center) {
                            Icon(icon, contentDescription = null, tint = ink, modifier = Modifier.size(25.dp))
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(section, color = ink, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                            Text("$count encrypted item(s)", color = Color.LightGray, fontSize = 11.sp)
                        }
                        Icon(Icons.Default.Lock, contentDescription = "Open locked section", tint = accent)
                    }
                }
            }
            Text("Files are encrypted on this device and remain inside AZKTEK.", color = Color.Gray, fontSize = 10.sp, modifier = Modifier.padding(vertical = 15.dp))
        }

        if (pinDialog) AlertDialog(
            onDismissRequest = { pinDialog = false; pinInput = ""; newPin = ""; confirmPin = "" },
            title = { Text(if (setupMode) "Create your shared PIN" else "Unlock ${active ?: "section"}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (setupMode) {
                        Text("This one PIN will unlock every section. Each section still asks for it separately.", color = Color.LightGray, fontSize = 12.sp)
                        OutlinedTextField(newPin, { if (it.length <= 8 && it.all(Char::isDigit)) newPin = it }, label = { Text("Create PIN (4–8 digits)") }, singleLine = true, visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword))
                        OutlinedTextField(confirmPin, { if (it.length <= 8 && it.all(Char::isDigit)) confirmPin = it }, label = { Text("Confirm PIN") }, singleLine = true, visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword))
                    } else {
                        OutlinedTextField(pinInput, { if (it.length <= 8 && it.all(Char::isDigit)) pinInput = it }, label = { Text("Shared PIN") }, singleLine = true, visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword))
                    }
                    if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
                }
            },
            confirmButton = { TextButton(onClick = {
                if (setupMode) {
                    if (newPin.length !in 4..8) error = "Use 4 to 8 digits."
                    else if (newPin != confirmPin) error = "PINs do not match."
                    else {
                        prefs.edit().putString("pin_hash", hash(newPin)).apply()
                        setupMode = false; pinDialog = false; unlockedSection = active
                    }
                } else if (hash(pinInput) == prefs.getString("pin_hash", "")) {
                    pinDialog = false; unlockedSection = active; error = ""
                } else error = "Incorrect PIN. Try again."
            }) { Text(if (setupMode) "Create PIN" else "Unlock") } },
            dismissButton = { TextButton(onClick = { pinDialog = false }) { Text("Cancel") } },
            containerColor = panel
        )

        if (unlockedSection != null) {
            val section = unlockedSection!!
            val entries = remember(refresh, section) { sectionFiles(context, section) }
            AlertDialog(
                onDismissRequest = { unlockedSection = null },
                title = { Text(section) },
                text = {
                    Column {
                        Text("Encrypted items stored privately on this device.", color = Color.LightGray, fontSize = 12.sp)
                        Spacer(Modifier.height(10.dp))
                        if (entries.isEmpty()) Text("No files here yet. Use Add files to import items.", color = ink)
                        LazyColumn(Modifier.heightIn(max = 260.dp)) {
                            items(entries) { file ->
                                Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.Lock, contentDescription = null, tint = accent)
                                    Spacer(Modifier.width(9.dp))
                                    Text(file.nameWithoutExtension, color = ink, fontSize = 12.sp, maxLines = 1)
                                }
                            }
                        }
                    }
                },
                confirmButton = { TextButton(onClick = {
                    val mime = when (section) {
                        "Photos", "Screenshots", "Edited Images" -> arrayOf("image/*")
                        "Videos" -> arrayOf("video/*")
                        "Audio" -> arrayOf("audio/*")
                        else -> arrayOf("*/*")
                    }
                    importLauncher.launch(mime)
                }) { Text("Add files") } },
                dismissButton = { TextButton(onClick = { unlockedSection = null }) { Text("Lock section") } },
                containerColor = panel
            )
        }
        if (notice.isNotBlank()) AlertDialog(onDismissRequest = { notice = "" }, confirmButton = { TextButton(onClick = { notice = "" }) { Text("OK") } }, title = { Text("AZKTEK") }, text = { Text(notice) }, containerColor = panel)
    }
}

private fun hash(value: String): String = MessageDigest.getInstance("SHA-256").digest(value.toByteArray()).joinToString("") { "%02x".format(it) }

private fun secretKey(): SecretKey {
    val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
    (store.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
    val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
    generator.init(KeyGenParameterSpec.Builder(KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
        .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setRandomizedEncryptionRequired(true).build())
    return generator.generateKey()
}

private fun saveEncrypted(context: Context, uri: Uri, section: String) {
    val displayName = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
        if (c.moveToFirst()) c.getString(0) else null
    } ?: "private_file"
    val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return
    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
    cipher.init(Cipher.ENCRYPT_MODE, secretKey())
    val dir = File(context.filesDir, "vault/${section.replace(" ", "_")}").apply { mkdirs() }
    val target = File(dir, "${System.currentTimeMillis()}_${displayName.replace(Regex("[^A-Za-z0-9._-]"), "_")}.azk")
    target.outputStream().use { it.write(cipher.iv); it.write(cipher.doFinal(bytes)) }
}

private fun sectionFiles(context: Context, section: String): List<File> =
    File(context.filesDir, "vault/${section.replace(" ", "_")}").listFiles()?.sortedByDescending { it.lastModified() } ?: emptyList()
