package com.example

import com.example.data.NetErrors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NetErrorsTest {
    @Test fun `connection failures are recognised`() {
        assertTrue(NetErrors.isConnectionProblem("HTTP request to https://x.supabase.co/rest/v1/rpc/resolve_due_battles (POST) failed with message: " +
            "Unable to resolve host \"x.supabase.co\": No address associated with hostname"))
        assertTrue(NetErrors.isConnectionProblem("Request timeout has expired"))
        assertTrue(NetErrors.isConnectionProblem("failed to connect to /10.0.0.1 (port 443)"))
        assertFalse(NetErrors.isConnectionProblem("Not enough Gems."))
        assertFalse(NetErrors.isConnectionProblem(null))
    }

    @Test fun `server sentences lose the HTTP wrapper`() {
        assertEquals("No Peace Shields on the Black Soil.",
            NetErrors.clean("HTTP request to https://x.supabase.co/rest/v1/rpc/buy_shield (POST) failed with message: No Peace Shields on the Black Soil."))
        assertEquals("Not enough Gems.", NetErrors.clean("Not enough Gems."))
    }
}
