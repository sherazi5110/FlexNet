package com.lagradost.cloudstream3.plugins

import android.content.Context
import android.content.res.Resources

/**
 * Base class of CloudStream (.cs3) extensions.
 *
 * In CloudStream this class lives in the app, not in the shared library, so FlexNet supplies
 * its own copy with the same name and members. Extensions extend it, annotate the subclass with
 * `@CloudstreamPlugin` and register their `MainAPI`s from [load].
 */
abstract class Plugin : BasePlugin() {
    /** Called when the plugin is loaded. */
    @Throws(Throwable::class)
    open fun load(context: Context) {
        load()
    }

    /** The plugin's own resources, when its manifest sets `requiresResources`. */
    var resources: Resources? = null

    /** Set by plugins that have a settings screen. */
    var openSettings: ((context: Context) -> Unit)? = null
}
