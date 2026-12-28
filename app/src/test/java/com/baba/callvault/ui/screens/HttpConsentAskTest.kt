/*
 * CallVault: FOSS call recording, self-contained over embedded ADB
 *  Copyright (C) 2026-present The CallVault Authors
 *  This software is licensed under the GNU General Public License v3 or later, with additional terms as permitted under Section 7.
 *  The full license text is available in the LICENSE file at the root of this project.
 *  This software is distributed WITHOUT ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 */

package com.baba.callvault.ui.screens

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** D6: "Send anyway" grants only when Remember is checked on a network that can be told apart. */
class HttpConsentAskTest {

    private fun ask(networkKey: String?) =
        HttpConsentAsk(host = "192.168.1.5", isPrivate = true, networkKey = networkKey, forTest = false, origin = "192.168.1.5:8000")

    @Test
    fun `checked Remember on a distinguishable network keeps the OK`() {
        assertTrue(ask("wifi:home").kept(remembered = true))
    }

    @Test
    fun `unchecked Remember grants nothing, even on a distinguishable network`() {
        assertFalse(ask("wifi:home").kept(remembered = false))
    }

    @Test
    fun `a network that cannot be told apart keeps nothing, checked or not`() {
        assertFalse(ask(null).kept(remembered = true))
        assertFalse(ask(null).kept(remembered = false))
    }
}
