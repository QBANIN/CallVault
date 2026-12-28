/*
 * CallVault: FOSS call recording, self-contained over embedded ADB
 *  Copyright (C) 2026-present The CallVault Authors
 *  This software is licensed under the GNU General Public License v3 or later, with additional terms as permitted under Section 7.
 *  The full license text is available in the LICENSE file at the root of this project.
 *  This software is distributed WITHOUT ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 */

package com.baba.callvault.ui.screens

import android.os.Parcelable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.baba.callvault.R
import com.baba.callvault.system.net.CleartextConsent
import kotlinx.parcelize.Parcelize

/**
 * One question about plain http to the custom server (W3-G13 §2.5, §17.6), pinned to the host and network it was asked
 * for (checklist Q9): an OK is stored for exactly that pair. [networkKey] null: this network cannot be told apart, so the OK
 * cannot be kept; "Send anyway" then sends only the Test it was asked for.
 */
@Parcelize
data class HttpConsentAsk(val host: String, val isPrivate: Boolean, val networkKey: String?, val forTest: Boolean, val origin: String) : Parcelable {
    companion object {
        fun of(ask: CleartextConsent.Status.Ask, forTest: Boolean) = HttpConsentAsk(ask.host, ask.isPrivate, ask.networkKey, forTest, ask.origin)
    }

    /** Whether "Send anyway" keeps the OK: only a checked Remember on a network that can be told apart. */
    fun kept(remembered: Boolean): Boolean = remembered && networkKey != null
}

/**
 * A tap on the "waiting for your OK" notice ([com.baba.callvault.ui.navigation.NotificationDestination.HttpOk]) asked for the
 * http question (general r1 M1, M3): the router opens Settings at the custom server, and the custom server's rows take it.
 * Process-wide and one-shot, like the router's own requests; a process death drops it, and the row and notice still say where.
 */
object HttpOkQuestion {
    private val asked = kotlinx.coroutines.flow.MutableStateFlow(false)
    val wanted: kotlinx.coroutines.flow.StateFlow<Boolean> = asked

    fun request() {
        asked.value = true
    }

    /** Taken by whoever acts on it; true when it was still asked for. */
    fun take(): Boolean = asked.getAndUpdateFalse()

    /** What a tap on the notice does, for what the custom address needs NOW (general r1 M3: one tap, never a silent wait). */
    enum class OnTap {
        /** Ask now: the dialog opens at once, and its "Send anyway" keeps the OK and queues the waiting recordings again. */
        ASK,

        /** This network already has the OK (or needs none): the waiting recordings are queued again at once. */
        QUEUE_AGAIN,

        /** Not an address anything can be sent to, or its name did not resolve: the field says so; nothing is queued. */
        NOTHING,
    }

    fun onTap(status: CleartextConsent.Status): OnTap = when (status) {
        is CleartextConsent.Status.Ask -> OnTap.ASK
        CleartextConsent.Status.Allowed, CleartextConsent.Status.NoQuestion -> OnTap.QUEUE_AGAIN
        CleartextConsent.Status.Refused, CleartextConsent.Status.Unresolved -> OnTap.NOTHING
    }

    /** The words for a tap on the notice when the address cannot be sent to (general r2 L1); null when it can. */
    fun reasonRes(status: CleartextConsent.Status): Int? = when (status) {
        CleartextConsent.Status.Refused -> R.string.g13a_http_notice_refused
        CleartextConsent.Status.Unresolved -> R.string.g13a_http_notice_unresolved
        else -> null
    }

    private fun kotlinx.coroutines.flow.MutableStateFlow<Boolean>.getAndUpdateFalse(): Boolean {
        while (true) {
            val was = value
            if (compareAndSet(was, false)) return was
        }
    }
}

/**
 * "Send calls without encryption?" Cancel sends nothing; "Send anyway" sends, and keeps the OK for this host on this
 * network only when [onSend] is given a checked "Remember this decision". Unchecked, it saves nothing: the question
 * comes back for the next send.
 */
@Composable
internal fun HttpConsentDialog(ask: HttpConsentAsk, onSend: (remember: Boolean) -> Unit, onCancel: () -> Unit) {
    // Defaulted on: the old always-keep behaviour, now explicit and one tap away from a one-off send.
    var remember by rememberSaveable(ask.origin, ask.networkKey) { mutableStateOf(ask.networkKey != null) }
    val canRemember = ask.networkKey != null
    AlertDialog(
        onDismissRequest = onCancel,
        icon = { Icon(Icons.Filled.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
        title = { Text(stringResource(R.string.g13a_http_consent_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    stringResource(
                        if (ask.isPrivate) R.string.g13a_http_consent_body_private else R.string.g13a_http_consent_body,
                        ask.host,
                    ),
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .minimumInteractiveComponentSize()
                        .toggleable(value = remember && canRemember, enabled = canRemember, role = Role.Checkbox) {
                            remember = it
                        },
                ) {
                    // Display only; the row owns the tap and the semantics (as in WaitlistRow).
                    Checkbox(
                        checked = remember && canRemember,
                        onCheckedChange = null,
                        enabled = canRemember,
                        colors = CheckboxDefaults.colors(checkedColor = MaterialTheme.colorScheme.primary),
                    )
                    Column(Modifier.weight(1f)) {
                        Text(
                            stringResource(R.string.g13a_http_remember_label),
                            style = MaterialTheme.typography.labelLarge,
                        )
                        if (canRemember) {
                            Text(
                                stringResource(R.string.g13a_http_remember_desc, ask.host),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                // A network that cannot be told apart cannot keep the OK: say so, so "Send anyway" is never a silent one-off.
                if (ask.networkKey == null) Text(stringResource(R.string.g13a_http_consent_once), fontWeight = FontWeight.Bold)
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSend(ask.kept(remember)) },
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
            ) { Text(stringResource(R.string.g13a_http_consent_send_anyway)) }
        },
        dismissButton = {
            TextButton(
                onClick = onCancel,
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.primary),
            ) { Text(stringResource(R.string.general_cancel)) }
        },
    )
}

/** A warning under the address while nothing can be sent to it: the tap opens [HttpConsentDialog]. */
@Composable
internal fun HttpConsentWarning(ask: HttpConsentAsk, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    TextButton(
        onClick = onOpen,
        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
        modifier = modifier,
    ) {
        Icon(Icons.Filled.Warning, contentDescription = null)
        Text(stringResource(R.string.g13a_http_consent_cause, ask.host), style = MaterialTheme.typography.bodySmall)
    }
}
