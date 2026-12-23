package com.freevibe.ui.components

import android.content.Context
import android.net.Uri
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.freevibe.R
import com.freevibe.service.ContactRingtoneRestoreResult
import com.freevibe.service.ContactRingtoneRestoreStatus

/** A picked backup that names [contactCount] contact ringtones Aura can't put back yet. */
data class ContactsPermissionRequest(
    val backupUri: Uri,
    val contactCount: Int,
)

/**
 * Says why a restore is about to ask for contacts access. Leaving it any other way than "Continue"
 * restores the rest of the backup and reports the contact ringtones as waiting on the permission.
 */
@Composable
internal fun ContactsPermissionDialog(contactCount: Int, onContinue: () -> Unit, onSkip: () -> Unit) {
    AlertDialog(
        onDismissRequest = onSkip,
        title = { Text(stringResource(R.string.settings_library_contacts_permission_title)) },
        text = {
            Text(pluralStringResource(R.plurals.settings_library_contacts_permission_body, contactCount, contactCount))
        },
        confirmButton = {
            TextButton(onClick = onContinue) { Text(stringResource(R.string.permission_continue)) }
        },
        dismissButton = {
            TextButton(onClick = onSkip) { Text(stringResource(R.string.permission_not_now)) }
        },
    )
}

/**
 * One line per outcome, with every contact named. A ringtone that wasn't put back is something
 * the user has to fix by hand, so none of them hides behind "and more".
 */
internal fun contactRingtoneReport(context: Context, results: List<ContactRingtoneRestoreResult>): List<String> {
    val separator = context.getString(R.string.settings_library_contact_ringtone_separator)
    return results
        .groupBy { it.status }
        .toSortedMap(compareBy { it.ordinal })
        .map { (status, rows) ->
            val names = rows.map { row ->
                if (row.soundLabel.isBlank()) {
                    row.contactLabel
                } else {
                    context.getString(
                        R.string.settings_library_contact_ringtone_row,
                        row.contactLabel,
                        row.soundLabel,
                    )
                }
            }.sorted().joinToString(separator)
            context.resources.getQuantityString(
                when (status) {
                    ContactRingtoneRestoreStatus.RESTORED ->
                        R.plurals.settings_library_contact_ringtones_restored
                    ContactRingtoneRestoreStatus.MISSING_CONTACT ->
                        R.plurals.settings_library_contact_ringtones_missing_contact
                    ContactRingtoneRestoreStatus.AMBIGUOUS_CONTACT ->
                        R.plurals.settings_library_contact_ringtones_ambiguous
                    ContactRingtoneRestoreStatus.MISSING_SOUND ->
                        R.plurals.settings_library_contact_ringtones_missing_sound
                    ContactRingtoneRestoreStatus.WAITING_FOR_WIFI ->
                        R.plurals.settings_library_contact_ringtones_waiting_for_wifi
                    ContactRingtoneRestoreStatus.DOWNLOAD_LIMIT ->
                        R.plurals.settings_library_contact_ringtones_download_limit
                    ContactRingtoneRestoreStatus.PERMISSION_MISSING ->
                        R.plurals.settings_library_contact_ringtones_no_permission
                    ContactRingtoneRestoreStatus.WRITE_FAILED ->
                        R.plurals.settings_library_contact_ringtones_write_failed
                },
                rows.size,
                rows.size,
                names,
            )
        }
}
