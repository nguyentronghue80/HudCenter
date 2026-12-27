package com.example.autocast

import android.content.Context
import android.media.MediaRouter
import android.os.Handler
import android.os.Looper
import android.util.Log

class CastRouteScanner(
    context: Context,
    private val onRoutesChanged: (List<String>) -> Unit
) {
    private val appContext = context.applicationContext
    private val handler = Handler(Looper.getMainLooper())
    private val router =
        appContext.getSystemService(Context.MEDIA_ROUTER_SERVICE) as? MediaRouter

    private var started = false

    private val callback = object : MediaRouter.SimpleCallback() {
        override fun onRouteAdded(router: MediaRouter, info: MediaRouter.RouteInfo) {
            publishRoutes()
        }

        override fun onRouteRemoved(router: MediaRouter, info: MediaRouter.RouteInfo) {
            publishRoutes()
        }

        override fun onRouteChanged(router: MediaRouter, info: MediaRouter.RouteInfo) {
            publishRoutes()
        }

        override fun onRouteSelected(
            router: MediaRouter,
            type: Int,
            info: MediaRouter.RouteInfo
        ) {
            publishRoutes()
        }

        override fun onRouteUnselected(
            router: MediaRouter,
            type: Int,
            info: MediaRouter.RouteInfo
        ) {
            publishRoutes()
        }
    }

    fun start() {
        if (started) return
        started = true
        try {
            router?.addCallback(
                MediaRouter.ROUTE_TYPE_LIVE_VIDEO,
                callback,
                MediaRouter.CALLBACK_FLAG_PERFORM_ACTIVE_SCAN
            )
        } catch (error: Exception) {
            Log.w(TAG, "Khong the bat dau quet MediaRouter.", error)
        }
        publishRoutes()
        handler.postDelayed({ publishRoutes() }, 1_500L)
        handler.postDelayed({ publishRoutes() }, 4_000L)
    }

    fun refresh() {
        publishRoutes()
        handler.postDelayed({ publishRoutes() }, 1_500L)
    }

    fun stop() {
        if (!started) return
        started = false
        handler.removeCallbacksAndMessages(null)
        try {
            router?.removeCallback(callback)
        } catch (_: Exception) {
            // Router co the da duoc he thong thu hoi.
        }
    }

    private fun publishRoutes() {
        val mediaRouter = router
        if (mediaRouter == null) {
            onRoutesChanged(emptyList())
            return
        }

        val result = linkedSetOf<String>()
        try {
            val defaultRoute = mediaRouter.defaultRoute
            for (index in 0 until mediaRouter.routeCount) {
                val route = mediaRouter.getRouteAt(index)
                val supportsVideo =
                    route.supportedTypes and MediaRouter.ROUTE_TYPE_LIVE_VIDEO != 0
                if (route === defaultRoute || !route.isEnabled || !supportsVideo) continue

                route.getName(appContext)?.toString()?.trim()
                    ?.takeIf { it.isNotEmpty() }
                    ?.let(result::add)
            }
        } catch (error: Exception) {
            Log.w(TAG, "Khong the doc danh sach man hinh Cast.", error)
        }
        onRoutesChanged(result.toList().sortedBy { it.lowercase() })
    }

    companion object {
        private const val TAG = "HudCastRouteScanner"
    }
}
