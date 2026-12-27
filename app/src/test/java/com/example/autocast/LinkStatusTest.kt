package com.example.autocast

import com.example.autocast.LinkStatus.CONNECTED
import com.example.autocast.LinkStatus.DISCONNECTED
import com.example.autocast.LinkStatus.IN_PROGRESS
import com.example.autocast.LinkStatus.UNKNOWN
import org.junit.Assert.assertEquals
import org.junit.Test

class LinkStatusTest {
    private fun check(expected: LinkStatus, vararg texts: String) =
        texts.forEach { assertEquals(it, expected, LinkStatus.parse(it)) }

    @Test
    fun parsesStatusText() {
        check(
            CONNECTED, "Connected", "Active", "Active (media only)", "Active, 80% battery",
            "Đã kết nối", "Đang hoạt động", "Đang hoạt động (chỉ nội dung nghe nhìn)"
        )
        check(
            IN_PROGRESS, "Connecting", "Connecting…", "Connecting...", "Disconnecting…",
            "Đang kết nối", "Đang kết nối…", "Đang ngắt kết nối…"
        )
        check(DISCONNECTED, "Disconnected", "Not connected", "Đã ngắt kết nối", "Saved", "Đã lưu")
        check(
            UNKNOWN, "Connected devices", "Previously connected devices", "Unavailable",
            "Wireless display", "Inactive", "Settings", "Logitech BT Adapter",
            "Thiết bị đã kết nối", ""
        )
    }

    @Test
    fun picksStatusFromRow() {
        assertEquals(CONNECTED, LinkStatus.ofTexts(listOf("Logitech BT Adapter", "Active", "Settings")))
        assertEquals(UNKNOWN, LinkStatus.ofTexts(listOf("VIETMAP_HUD", "Settings")))
    }
}
