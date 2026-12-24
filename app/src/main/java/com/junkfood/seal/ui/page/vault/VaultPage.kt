package com.junkfood.seal.ui.page.vault

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Bitmap
import android.hardware.biometrics.BiometricPrompt
import android.media.MediaMetadataRetriever
import android.os.Build
import android.os.CancellationSignal
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowBack
import androidx.compose.material.icons.outlined.ContentCut
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.junkfood.seal.R
import com.junkfood.seal.ui.page.videolist.RoverToolsDialog
import com.junkfood.seal.util.RoverPrefs
import com.junkfood.seal.util.RoverVault
import com.junkfood.seal.util.ToastUtil
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private fun Context.findActivity(): Activity? {
    var ctx: Context? = this
    while (ctx is ContextWrapper) {
        if (ctx is Activity) return ctx
        ctx = ctx.baseContext
    }
    return null
}

/** Rover · bóveda privada con PIN y huella. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VaultPage(onBack: () -> Unit, onOpenPlayer: (String) -> Unit) {
    val context = LocalContext.current

    // Sin capturas de pantalla ni vista previa en recientes mientras la bóveda está abierta
    DisposableEffect(Unit) {
        val window = context.findActivity()?.window
        RoverVault.secure(window, true)
        onDispose { RoverVault.secure(window, false) }
    }

    Scaffold(topBar = {
        TopAppBar(
            title = {
                Text(
                    stringResource(R.string.rover_vault),
                    style = MaterialTheme.typography.headlineSmall
                )
            },
            navigationIcon = {
                IconButton(onClick = onBack) { Icon(Icons.Outlined.ArrowBack, null) }
            },
            actions = {
                if (RoverVault.unlocked) IconButton(onClick = { RoverVault.lock() }) {
                    Icon(Icons.Outlined.Lock, stringResource(R.string.rover_vault_lock))
                }
            }
        )
    }) { padding ->
        Box(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
        ) {
            when {
                !RoverPrefs.hasVaultPin() && !RoverVault.unlocked -> PinSetup()
                !RoverVault.unlocked -> PinLock()
                else -> VaultGrid(onOpenPlayer)
            }
        }
    }
}

@Composable
private fun PinSetup() {
    var pin by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Icon(Icons.Outlined.Lock, null, modifier = Modifier.size(48.dp), tint = MaterialTheme.colorScheme.primary)
        Text(
            stringResource(R.string.rover_vault_setup),
            style = MaterialTheme.typography.titleLarge,
            textAlign = TextAlign.Center
        )
        Text(
            stringResource(R.string.rover_vault_setup_desc),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        PinField(pin, { pin = it }, stringResource(R.string.rover_vault_pin))
        PinField(confirm, { confirm = it }, stringResource(R.string.rover_vault_pin_repeat))
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Button(onClick = {
            when {
                pin.length < 4 -> error = context.getString(R.string.rover_vault_pin_short)
                pin != confirm -> error = context.getString(R.string.rover_vault_pin_mismatch)
                else -> {
                    RoverPrefs.setVaultPin(pin)
                    RoverVault.unlocked = true
                }
            }
        }) { Text(stringResource(R.string.rover_vault_create)) }
    }
}

@Composable
private fun PinField(value: String, onChange: (String) -> Unit, label: String) {
    OutlinedTextField(
        value = value,
        onValueChange = { v -> onChange(v.filter { it.isDigit() }.take(8)) },
        label = { Text(label) },
        singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
        modifier = Modifier.fillMaxWidth()
    )
}

private fun askBiometric(context: Context, onSuccess: () -> Unit) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return
    runCatching {
        val prompt = BiometricPrompt.Builder(context)
            .setTitle(context.getString(R.string.rover_vault))
            .setSubtitle(context.getString(R.string.rover_vault_biometric_desc))
            .setNegativeButton(
                context.getString(R.string.rover_vault_use_pin), context.mainExecutor
            ) { _, _ -> }
            .build()
        prompt.authenticate(
            CancellationSignal(), context.mainExecutor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) {
                    onSuccess()
                }
            })
    }
}

@Composable
private fun PinLock() {
    val context = LocalContext.current
    var pin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf(false) }
    val canBiometric = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && RoverPrefs.vaultBiometric

    LaunchedEffect(Unit) {
        if (canBiometric) askBiometric(context) { RoverVault.unlocked = true }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Spacer(Modifier.height(24.dp))
        Icon(Icons.Outlined.Lock, null, modifier = Modifier.size(48.dp), tint = MaterialTheme.colorScheme.primary)
        Text(stringResource(R.string.rover_vault_locked), style = MaterialTheme.typography.titleLarge)
        PinField(pin, {
            pin = it
            error = false
            if (it.length >= 4 && RoverPrefs.checkVaultPin(it)) RoverVault.unlocked = true
        }, stringResource(R.string.rover_vault_pin))
        if (error) Text(
            stringResource(R.string.rover_vault_pin_wrong),
            color = MaterialTheme.colorScheme.error
        )
        Button(onClick = {
            if (RoverPrefs.checkVaultPin(pin)) RoverVault.unlocked = true else error = true
        }) {
            Icon(Icons.Outlined.LockOpen, null)
            Spacer(Modifier.size(8.dp))
            Text(stringResource(R.string.rover_vault_unlock))
        }
        if (canBiometric) FilledTonalButton(onClick = {
            askBiometric(context) { RoverVault.unlocked = true }
        }) {
            Icon(Icons.Outlined.Fingerprint, null)
            Spacer(Modifier.size(8.dp))
            Text(stringResource(R.string.rover_vault_fingerprint))
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun VaultGrid(onOpenPlayer: (String) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var refresh by remember { mutableStateOf(0) }
    val files by produceState(initialValue = emptyList<File>(), refresh) {
        value = withContext(Dispatchers.IO) { RoverVault.files() }
    }
    var menuFor by remember { mutableStateOf<File?>(null) }
    var toolsFor by remember { mutableStateOf<File?>(null) }
    var deleteFor by remember { mutableStateOf<File?>(null) }

    if (files.isEmpty()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(Icons.Outlined.Lock, null, modifier = Modifier.size(40.dp))
            Text(
                stringResource(R.string.rover_vault_empty),
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 12.dp)
            )
        }
    }

    LazyVerticalGrid(
        columns = GridCells.Fixed(3),
        contentPadding = PaddingValues(12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        items(files, key = { it.absolutePath }) { file ->
            Box {
                VaultTile(
                    file = file,
                    onClick = { onOpenPlayer(file.absolutePath) },
                    onLongClick = { menuFor = file }
                )
                DropdownMenu(expanded = menuFor == file, onDismissRequest = { menuFor = null }) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.rover_vault_move_out)) },
                        leadingIcon = { Icon(Icons.Outlined.LockOpen, null) },
                        onClick = {
                            menuFor = null
                            scope.launch {
                                RoverVault.moveOut(context, file)
                                    .onSuccess { ToastUtil.makeToast(context.getString(R.string.rover_vault_moved_out)) }
                                    .onFailure { ToastUtil.makeToast(it.message ?: "Error") }
                                refresh++
                            }
                        })
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.rover_tools)) },
                        leadingIcon = { Icon(Icons.Outlined.ContentCut, null) },
                        onClick = {
                            menuFor = null
                            toolsFor = file
                        })
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.remove)) },
                        leadingIcon = { Icon(Icons.Outlined.Delete, null) },
                        onClick = {
                            menuFor = null
                            deleteFor = file
                        })
                }
            }
        }
    }

    toolsFor?.let { f ->
        RoverToolsDialog(path = f.absolutePath, onDismissRequest = {
            toolsFor = null
            refresh++
        })
    }
    deleteFor?.let { f ->
        AlertDialog(
            onDismissRequest = { deleteFor = null },
            icon = { Icon(Icons.Outlined.Delete, null) },
            title = { Text(stringResource(R.string.rover_vault_delete_title)) },
            text = { Text(f.name, maxLines = 3, overflow = TextOverflow.Ellipsis) },
            confirmButton = {
                TextButton(onClick = {
                    deleteFor = null
                    scope.launch {
                        RoverVault.delete(f)
                        refresh++
                    }
                }) { Text(stringResource(R.string.remove)) }
            },
            dismissButton = {
                TextButton(onClick = { deleteFor = null }) { Text(stringResource(R.string.dismiss)) }
            }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun VaultTile(file: File, onClick: () -> Unit, onLongClick: () -> Unit) {
    val thumbnail by produceState<Bitmap?>(initialValue = null, file) {
        value = withContext(Dispatchers.IO) {
            if (RoverVault.isAudio(file)) null else runCatching {
                MediaMetadataRetriever().run {
                    try {
                        setDataSource(file.absolutePath)
                        // Reducida: a tamaño completo, una bóveda grande agotaba la memoria
                        getFrameAtTime(1_000_000)?.let { full ->
                            val w = 360
                            if (full.width <= w) full
                            else Bitmap.createScaledBitmap(full, w, (full.height * w / full.width).coerceAtLeast(1), true)
                        }
                    } finally {
                        release()
                    }
                }
            }.getOrNull()
        }
    }
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier
            .aspectRatio(0.75f)
            .clip(RoundedCornerShape(16.dp))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
    ) {
        Box {
            thumbnail?.let {
                Image(
                    bitmap = it.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } ?: Icon(
                if (RoverVault.isAudio(file)) Icons.Outlined.MusicNote else Icons.Outlined.PlayCircle,
                null,
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(36.dp)
            )
            Text(
                text = file.nameWithoutExtension,
                style = MaterialTheme.typography.labelSmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.55f))
                    .padding(6.dp),
                color = androidx.compose.ui.graphics.Color.White
            )
        }
    }
}
