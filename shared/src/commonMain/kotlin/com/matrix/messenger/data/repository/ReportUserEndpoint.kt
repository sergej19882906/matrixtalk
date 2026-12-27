package com.matrix.messenger.data.repository

import io.ktor.resources.Resource
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import de.connect2x.trixnity.core.HttpMethod
import de.connect2x.trixnity.core.HttpMethodType
import de.connect2x.trixnity.core.MatrixEndpoint

/**
 * POST /_matrix/client/v3/users/{userId}/report — request models for the raw
 * authenticated endpoint used by the repository.
 */
@Serializable
@Resource("/_matrix/client/v3/users/{userId}/report")
@HttpMethod(HttpMethodType.POST)
class ReportUserEndpoint(val userId: String) : MatrixEndpoint<ReportUserEndpoint.Request, Unit> {
    @Serializable
    data class Request(
        @SerialName("score") val score: Int? = null,
        @SerialName("reason") val reason: String? = null,
    )
}
