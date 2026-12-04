package com.aaqib.vaanisetu.accessibility

import com.aaqib.vaanisetu.parser.ScrollDirection

sealed class PendingNumberAction {
    data class Swipe(val direction: ScrollDirection) : PendingNumberAction()
    object LongPress : PendingNumberAction()
}

sealed class NumberActionReply {
    data class Execute(val action: PendingNumberAction, val index: Int) : NumberActionReply()
    data class OutOfRange(val maxIndex: Int) : NumberActionReply()
    object Expired : NumberActionReply()
    object NotAReply : NumberActionReply()
}

/**
 * Pure-Kotlin state & reply evaluator for two-step number actions (Aaqib Choice 1A).
 */
object NumberActionPolicy {
    const val EXPIRY_MS = 10_000L

    fun evaluateReply(
        action: PendingNumberAction?,
        expiresAtMs: Long,
        nowMs: Long,
        spokenText: String,
        nodeCount: Int
    ): NumberActionReply {
        if (action == null) return NumberActionReply.NotAReply
        if (nowMs > expiresAtMs || nodeCount <= 0) return NumberActionReply.Expired
        val num = DisambiguationPolicy.parseNumberOrReply(spokenText) ?: return NumberActionReply.NotAReply
        val index = if (num == -1) nodeCount - 1 else num - 1
        return if (index in 0 until nodeCount) {
            NumberActionReply.Execute(action, index)
        } else {
            NumberActionReply.OutOfRange(nodeCount)
        }
    }
}
