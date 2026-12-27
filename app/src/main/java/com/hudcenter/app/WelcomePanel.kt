package com.hudcenter.app

import android.graphics.Color
import android.text.InputFilter
import android.text.InputType
import android.view.View
import android.widget.EditText
import android.widget.Toast
import androidx.core.widget.doAfterTextChanged

class WelcomePanel(host: HomeActivity) : Panel(host) {
    override fun createView(): View = Page(host).apply {
        heading("Lời chào khi box khởi động")
        text("Tên chủ xe (để trống sẽ dùng “${Welcome.DEFAULT_OWNER}”)", 16, Color.LTGRAY)
        add(EditText(host).apply {
            setText(Welcome.owner(host))
            hint = Welcome.DEFAULT_OWNER
            textSize = 20f
            setTextColor(Color.WHITE)
            setSingleLine()
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS
            filters = arrayOf(InputFilter.LengthFilter(Welcome.MAX_NAME_LENGTH))
            doAfterTextChanged { Welcome.setOwner(host, it.toString()) }
        })
        button("Xem thử lời chào") {
            if (!Welcome.show(host)) {
                Toast.makeText(host, "Hãy cấp quyền Hiển thị trên ứng dụng khác.", Toast.LENGTH_LONG).show()
                host.permissions.requestOverlay()
            }
        }
        text("Bật hoặc tắt lời chào ở Trang chính.", 14, Color.LTGRAY)
    }.view
}
