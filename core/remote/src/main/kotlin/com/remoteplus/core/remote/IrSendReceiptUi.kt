package com.remoteplus.core.remote

val IrSendReceipt.titleResId: Int
    get() = when (this) {
        IrSendReceipt.SENT_UNVERIFIED -> R.string.receipt_sent_unverified_title
        IrSendReceipt.NO_EMITTER -> R.string.receipt_no_emitter_title
        IrSendReceipt.CAPABILITIES_UNAVAILABLE -> R.string.receipt_capabilities_unavailable_title
        IrSendReceipt.ACCESS_DENIED -> R.string.receipt_access_denied_title
        IrSendReceipt.UNSUPPORTED_CARRIER -> R.string.receipt_unsupported_carrier_title
        IrSendReceipt.OUTCOME_UNKNOWN -> R.string.receipt_outcome_unknown_title
        IrSendReceipt.DUPLICATE -> R.string.receipt_duplicate_title
        IrSendReceipt.COOLDOWN_DEBOUNCED -> R.string.receipt_cooldown_debounced_title
        IrSendReceipt.BUSY -> R.string.receipt_busy_title
        IrSendReceipt.QUEUE_TIMEOUT -> R.string.receipt_queue_timeout_title
    }

val IrSendReceipt.detailResId: Int
    get() = when (this) {
        IrSendReceipt.SENT_UNVERIFIED -> R.string.receipt_sent_unverified_detail
        IrSendReceipt.NO_EMITTER -> R.string.receipt_no_emitter_detail
        IrSendReceipt.CAPABILITIES_UNAVAILABLE -> R.string.receipt_capabilities_unavailable_detail
        IrSendReceipt.ACCESS_DENIED -> R.string.receipt_access_denied_detail
        IrSendReceipt.UNSUPPORTED_CARRIER -> R.string.receipt_unsupported_carrier_detail
        IrSendReceipt.OUTCOME_UNKNOWN -> R.string.receipt_outcome_unknown_detail
        IrSendReceipt.DUPLICATE -> R.string.receipt_duplicate_detail
        IrSendReceipt.COOLDOWN_DEBOUNCED -> R.string.receipt_cooldown_debounced_detail
        IrSendReceipt.BUSY -> R.string.receipt_busy_detail
        IrSendReceipt.QUEUE_TIMEOUT -> R.string.receipt_queue_timeout_detail
    }

val IrSendReceipt.isTransmitted: Boolean
    get() = this == IrSendReceipt.SENT_UNVERIFIED
