package com.foxhole.vpn.ui

import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.foundation.text.input.maxLength
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.foxhole.vpn.R
import com.foxhole.vpn.router.RouterIoOperation
import com.foxhole.vpn.router.RouterPinEntryGate
import com.foxhole.vpn.router.RouterWizardError
import com.foxhole.vpn.router.readRouterSshPrivateKey
import com.foxhole.vpn.router.routerSshPrivateKeyBytes
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import java.io.IOException
import com.foxhole.vpn.ui.VpnSoftSecondaryAction as OutlinedButton

internal typealias VpnRouterLoginLayout = @Composable (
    Boolean,
    @Composable RowScope.() -> Unit,
    @Composable ColumnScope.() -> Unit,
    @Composable ColumnScope.() -> Unit,
) -> Unit

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun VpnRouterLoginSheet(
    installed: Boolean,
    gateway: String,
    busy: Boolean,
    onSubmit: suspend (address: String, credential: CharArray) -> Unit,
    onFailure: () -> Unit,
    onKeySubmit: (suspend (address: String, privateKey: ByteArray, passphrase: CharArray) -> Unit)? = null,
    addressEditable: Boolean = true,
    onClose: (() -> Unit)? = null,
    onBack: (() -> Unit)? = null,
    packageVersion: String? = null,
    active: Boolean = true,
    layout: VpnRouterLoginLayout? = null,
    pinCooldownUntilMs: Long? = null,
    pinError: RouterWizardError? = null,
) {
    val address = remember { TextFieldState(gateway) }
    val scope = rememberCoroutineScope()
    val form = remember(installed, scope) { RouterLoginForm(installed, scope) }
    val credential = form.credential
    val context = LocalContext.current
    val view = LocalView.current
    DisposableEffect(form) { onDispose { form.dispose() } }
    fun readKey(read: (RouterIoOperation) -> ByteArray) = form.readKey(busy, read)

    val keyFile = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            readKey { operation ->
                val source = context.contentResolver.openInputStream(uri) ?: throw IOException("router_key_read_failed")
                operation.register(source)
                source.use(::readRouterSshPrivateKey)
            }
        }
    }
    val cooldown by rememberRouterPinCooldown(pinCooldownUntilMs)
    val ready = form.credentialsReady(cooldown, address)
    fun submit() = form.submit(active, busy, cooldown, address, onSubmit, onKeySubmit, onFailure)

    RouterPinAttemptEffects(installed, form, active, busy, cooldown, pinError, view, ::submit)
    if (installed) {
        RouterInstalledPin(form, address, active, busy, cooldown, pinError, pinCooldownUntilMs, packageVersion, onClose ?: onBack)
        return
    }
    val render: VpnRouterLoginLayout = layout ?: { working, headerActions, footer, content ->
        VpnRouterSheetContent(
            R.string.vpn_router_password,
            R.drawable.lin_router,
            titleHelp = R.string.router_help_password,
            busy = working,
            actions = headerActions,
            footer = footer,
            content = content
        )
    }
    render(
        !form.canEdit(busy),
        {},
        {
            OutlinedButton(
                onClick = ::submit,
                enabled = !busy && !form.submitting && ready,
                modifier = Modifier.fillMaxWidth().heightIn(min = if (layout == null) 52.dp else 48.dp),
                border = BorderStroke(
                    1.5.dp,
                    if (layout != null) routerConnectColor() else MaterialTheme.colorScheme.outline
                ),
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor =
                    if (layout != null) routerConnectColor() else MaterialTheme.colorScheme.primary
                ),
            ) { Text(stringResource(R.string.vpn_router_check)) }
        },
        {
            RouterSshCredentialFields(form, address, addressEditable, busy, onKeySubmit != null, context, view, {
                keyFile.launch("*/*")
            }, ::readKey)
        },
    )
}

@Composable
private fun RouterSshKeyOptions(
    form: RouterLoginForm,
    busy: Boolean,
    context: Context,
    view: View,
    chooseFile: () -> Unit,
    readKey: ((RouterIoOperation) -> ByteArray) -> Unit,
) {
    OutlinedButton(
        colors = vpnNeutralOutlinedButtonColors(),
        onClick = {
            chooseFile()
        },
        enabled = form.canEdit(busy),
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
    ) {
        Text(stringResource(R.string.router_ssh_key_file))
    }
    OutlinedButton(
        colors = vpnNeutralOutlinedButtonColors(),
        onClick = {
            try {
                if (!view.hasWindowFocus()) throw IOException("router_clipboard_focus")
                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                val clip = clipboard.primaryClip
                val text = clip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.text
                    ?: throw IOException("router_clipboard_empty")
                readKey { _ -> routerSshPrivateKeyBytes(text) }
            } catch (
                _: IOException
            ) { form.markReadFailed() } catch (_: SecurityException) { form.markReadFailed() }
        },
        enabled = form.canEdit(busy),
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
    ) {
        Text(stringResource(R.string.router_ssh_key_paste))
    }
    if (form.hasKey) {
        Text(stringResource(R.string.router_ssh_key_loaded), style = MaterialTheme.typography.bodySmall)
        TextButton(
            colors = vpnNeutralTextButtonColors(),
            onClick = {
                form.clearKey()
                form.credential.edit { replace(0, length, "") }
            },
            enabled = form.canEdit(busy)
        ) {
            Text(
                stringResource(R.string.router_ssh_use_password)
            )
        }
    }
    if (form.keyReadFailed) {
        Text(
            stringResource(R.string.router_ssh_key_error),
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodySmall
        )
    }
}

