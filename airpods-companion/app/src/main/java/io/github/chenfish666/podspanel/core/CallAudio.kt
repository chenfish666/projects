package io.github.chenfish666.podspanel.core

/**
 * Recognises a call from the phone's audio mode. Covers ordinary calls as well as calls in
 * messaging apps such as LINE, which switch the mode to "communication" rather than "call".
 */
object CallAudio {

    // Values of AudioManager.MODE_*; repeated here so that this stays testable without Android.
    private const val MODE_NORMAL = 0
    private const val MODE_RINGTONE = 1
    private const val MODE_IN_CALL = 2
    private const val MODE_IN_COMMUNICATION = 3
    private const val MODE_CALL_SCREENING = 4
    private const val MODE_CALL_REDIRECT = 5
    private const val MODE_COMMUNICATION_REDIRECT = 6

    fun isCall(mode: Int): Boolean = mode in MODE_RINGTONE..MODE_COMMUNICATION_REDIRECT

    fun modeLabel(mode: Int): String = when (mode) {
        MODE_NORMAL -> "一般"
        MODE_RINGTONE -> "來電響鈴"
        MODE_IN_CALL -> "電話通話"
        MODE_IN_COMMUNICATION -> "App 通話"
        MODE_CALL_SCREENING -> "過濾來電"
        MODE_CALL_REDIRECT, MODE_COMMUNICATION_REDIRECT -> "通話轉接"
        else -> "模式 $mode"
    }
}

/** Text for the small status-bar chip of Android 16 Live Updates; it has room for a few characters. */
object ChipText {

    fun of(status: PodsStatus): String? {
        if (!status.model.dual) return status.left?.let { "$it%" }
        val left = status.left
        val right = status.right
        return when {
            left != null && right != null -> "左$left 右$right"
            left != null -> "左$left%"
            right != null -> "右$right%"
            else -> null
        }
    }
}
