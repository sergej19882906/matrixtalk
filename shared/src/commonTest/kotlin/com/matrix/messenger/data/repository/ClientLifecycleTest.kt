package com.matrix.messenger.data.repository

import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertFailsWith
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ClientLifecycleTest {
    @Test
    fun nullBuildClosesItsScope() = runTest {
        var scope: ClientScope? = null
        val result = withClientScope<Any> {
            scope = it
            null
        }
        assertNull(result)
        assertTrue(scope?.isStopped == true)
    }

    @Test
    fun failedBuildClosesItsScopeAndRethrowsTheOriginalFailure() = runTest {
        var scope: ClientScope? = null
        val failure = assertFailsWith<IllegalStateException> {
            withClientScope<Any> {
                scope = it
                throw IllegalStateException("boom")
            }
        }
        assertTrue(failure.message == "boom")
        assertTrue(scope?.isStopped == true)
    }

    @Test
    fun scopeNotStoppedFailureFromBuildStillClosesTheScope() = runTest {
        var scope: ClientScope? = null
        val failure = assertFailsWith<ClientScopeNotStoppedException> {
            withClientScope<Any> {
                scope = it
                throw ClientScopeNotStoppedException("test")
            }
        }
        assertEquals("test", failure.message)
        assertTrue(scope?.isStopped == true, "scope=$scope, failure=${failure.message}, cause=${failure.cause}")
    }

    @Test
    fun successfulBuildTransfersScopeOwnershipToTheCaller() = runTest {
        val scope = assertNotNull(withClientScope<ClientScope> { it })
        assertFalse(scope.isStopped)
        scope.close()
        assertTrue(scope.isStopped)
    }
}
