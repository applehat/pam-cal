package com.pamcal.welcome

/** The words on the welcome screen, as the owner wrote them. */
object Words {
    const val WELCOME = "Welcome to PamCal!"
    const val WIFI_FREE = "Your Wi-Fi-free calendar."
    const val STILL_RIGHT = "Is this still right?"
    const val LOST_TRACK = "The calendar lost track of the time while it was off."
    /** Under [LOST_TRACK] when nothing was ever saved: no time is shown as if it were now. */
    const val LOST_TRACK_NOTE = "Please set the date and time."
    /** Under [LOST_TRACK]: when it last knew, "Wednesday, December 16 at 5:41 PM". */
    fun lastRight(whenText: String) = "It was last right on $whenText."
    const val YES = "Yes, that’s right"
    const val FIX = "Fix the date and time"
}
