package com.theveloper.pixelplay.data.service.wear

import com.theveloper.pixelplay.shared.WearTransferProgress

data class PhoneWatchTransferState(
    val requestId: String,
    val songId: String,
    val songTitle: String = "",
    val bytesTransferred: Long = 0L,
    val totalBytes: Long = 0L,
    val status: String = WearTransferProgress.STATUS_TRANSFERRING,
    val error: String? = null,
    val updatedAtMillis: Long = System.currentTimeMillis(),
) {
    val progress: Float
        get() = if (totalBytes > 0L) {
            (bytesTransferred.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }
}
