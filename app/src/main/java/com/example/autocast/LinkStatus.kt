package com.example.autocast

/** Doc trang thai ket noi tu dong chu tren trang Settings. */
enum class LinkStatus {
    CONNECTED,
    IN_PROGRESS,
    DISCONNECTED,
    UNKNOWN;

    companion object {
        private val IN_PROGRESS_WORDS = listOf(
            "connecting", "disconnecting", "đang kết nối", "đang ngắt kết nối"
        )
        private val DISCONNECTED_WORDS = listOf(
            "disconnected", "not connected", "đã ngắt kết nối", "không kết nối",
            "chưa kết nối", "không được kết nối", "saved", "đã lưu"
        )
        private val CONNECTED_WORDS = listOf(
            "connected", "active", "đã kết nối", "đang hoạt động"
        )

        /**
         * So khop dau cau, khong dung contains: "Disconnected", "Not connected"
         * va "Connected devices" deu chua chu "connected".
         */
        fun parse(text: String): LinkStatus {
            val clean = text.trim().lowercase()
            return when {
                IN_PROGRESS_WORDS.any { startsWithPhrase(clean, it) } -> IN_PROGRESS
                DISCONNECTED_WORDS.any { startsWithPhrase(clean, it) } -> DISCONNECTED
                CONNECTED_WORDS.any { startsWithPhrase(clean, it) } -> CONNECTED
                else -> UNKNOWN
            }
        }

        fun ofTexts(texts: List<String>): LinkStatus =
            texts.map(::parse).firstOrNull { it != UNKNOWN } ?: UNKNOWN

        // Sau cum tu chi duoc la het cau hoac dau cau: "Active (media only)" dung,
        // "Connected devices" sai.
        private fun startsWithPhrase(text: String, phrase: String): Boolean {
            if (!text.startsWith(phrase)) return false
            val next = text.drop(phrase.length).trimStart().firstOrNull() ?: return true
            return !next.isLetter()
        }
    }
}
