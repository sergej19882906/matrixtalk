package com.matrix.messenger.data.repository

import de.connect2x.trixnity.client.MatrixClient
import de.connect2x.trixnity.client.MatrixClientAuthProviderDataSerializerMappings
import de.connect2x.trixnity.client.store.AuthenticationStore
import de.connect2x.trixnity.clientserverapi.client.ClassicMatrixClientAuthProviderData
import de.connect2x.trixnity.clientserverapi.client.MatrixClientAuthProviderData
import de.connect2x.trixnity.core.model.ProfileField
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json

/** Reads the persisted classic access token without exposing it through the SDK API. */
internal suspend fun MatrixClient.classicAuthProviderData(): ClassicMatrixClientAuthProviderData? {
    val authentication = di.get<AuthenticationStore>().getAuthentication() ?: return null
    val mappings = di.get<MatrixClientAuthProviderDataSerializerMappings>()
    val mapping = mappings.firstOrNull { it.id == authentication.providerId } ?: return null
    val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        explicitNulls = false
    }
    @Suppress("UNCHECKED_CAST")
    val serializer = mapping.serializer as KSerializer<MatrixClientAuthProviderData>
    return json.decodeFromString(serializer, authentication.providerData)
        as? ClassicMatrixClientAuthProviderData
}

internal fun MatrixClient.profileDisplayName(): String? =
    profile.value?.get(ProfileField.DisplayName.Key)?.value

internal fun MatrixClient.profileAvatarUrl(): String? =
    profile.value?.get(ProfileField.AvatarUrl.Key)?.value
