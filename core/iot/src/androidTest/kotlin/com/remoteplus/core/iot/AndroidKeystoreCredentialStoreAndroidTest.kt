package com.remoteplus.core.iot

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.remoteplus.core.iot.security.AndroidKeystoreCredentialStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AndroidKeystoreCredentialStoreAndroidTest {

    @Test
    fun encryptsAndDecryptsIoTLocalKeyWithAndroidKeystoreAndRejectsPathTraversal() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val store = AndroidKeystoreCredentialStore(context)
        val ref = "tuya_test_device_x7pro"
        val secret = "ab12cd34ef56gh78"

        store.removeSecret(ref)
        assertFalse(store.hasSecret(ref))

        assertTrue(store.putSecret(ref, secret))
        assertTrue(store.hasSecret(ref))
        assertEquals(secret, store.getSecret(ref))

        // Path traversal ref must be strictly rejected
        assertFalse(store.putSecret("../escape", secret))
        assertNull(store.getSecret("../escape"))

        store.removeSecret(ref)
        assertFalse(store.hasSecret(ref))
        assertNull(store.getSecret(ref))
    }
}
