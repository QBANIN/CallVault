/*
 * CallVault: FOSS call recording, self-contained over embedded ADB
 *  Copyright (C) 2026-present The CallVault Authors
 *  This software is licensed under the GNU General Public License v3 or later, with additional terms as permitted under Section 7.
 *  The full license text is available in the LICENSE file at the root of this project.
 *  This software is distributed WITHOUT ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 */

package com.baba.callvault.ui.screens

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.baba.callvault.R
import com.baba.callvault.data.AppPreferences
import com.baba.callvault.system.net.CleartextConsent
import com.baba.callvault.system.net.CustomServerNet
import com.baba.callvault.transcription.HttpOkRequeue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Feature 1 (proactive): the remembered http decision, visible and reversible. Only an http non-loopback
 * address that asks or is already allowed shows it; https/loopback/invalid/refused/unresolved hide it.
 * Kept out of [CloudServiceDetails] so its plain `remember` state does not count against the dialog-file
 * saveable-state ratchet (this file shows no dialog).
 */
@Composable
internal fun HttpIgnoreRow(baseUrl: String, preferences: AppPreferences, refreshKey: Int) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var httpStatus by remember { mutableStateOf<CleartextConsent.Status?>(null) }
    var httpConsentBump by remember { mutableStateOf(0) }

    // What the address needs, read off the main thread (a bounded name lookup) a moment after the last keystroke,
    // and again after each flip of this row or a dialog grant ([refreshKey]).
    LaunchedEffect(baseUrl, refreshKey, httpConsentBump) {
        delay(HTTP_IGNORE_DEBOUNCE_MS)
        httpStatus = withContext(Dispatchers.IO) { CustomServerNet.status(context, baseUrl) }
    }

    when (val status = httpStatus) {
        is CleartextConsent.Status.Ask -> {
            val host = CleartextConsent.hostOf(baseUrl).orEmpty()
            SettingsToggleRow(
                icon = Icons.Filled.Warning,
                label = stringResource(R.string.g13a_http_ignore_label),
                description = if (status.networkKey != null) {
                    stringResource(R.string.g13a_http_ignore_ask_desc, host)
                } else {
                    stringResource(R.string.g13a_http_consent_once)
                },
                checked = false,
                enabled = status.networkKey != null,
                descriptionBelow = true,
                keepDescriptionInline = true,
                onCheckedChange = { on ->
                    if (!on) return@SettingsToggleRow
                    scope.launch {
                        withContext(Dispatchers.IO) {
                            preferences.grantCustomHttpConsent(status.origin, status.networkKey!!, status.isPrivate)
                            HttpOkRequeue.afterOk(context)
                        }
                        httpConsentBump++
                    }
                },
            )
        }
        CleartextConsent.Status.Allowed -> {
            val host = CleartextConsent.hostOf(baseUrl).orEmpty()
            SettingsToggleRow(
                icon = Icons.Filled.Warning,
                label = stringResource(R.string.g13a_http_ignore_label),
                description = stringResource(R.string.g13a_http_ignore_remembered_desc, host),
                checked = true,
                descriptionBelow = true,
                keepDescriptionInline = true,
                onCheckedChange = { on ->
                    if (on) return@SettingsToggleRow
                    // One reset forgets the OK on every network for this origin; the warning comes back.
                    scope.launch {
                        withContext(Dispatchers.IO) { preferences.clearCustomHttpConsent() }
                        httpConsentBump++
                    }
                },
            )
        }
        else -> Unit
    }
}

/** How long after the last keystroke the http address is classified (a name lookup, bounded to 2 s). */
private const val HTTP_IGNORE_DEBOUNCE_MS = 600L
