package io.github.ghostedlol.ultilauncher.ui.authenticator

import androidx.compose.ui.semantics.contentDescription
import androidx.compose.material3.minimumInteractiveComponentSize
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.ContextWrapper
import android.os.PersistableBundle
import android.view.WindowManager
import android.widget.Toast
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import io.github.ghostedlol.ultilauncher.data.authenticator.Otp
import io.github.ghostedlol.ultilauncher.data.authenticator.OtpAccount
import io.github.ghostedlol.ultilauncher.data.authenticator.OtpType
import io.github.ghostedlol.ultilauncher.ui.components.AccentPill
import io.github.ghostedlol.ultilauncher.ui.components.IconChip
import io.github.ghostedlol.ultilauncher.ui.components.LineIcon
import io.github.ghostedlol.ultilauncher.ui.components.LineIcons
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherColors
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherShapes
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherTheme
import io.github.ghostedlol.ultilauncher.ui.theme.serif
import io.github.ghostedlol.ultilauncher.ui.theme.ui
import kotlinx.coroutines.delay

private const val AUTHENTICATORS = BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.DEVICE_CREDENTIAL

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/** In-app TOTP viewer. Secrets are decrypted only after a biometric / screen-lock check and dropped when closed. */
@Composable
fun AuthenticatorScreen(onClose: () -> Unit, modifier: Modifier = Modifier, viewModel: AuthenticatorViewModel = hiltViewModel()) {
    val context = LocalContext.current
    val activity = context.findActivity()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val type = LauncherTheme.type
    var confirmRemove by remember { mutableStateOf<OtpAccount?>(null) }
    var promptActive by remember { mutableStateOf(false) }

    // Keep codes out of screenshots and the recents thumbnail.
    DisposableEffect(activity) {
        activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        onDispose {
            activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
            viewModel.lock()
        }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { viewModel.lock() }

    fun authenticate() {
        val host = activity as? FragmentActivity ?: return
        if (promptActive) return
        if (BiometricManager.from(host).canAuthenticate(AUTHENTICATORS) != BiometricManager.BIOMETRIC_SUCCESS) {
            viewModel.authenticationFailed("Set a screen lock or fingerprint in Android settings to use Authenticator")
            return
        }
        promptActive = true
        val prompt = BiometricPrompt(
            host,
            ContextCompat.getMainExecutor(host),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    promptActive = false
                    viewModel.authenticated()
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    promptActive = false
                    viewModel.authenticationFailed(
                        if (errorCode == BiometricPrompt.ERROR_USER_CANCELED || errorCode == BiometricPrompt.ERROR_CANCELED) null else errString.toString(),
                    )
                }
            },
        )
        prompt.authenticate(
            BiometricPrompt.PromptInfo.Builder()
                .setTitle("Unlock Authenticator")
                .setSubtitle("Codes stay encrypted until you confirm it's you")
                .setAllowedAuthenticators(AUTHENTICATORS)
                .build(),
        )
    }

    LaunchedEffect(Unit) {
        viewModel.authRequests.collect { authenticate() }
    }
    LaunchedEffect(Unit) { viewModel.unlock() }
    LaunchedEffect(state.message) {
        state.message?.let {
            Toast.makeText(context, it, Toast.LENGTH_LONG).show()
            viewModel.messageShown()
        }
    }

    fun scan() {
        val options = GmsBarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_QR_CODE).build()
        GmsBarcodeScanning.getClient(context, options).startScan()
            .addOnSuccessListener { barcode -> barcode.rawValue?.let(viewModel::importScanned) }
            .addOnFailureListener { e ->
                // Cancelled scans also land here; only report real failures.
                if (e.message?.contains("cancel", ignoreCase = true) != true) {
                    Toast.makeText(context, "Couldn't open the scanner. Is Google Play services up to date?", Toast.LENGTH_LONG).show()
                }
            }
    }

    Column(
        modifier
            .fillMaxSize()
            .background(LauncherColors.Background)
            .windowInsetsPadding(WindowInsets.statusBars.union(WindowInsets(top = 8.dp)))
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(horizontal = 16.dp),
    ) {
        Row(Modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Authenticator", style = type.serif(26.sp), modifier = Modifier.weight(1f).semantics { heading() })
            if (state.unlocked) AccentPill("Scan QR", ::scan)
            Box(
                Modifier.minimumInteractiveComponentSize().size(40.dp).clip(CircleShape).background(LauncherColors.SearchPill)
                    .clickable(onClickLabel = "Close Authenticator", role = Role.Button, onClick = onClose),
                contentAlignment = Alignment.Center,
            ) { LineIcon(LineIcons.CLOSE, LauncherColors.IconLight, size = 18.dp, contentDescription = "Close") }
        }

        when {
            state.unreadable -> Notice(
                "Authenticator data can't be decrypted",
                "Your lock screen or biometrics changed in a way that destroyed the key. Reset and import your accounts again.",
                "Reset",
                viewModel::reset,
            )
            !state.unlocked -> Notice(
                "Locked",
                "Confirm it's you to show your codes.",
                "Unlock",
            ) { viewModel.unlock() }
            state.accounts.isEmpty() -> Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("No accounts yet", style = type.ui(16.sp, weight = FontWeight.Medium))
                Text(
                    "In Google Authenticator: ⋮ → Transfer accounts → Export accounts, then scan that QR code here. " +
                        "You can also scan any normal otpauth:// QR code. Exports with several QR codes: scan each one.",
                    style = type.ui(13.sp, LauncherColors.TextMuted),
                )
                AccentPill("Scan QR", ::scan)
            }
            else -> Codes(
                accounts = state.accounts,
                onCopy = { copyCode(context, it) },
                onNext = viewModel::nextCounter,
                onLongPress = { confirmRemove = it },
            )
        }
    }

    confirmRemove?.let { account ->
        AlertDialog(
            onDismissRequest = { confirmRemove = null },
            title = { Text("Remove ${account.title}?") },
            text = { Text("This only removes it from here. Make sure you can still sign in to the service without this code.") },
            confirmButton = { TextButton({ viewModel.remove(account); confirmRemove = null }) { Text("Remove") } },
            dismissButton = { TextButton({ confirmRemove = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun Notice(title: String, body: String, action: String, onAction: () -> Unit) {
    val type = LauncherTheme.type
    Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(title, style = type.ui(16.sp, weight = FontWeight.Medium))
        Text(body, style = type.ui(13.sp, LauncherColors.TextMuted))
        AccentPill(action, onAction)
    }
}

@Composable
private fun Codes(accounts: List<OtpAccount>, onCopy: (String) -> Unit, onNext: (OtpAccount) -> Unit, onLongPress: (OtpAccount) -> Unit) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) {
        // Tick once a second, but only while the activity is started (not behind another app).
        lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.STARTED) {
            while (true) {
                now = System.currentTimeMillis()
                delay(1000 - now % 1000)
            }
        }
    }
    LazyColumn(Modifier.fillMaxSize().clip(LauncherShapes.Tile).background(LauncherColors.Tile)) {
        items(accounts, key = { it.identity }) { account -> CodeRow(account, now, onCopy, onNext, onLongPress) }
        item { Spacer(Modifier.height(8.dp)) }
    }
}

@Composable
private fun CodeRow(account: OtpAccount, now: Long, onCopy: (String) -> Unit, onNext: (OtpAccount) -> Unit, onLongPress: (OtpAccount) -> Unit) {
    val type = LauncherTheme.type
    val code = Otp.code(account, now)
    val left = Otp.secondsLeft(now, account.period)
    val urgent = account.type == OtpType.Totp && left <= 5
    Row(
        Modifier
            .fillMaxWidth()
            .combinedClickable(
                onClickLabel = "Copy code",
                role = Role.Button,
                onLongClickLabel = "Remove account",
                onLongClick = { onLongPress(account) },
                onClick = { onCopy(code) },
            )
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(account.title, style = type.ui(14.sp, weight = FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (account.subtitle.isNotEmpty()) {
                Text(account.subtitle, style = type.ui(12.sp, LauncherColors.TextMuted), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Text(
                Otp.grouped(code),
                style = type.ui(26.sp, if (urgent) LauncherColors.IconRed else LauncherColors.Accent, FontWeight.Medium),
                modifier = Modifier.padding(top = 2.dp),
            )
        }
        if (account.type == OtpType.Totp) {
            CountdownRing(left, account.period, urgent)
        } else {
            Box(
                Modifier.minimumInteractiveComponentSize().size(40.dp).clip(CircleShape).background(LauncherColors.SearchPill)
                    .clickable(onClickLabel = "Next code", role = Role.Button) { onNext(account) },
                contentAlignment = Alignment.Center,
            ) { LineIcon(LineIcons.REFRESH, LauncherColors.IconLight, size = 18.dp, contentDescription = "Next code") }
        }
    }
}

@Composable
private fun CountdownRing(secondsLeft: Int, period: Int, urgent: Boolean) {
    val track = LauncherColors.Divider
    val color = if (urgent) LauncherColors.IconRed else LauncherColors.Accent
    Box(Modifier.size(34.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = 3.dp.toPx()
            val inset = stroke / 2
            val arcSize = Size(size.width - stroke, size.height - stroke)
            drawArc(track, 0f, 360f, false, Offset(inset, inset), arcSize, style = Stroke(stroke))
            drawArc(color, -90f, 360f * secondsLeft / period, false, Offset(inset, inset), arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
        }
        Text(secondsLeft.toString(), style = LauncherTheme.type.ui(11.sp, LauncherColors.TextMuted), modifier = Modifier.semantics { contentDescription = "$secondsLeft seconds left" })
    }
}

/** Copies [code] with the clipboard's "sensitive" flag so previews and clipboard history hide it. */
private fun copyCode(context: Context, code: String) {
    val clip = ClipData.newPlainText("Authenticator code", code)
    clip.description.extras = PersistableBundle().apply {
        // ClipDescription.EXTRA_IS_SENSITIVE (API 33); the same key is honoured by the keyboard on 31-32.
        putBoolean("android.content.extra.IS_SENSITIVE", true)
    }
    (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(clip)
    Toast.makeText(context, "Code copied", Toast.LENGTH_SHORT).show()
}
