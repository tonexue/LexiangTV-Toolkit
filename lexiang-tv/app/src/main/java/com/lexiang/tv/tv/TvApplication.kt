package com.lexiang.tv.tv

import android.app.Application
import com.lexiang.tv.tv.core.TvState

/**
 * Process-level holder for [TvState].
 *
 * The Activity can be relaunched by the system (for example when a wallpaper change makes the
 * launcher update its theme overlays). Keeping the state here means the selected tab, the push
 * server, its port/QR code and the upload history all survive that relaunch instead of dropping
 * the user back on the home page with an orphaned HTTP server.
 */
class TvApplication : Application() {
    val state: TvState by lazy { TvState(this) }
}
