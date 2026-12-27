package com.example.autocast

import android.content.Context
import android.hardware.display.DisplayManager
import android.media.MediaRouter
import android.util.Log

object ConnectionStateDetector {

    data class State(
        val connected: Boolean,
        val displayName: String? = null,
        val source: Source = Source.NONE
    )

    enum class Source {
        MEDIA_ROUTER,
        PRESENTATION_DISPLAY,
        NONE
    }

    fun detect(context: Context): State {
        val mediaRouterState = detectWithMediaRouter(context)
        if (mediaRouterState?.connected == true) return mediaRouterState

        val presentationState = detectWithPresentationDisplay(context)
        if (presentationState?.connected == true) return presentationState

        // MediaRouter da hoat dong va khong co tuyen ngoai: xem la chua ket noi.
        if (mediaRouterState != null) {
            AppPreferences.updateKnownConnectionState(context, false, null)
            return mediaRouterState
        }

        return State(connected = false)
    }

    private fun detectWithMediaRouter(context: Context): State? {
        return try {
            val router = context.getSystemService(Context.MEDIA_ROUTER_SERVICE) as? MediaRouter
                ?: return null
            val selected = router.getSelectedRoute(MediaRouter.ROUTE_TYPE_LIVE_VIDEO)
            val defaultRoute = router.defaultRoute
            val selectedName = selected.getName(context)?.toString()?.trim().orEmpty()
            val defaultName = defaultRoute.getName(context)?.toString()?.trim().orEmpty()
            val externalRoute = selected !== defaultRoute &&
                selected.isEnabled &&
                (
                    selected.presentationDisplay != null ||
                        selectedName.isNotEmpty() && !selectedName.equals(defaultName, ignoreCase = true)
                    )

            if (externalRoute) {
                AppPreferences.updateKnownConnectionState(context, true, selectedName)
                State(true, selectedName.ifBlank { null }, Source.MEDIA_ROUTER)
            } else {
                State(false, null, Source.MEDIA_ROUTER)
            }
        } catch (error: Exception) {
            Log.w(TAG, "Khong doc duoc trang thai MediaRouter.", error)
            null
        }
    }

    private fun detectWithPresentationDisplay(context: Context): State? {
        return try {
            val manager = context.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager
                ?: return null
            val displays = manager.getDisplays(DisplayManager.DISPLAY_CATEGORY_PRESENTATION)
            // Man hinh trinh chieu khac (HDMI, man hinh xe...) khong phai la HUD.
            val hudNames = listOf(
                AppPreferences.getPreferredHudName(context),
                AppPreferences.getFallbackHudName(context)
            ).map(BluetoothHelper::normalize).filter { it.isNotEmpty() }
            val display = displays.firstOrNull {
                BluetoothHelper.normalize(it.name.orEmpty()) in hudNames
            }
            if (display != null) {
                val name = display.name?.trim().orEmpty()
                AppPreferences.updateKnownConnectionState(context, true, name)
                State(true, name.ifBlank { null }, Source.PRESENTATION_DISPLAY)
            } else {
                null
            }
        } catch (error: Exception) {
            Log.w(TAG, "Khong doc duoc man hinh trinh chieu.", error)
            null
        }
    }

    private const val TAG = "HudConnectionState"
}
