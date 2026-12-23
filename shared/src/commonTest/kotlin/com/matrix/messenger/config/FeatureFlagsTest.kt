package com.matrix.messenger.config

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FeatureFlagsTest {
    @Test
    fun defaultsMatchShippedFeatures() {
        assertTrue(FeatureFlag.E2EE_CALLS.defaultEnabled)
        assertTrue(FeatureFlag.WIDGETS.defaultEnabled)
        // SSO has a working deep-link callback since stage 2.
        assertTrue(FeatureFlag.SSO.defaultEnabled)
    }

    @Test
    fun storageKeysAreStableAndResolve() {
        assertEquals(FeatureFlag.WIDGETS, FeatureFlag.fromKey("widgets"))
        assertEquals(FeatureFlag.SSO, FeatureFlag.fromKey("sso"))
        assertNull(FeatureFlag.fromKey("unknown"))
        assertEquals(
            FeatureFlag.entries.size,
            FeatureFlag.entries.map { it.storageKey }.distinct().size,
        )
    }
}
