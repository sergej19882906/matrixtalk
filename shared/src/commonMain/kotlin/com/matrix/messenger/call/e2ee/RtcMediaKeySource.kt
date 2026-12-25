package com.matrix.messenger.call.e2ee

import com.matrix.messenger.data.model.RtcMediaKeyState

/**
 * The media keys of a call, as the media layer needs them.
 *
 * The keys are named by the identity the media backend knows a participant by
 * (the LiveKit participant identity), so the media layer can pick the key of the
 * participant a frame came from. The key material is the raw MSC4195 media key;
 * the frame key is derived from it (see [MediaKeyDerivation]).
 */
internal interface RtcMediaKeySource {
    /** The identity the media backend knows us by. */
    val localIdentity: String

    /** The index our own media is encrypted with. */
    val localKeyIndex: Int

    /** The key material of our own media. */
    val localKey: ByteArray?

    /** The keys of every participant, by the identity it is known by and their index. */
    val keys: Map<String, Map<Int, ByteArray>>

    /** The key material of a participant, by the identity it is known by. */
    fun keyMaterial(identity: String, index: Int): ByteArray?
}

/**
 * The keys of a call, with the identity the media backend knows us by.
 *
 * The state is replaced whenever a key arrives or is rotated, so the media layer
 * picks the new keys up without polling.
 */
internal class RtcCallMediaKeys(
    override val localIdentity: String,
    private val state: RtcMediaKeyState?,
) : RtcMediaKeySource {
    override val localKeyIndex: Int get() = state?.localIndex ?: 0

    override val localKey: ByteArray? get() = state?.localKey?.second

    override val keys: Map<String, Map<Int, ByteArray>> get() = state?.keys ?: emptyMap()

    override fun keyMaterial(identity: String, index: Int): ByteArray? =
        state?.keys?.get(identity)?.get(index)
}
