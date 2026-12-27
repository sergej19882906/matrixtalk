package com.matrix.messenger.call.rtc

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.http.Url
import de.connect2x.trixnity.clientserverapi.client.MatrixClientServerApiBaseClient
import de.connect2x.trixnity.clientserverapi.client.UnauthenticatedMatrixClientAuthProvider
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The reading of the state of a room call.
 *
 * A room without a call has no such state event: the homeserver answers 404,
 * and the app must not fall over it (it crashed the chat in every room).
 */
class MatrixRtcApiTest {

    private fun clientOf(
        status: HttpStatusCode,
        body: String,
        expectSuccess: Boolean = false,
    ): HttpClient {
        val engine = MockEngine {
            respond(
                content = body,
                status = status,
                headers = headersOf(HttpHeaders.ContentType, "application/json"),
            )
        }
        return HttpClient(engine) { this.expectSuccess = expectSuccess }
    }

    @Test
    fun aRoomWithoutTheStateEventHasNoMembers() = runBlocking {
        val client = clientOf(
            HttpStatusCode.NotFound,
            """{"errcode":"M_NOT_FOUND","error":"Event not found."}""",
        )
        val api = MatrixRtcApi(client, client)

        val events = api.stateEvents("!room:test", EVENT_MEMBERSHIP)

        assertTrue(events.isEmpty())
    }

    @Test
    fun theRefusedAnswerOfTheClientIsNoStateEventEither() = runBlocking {
        // The client of the SDK refuses the answer itself (expectSuccess).
        val client = clientOf(
            HttpStatusCode.NotFound,
            """{"errcode":"M_NOT_FOUND","error":"Event not found."}""",
            expectSuccess = true,
        )
        val api = MatrixRtcApi(client, client)

        val events = api.stateEvents("!room:test", EVENT_MEMBERSHIP)

        assertTrue(events.isEmpty())
    }

    @Test
    fun trixnityMatrixServerNotFoundIsNoStateEventEither() = runBlocking {
        val engine = MockEngine {
            respond(
                content = """{"errcode":"M_NOT_FOUND","error":"Event not found."}""",
                status = HttpStatusCode.NotFound,
                headers = headersOf(HttpHeaders.ContentType, "application/json"),
            )
        }
        val baseClient = MatrixClientServerApiBaseClient(
            authProvider = UnauthenticatedMatrixClientAuthProvider(Url("https://example.org")),
            httpClientEngine = engine,
        )
        try {
            val api = MatrixRtcApi(baseClient.baseClient, clientOf(HttpStatusCode.OK, "[]"))

            val events = api.stateEvents("!room:test", EVENT_MEMBERSHIP)

            assertTrue(events.isEmpty())
        } finally {
            baseClient.close()
        }
    }

    @Test
    fun theStateEventsAreRead() = runBlocking {
        val client = clientOf(
            HttpStatusCode.OK,
            """[{"type":"org.matrix.msc3401.call.member","state_key":"DEVICE1"}]""",
        )
        val api = MatrixRtcApi(client, client)

        val events = api.stateEvents("!room:test", EVENT_MEMBERSHIP)

        assertEquals(1, events.size)
        assertEquals("DEVICE1", events.first().stringOrNull("state_key"))
    }
}
