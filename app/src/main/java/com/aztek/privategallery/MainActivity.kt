package com.aztek.privategallery

import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import java.security.MessageDigest

private val bg = Color(0xFFF4F4F5)
private val panel = Color(0xFFFFFFFF)
private val blue = Color(0xFF1976D2)
private val ink = Color(0xFF202124)
private const val KEY_ALIAS = "aztek_gallery_key"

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

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(100)) { uris ->
        var count = 0
        uris.forEach { uri -> try { encryptIntoVault(context, uri); count++ } catch (_: Exception) {} }
        files = vaultFiles(context)
        message = "$count item(s) encrypted into your private vault"
    }

    MaterialTheme(colorScheme = lightColorScheme(background = bg, surface = panel, primary = blue, onBackground = ink, onSurface = ink)) {
        Column(Modifier.fillMaxSize().background(bg).padding(horizontal = 18.dp)) {
            Spacer(Modifier.height(14.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("AZKTEK", color = ink, fontSize = 13.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                Text("PRIVATE GALLERY", color = Color(0xFF686868), fontSize = 12.sp)
                Icon(Icons.Default.MoreVert, null, tint = ink)
            }
            Spacer(Modifier.height(24.dp))
            Text("Albums", color = ink, fontSize = 23.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(14.dp))
            LazyVerticalGrid(columns = GridCells.Fixed(2), modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                item { AlbumTile("All Photos", "Browse device media", Icons.Default.PhotoLibrary, Color(0xFF555C68)) { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)) } }
                item { AlbumTile("Favorites", "Your favorite moments", Icons.Default.Favorite, Color(0xFF62564E)) { message = "Favorites album is ready" } }
                item { AlbumTile("Videos", "Import videos privately", Icons.Default.Videocam, Color(0xFF465D69)) { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)) } }
                item { AlbumTile("Personal", "Private collection", Icons.Default.Person, Color(0xFF59616A)) { showPin = true } }
                item { AlbumTile("Sharing", "Private sharing is off", Icons.Default.Share, Color(0xFF3F5966)) { message = "Your vault stays on this device" } }
                item { AlbumTile("Private Vault", "${files.size} encrypted items", Icons.Default.Lock, Color(0xFF090B0F)) { if (pin.isEmpty()) showPin = true else unlocked = true } }
            }
            Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column { Text("Utilities", color = ink, fontWeight = FontWeight.SemiBold); Text("Recently deleted", color = Color(0xFF777777), fontSize = 12.sp) }
                Text(" ${files.size} items ", color = Color.Gray, fontSize = 12.sp)
            }
            Box(Modifier.fillMaxWidth().padding(bottom = 14.dp), contentAlignment = Alignment.Center) {
                FloatingActionButton(onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)) }, containerColor = blue, contentColor = Color.White, shape = RoundedCornerShape(18.dp), modifier = Modifier.size(width = 64.dp, height = 48.dp)) { Icon(Icons.Default.Add, "Import photos and videos") }
            }
        }
        if (message.isNotBlank()) AlertDialog(onDismissRequest = { message = "" }, confirmButton = { TextButton2("OK") { message = "" } }, title = { Text("AZKTEK") }, text = { Text(message) }, containerColor = panel)
        if (showPin) AlertDialog(onDismissRequest = { showPin = false; entered = "" }, title = { Text(if (pin.isEmpty()) "Create a 4-digit PIN" else "Enter your PIN") }, text = {
            Column {
                OutlinedTextField(value = entered, onValueChange = { if (it.length <= 4 && it.all(Char::isDigit)) entered = it }, label = { Text("PIN") }, singleLine = true)
                if (pinError) Text("PIN must contain exactly 4 digits", color = Color.Red)
            }
        }, confirmButton = { TextButton2("Continue") {
            if (entered.length == 4) {
                if (pin.isEmpty()) { pin = entered; prefs.edit().putString("pin_hash", hash(entered)).apply(); showPin = false; unlocked = true }
                else if (hash(entered) == prefs.getString("pin_hash", "")) { showPin = false; unlocked = true; pinError = false }
                else pinError = true
            } else pinError = true
        } }, dismissButton = { TextButton2("Cancel") { showPin = false; entered = "" } }, containerColor = panel)
        if (deleteTarget != null) AlertDialog(onDismissRequest = { deleteTarget = null }, title = { Text("Remove item?") }, text = { Text("This removes the encrypted copy from AZKTEK Private Gallery. The original file on your phone will not be deleted.") }, confirmButton = { TextButton2("Remove") { deleteTarget?.delete(); deleteTarget = null; files = vaultFiles(context) } }, dismissButton = { TextButton2("Cancel") { deleteTarget = null } }, containerColor = panel)
        if (unlocked) AlertDialog(onDismissRequest = { unlocked = false }, title = { Text("Private Vault") }, text = {
            Column {
                Text("Encrypted files stored only on this device.", color = Color.LightGray)
                Spacer(Modifier.height(12.dp))
                if (files.isEmpty()) Text("No hidden photos or videos yet.")
                files.forEach { f -> Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Lock, null, tint = blue); Spacer(Modifier.width(8.dp)); Text(f.name, Modifier.weight(1f), color = ink, fontSize = 12.sp)
                    TextButton2("Remove") { deleteTarget = f }
                } }
            }
        }, confirmButton = { TextButton2("Lock") { unlocked = false } }, dismissButton = { TextButton2("Import more") { unlocked = false; picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)) } }, containerColor = panel)
    }
}

@Composable
fun AlbumTile(title: String, subtitle: String, icon: androidx.compose.ui.graphics.vector.ImageVector, color: Color, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(13.dp)).background(panel).clickable { onClick() }) {
        Box(Modifier.fillMaxWidth().height(116.dp).background(color), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = Color.White.copy(alpha = .9f), modifier = Modifier.size(if (title == "Private Vault") 48.dp else 38.dp))
        }
        Column(Modifier.padding(9.dp)) {
            Text(title, color = ink, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            Text(subtitle, color = Color(0xFF555555), fontSize = 10.sp, maxLines = 1)
        }
    }
}

@Composable
fun TextButton2(label: String, onClick: () -> Unit) {
    TextButton(onClick = onClick) { Text(label, color = blue) }
}

private fun hash(s: String) = MessageDigest.getInstance("SHA-256").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }

private fun getSecretKey(): SecretKey {
    val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
    (ks.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
    val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
    gen.init(KeyGenParameterSpec.Builder(KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
        .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setRandomizedEncryptionRequired(true).build())
    return gen.generateKey()
}

private fun encryptIntoVault(context: Context, uri: Uri) {
    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
    cipher.init(Cipher.ENCRYPT_MODE, getSecretKey())
    val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return
    val encrypted = cipher.doFinal(bytes)
    val dir = File(context.filesDir, "vault").apply { mkdirs() }
    val name = "private_${System.currentTimeMillis()}_${(0..9999).random()}.azk"
    File(dir, name).outputStream().use { it.write(cipher.iv); it.write(encrypted) }
}

private fun vaultFiles(context: Context): List<File> = File(context.filesDir, "vault").listFiles()?.sortedByDescending { it.lastModified() } ?: emptyList()
