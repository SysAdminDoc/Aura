package com.freevibe.ui.screens.settings

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.freevibe.R
import com.freevibe.data.model.OwnSource
import com.freevibe.data.model.OwnSourceAddress
import com.freevibe.data.model.parseOwnSourceAddress
import com.freevibe.data.repository.OwnSourceProblem
import com.freevibe.data.repository.OwnSourceStatus
import com.freevibe.ui.theme.AuraShapes

/** Settings > Services > Your own sources. */
@Composable
internal fun OwnSourcesDialog(onDismiss: () -> Unit, viewModel: OwnSourcesViewModel = hiltViewModel()) {
    val context = LocalContext.current
    val sources by viewModel.sources.collectAsStateWithLifecycle()
    val switchedOn by viewModel.switchedOn.collectAsStateWithLifecycle()
    val statuses by viewModel.statuses.collectAsStateWithLifecycle()
    val removedSource by viewModel.removedSource.collectAsStateWithLifecycle()
    val saveFailed by viewModel.saveFailed.collectAsStateWithLifecycle()
    val askForLocalNetwork = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            viewModel.check()
        } else {
            // Android stops asking after two refusals. Its own page for Aura still has the switch.
            runCatching {
                context.startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)),
                )
            }
        }
    }
    LaunchedEffect(viewModel) { viewModel.check() }

    OwnSourcesDialogContent(
        sources = sources,
        switchedOn = switchedOn,
        statuses = statuses,
        removedSource = removedSource,
        saveFailed = saveFailed,
        onSwitch = { viewModel.setSwitchedOn(it) },
        onAdd = { viewModel.add(it) },
        onRemove = { viewModel.remove(it) },
        onUndo = { viewModel.undoRemove() },
        onCheck = { viewModel.check() },
        onAllowLocalNetwork = { askForLocalNetwork.launch(Manifest.permission.ACCESS_LOCAL_NETWORK) },
        onDismiss = onDismiss,
    )
}

@Composable
internal fun OwnSourcesDialogContent(
    sources: List<OwnSource>,
    switchedOn: Boolean,
    statuses: Map<String, OwnSourceStatus>,
    removedSource: OwnSource?,
    saveFailed: Boolean,
    onSwitch: (Boolean) -> Unit,
    onAdd: (OwnSourceAddress.Usable) -> Unit,
    onRemove: (OwnSource) -> Unit,
    onUndo: () -> Unit,
    onCheck: () -> Unit,
    onAllowLocalNetwork: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.own_sources_title)) },
        text = {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .imePadding(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    stringResource(R.string.own_sources_description),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (sources.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .toggleable(value = switchedOn, role = Role.Switch, onValueChange = onSwitch),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            stringResource(R.string.own_sources_switch),
                            modifier = Modifier.weight(1f).padding(end = 12.dp),
                            style = MaterialTheme.typography.bodyLarge,
                        )
                        Switch(checked = switchedOn, onCheckedChange = null)
                    }
                }
                sources.forEach { source ->
                    OwnSourceRow(source, switchedOn, statuses[source.id], onRemove, onAllowLocalNetwork)
                }
                if (removedSource != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            stringResource(R.string.own_sources_removed, removedSource.label),
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        TextButton(onClick = onUndo) { Text(stringResource(R.string.common_undo)) }
                    }
                }
                AddOwnSourceForm(saveFailed, onAdd)
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_close)) }
        },
        dismissButton = if (sources.isEmpty() || !switchedOn) {
            null
        } else {
            { TextButton(onClick = onCheck) { Text(stringResource(R.string.own_sources_check)) } }
        },
    )
}

@Composable
private fun OwnSourceRow(
    source: OwnSource,
    switchedOn: Boolean,
    lastStatus: OwnSourceStatus?,
    onRemove: (OwnSource) -> Unit,
    onAllowLocalNetwork: () -> Unit,
) {
    val status = if (switchedOn) lastStatus ?: OwnSourceStatus.Checking else null
    val problem = (status as? OwnSourceStatus.Failed)?.problem
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(
                source.label,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            when (status) {
                null, OwnSourceStatus.Checking -> Text(
                    stringResource(if (status == null) R.string.own_sources_not_checked else R.string.own_sources_checking),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                is OwnSourceStatus.Ready -> Text(
                    pluralStringResource(R.plurals.own_sources_ready, status.pictures, status.pictures),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                is OwnSourceStatus.Failed -> Text(
                    stringResource(status.problem.message),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            if (problem == OwnSourceProblem.LOCAL_NETWORK) {
                TextButton(onClick = onAllowLocalNetwork) { Text(stringResource(R.string.own_sources_allow)) }
            }
        }
        IconButton(onClick = { onRemove(source) }) {
            Icon(
                Icons.Default.Delete,
                contentDescription = stringResource(R.string.own_sources_remove, source.label),
            )
        }
    }
}

@Composable
private fun AddOwnSourceForm(saveFailed: Boolean, onAdd: (OwnSourceAddress.Usable) -> Unit) {
    var address by rememberSaveable { mutableStateOf("") }
    var userName by rememberSaveable { mutableStateOf("") }
    // Not saveable: Android writes saved state outside the app.
    var password by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<Int?>(null) }

    OutlinedTextField(
        value = address,
        onValueChange = {
            address = it
            problem = null
        },
        modifier = Modifier.fillMaxWidth(),
        label = { Text(stringResource(R.string.own_sources_address)) },
        placeholder = { Text("https://") },
        singleLine = true,
        isError = problem != null,
        supportingText = problem?.let { { Text(stringResource(it)) } },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next),
    )
    OutlinedTextField(
        value = userName,
        onValueChange = { userName = it },
        modifier = Modifier.fillMaxWidth(),
        label = { Text(stringResource(R.string.own_sources_user_name)) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next),
    )
    OutlinedTextField(
        value = password,
        onValueChange = { password = it },
        modifier = Modifier.fillMaxWidth(),
        label = { Text(stringResource(R.string.own_sources_password)) },
        singleLine = true,
        isError = saveFailed,
        supportingText = if (saveFailed) ({ Text(stringResource(R.string.own_sources_save_failed)) }) else null,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
        visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
        trailingIcon = {
            IconButton(onClick = { passwordVisible = !passwordVisible }) {
                Icon(
                    imageVector = if (passwordVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                    contentDescription = stringResource(
                        if (passwordVisible) R.string.own_sources_hide_password else R.string.own_sources_show_password,
                    ),
                )
            }
        },
    )
    Button(
        onClick = {
            when (val parsed = parseOwnSourceAddress(address)) {
                OwnSourceAddress.Cleartext -> problem = R.string.own_sources_address_cleartext
                OwnSourceAddress.Invalid -> problem = R.string.own_sources_address_invalid
                is OwnSourceAddress.Usable -> {
                    // What's typed in the two fields wins over a login written into the address.
                    onAdd(
                        if (userName.isBlank() && password.isEmpty()) {
                            parsed
                        } else {
                            parsed.copy(userName = userName.trim(), password = password)
                        },
                    )
                    address = ""
                    userName = ""
                    password = ""
                }
            }
        },
        enabled = address.isNotBlank(),
        shape = AuraShapes.Medium,
    ) {
        Text(stringResource(R.string.own_sources_add))
    }
}