@Composable
private fun RouterPinAttemptEffects(
    installed: Boolean,
    form: RouterLoginForm,
    active: Boolean,
    busy: Boolean,
    cooldown: Int,
    pinError: RouterWizardError?,
    view: View,
    submit: () -> Unit,
) {
    val credential = form.credential
    val autoSubmitAllowed by rememberUpdatedState(
        active && !busy && !form.submitting && !form.readingKey && cooldown == 0
    )
    val currentSubmit by rememberUpdatedState(submit)
    LaunchedEffect(installed, credential) {
        if (installed) {
            val gate = RouterPinEntryGate()
            snapshotFlow { credential.text.length }.collect { length ->
                if (gate.observe(length, autoSubmitAllowed)) currentSubmit()
            }
        }
    }
    LaunchedEffect(installed, pinError, busy, form.submitting, form.pinAttempt) {
        if (!installed || busy || form.submitting) return@LaunchedEffect
        if (pinError == RouterWizardError.PIN && form.pinAttempt > form.rejectedAttempt) {
            form.markRejected()
            credential.edit { replace(0, length, "") }
            view.performHapticFeedback(
                if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.REJECT else HapticFeedbackConstants.LONG_PRESS
            )
        }
    }
}

@Composable
private fun RouterKeyPasswordLabel(
    form: RouterLoginForm,
) {
    Text(
        stringResource(
            when {
                form.hasKey -> R.string.router_ssh_key_passphrase
                else -> R.string.vpn_router_password
            }
        )
    )
}

@Composable
private fun RouterInstalledPin(
    form: RouterLoginForm,
    address: TextFieldState,
    active: Boolean,
    busy: Boolean,
    cooldown: Int,
    pinError: RouterWizardError?,
    pinCooldownUntilMs: Long?,
    packageVersion: String?,
    onClose: (() -> Unit)?,
) {
    VpnRouterPinEntry(
        address = address.text.toString(),
        packageVersion = packageVersion,
        credential = form.credential,
        active = active,
        enabled = !busy && !form.submitting && cooldown == 0,
        retryAfterSeconds = cooldown,
        refocusGeneration = form.rejectedAttempt,
        authorizing = active && form.pinAttempt > 0 && (busy || form.submitting),
        errorLabel = pinError?.takeIf { !busy && !form.submitting }
            ?.takeUnless { it == RouterWizardError.LOCKED && pinCooldownUntilMs != null && cooldown == 0 }
            ?.let(::routerWizardErrorLabel),
        onClose = onClose,
    )
}

@Composable
private fun RouterSshCredentialFields(
    form: RouterLoginForm,
    address: TextFieldState,
    addressEditable: Boolean,
    busy: Boolean,
    keyLoginAvailable: Boolean,
    context: android.content.Context,
    view: android.view.View,
    chooseKeyFile: () -> Unit,
    readKey: ((RouterIoOperation) -> ByteArray) -> Unit,
) {
    Text(stringResource(R.string.vpn_router_root_login))
    if (addressEditable) {
        OutlinedTextField(
            state = address,
            textStyle = MaterialTheme.typography.bodyLarge.copy(
                textDirection = androidx.compose.ui.text.style.TextDirection.Ltr
            ),
            modifier = Modifier.fillMaxWidth(),
            enabled = addressEditable && form.canEdit(busy),
            lineLimits = TextFieldLineLimits.SingleLine,
            inputTransformation = InputTransformation.maxLength(253),
            label = { Text(stringResource(R.string.vpn_router_address)) },
        )
    }
    if (keyLoginAvailable) {
        RouterSshKeyOptions(
            form,
            busy,
            context,
            view,
            chooseFile = chooseKeyFile,
            readKey = readKey
        )
    }
    OutlinedSecureTextField(
        state = form.credential,
        modifier = Modifier.fillMaxWidth(),
        enabled = form.canEdit(busy),
        inputTransformation = InputTransformation.maxLength(1024),
        textObfuscationMode = TextObfuscationMode.Hidden,
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Password
        ),
        label = {
            RouterKeyPasswordLabel(form)
        },
    )
}

private fun RouterLoginForm.credentialsReady(cooldown: Int, address: TextFieldState): Boolean =
    cooldown == 0 && !readingKey && address.text.isNotBlank() && hasValidCredential()
