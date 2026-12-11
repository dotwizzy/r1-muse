package dev.cameronpak.muser1

import android.content.Context

/** Settings, Avatar size: how large the avatar stands on the home screen. All of it shows, except in the close-up. */
internal object AvatarSize {
    const val LARGE = 0; const val MEDIUM = 1; const val SMALL = 2; const val CLOSE_UP = 3
    val names = listOf("Large", "Medium", "Small", "Close-up")
    private const val KEY = "avatar_size"
    private fun store(context: Context) = context.getSharedPreferences("gadget_ui", Context.MODE_PRIVATE)
    fun get(context: Context) = store(context).getInt(KEY, LARGE).coerceIn(LARGE, CLOSE_UP)
    fun set(context: Context, choice: Int) = store(context).edit().putInt(KEY, choice.coerceIn(LARGE, CLOSE_UP)).apply()
    fun share(choice: Int) = when (choice) { MEDIUM -> .8f; SMALL -> .62f; else -> 1f }

    /** Height of the upright clip, as a share of the screen's. */
    private const val UPRIGHT = .84f
    /** Muse's square clips show the avatar a little larger than the upright one. With this they match, and fit the screen's width. */
    const val SQUARE_SHARE = .89f
    /** How much lower the square clips have to sit for the feet to stay where they are, as a share of the view. */
    const val SQUARE_DROP = .028f
    /** The same for the still, which is drawn a little larger. */
    const val STILL_DROP = .011f
    /** Where the soles are in the view with the whole avatar, as a share of its height. */
    const val SOLES = .932f

    /**
     * Side and top of the square the avatar is shown in. `upright`: the clip that shows it head to feet is there.
     * Without it the plain clip is used, which can end at the waist. Either way the avatar stands on the screen's
     * bottom edge, as on the Charm.
     */
    fun box(w: Float, h: Float, choice: Int, upright: Boolean, working: Boolean, pale: Boolean): FloatArray {
        val across = minOf(w, h); val along = maxOf(w, h)
        val side = when {
            pale -> along * share(choice)
            choice == CLOSE_UP -> if (working) across else along
            upright -> minOf(along, across * 4 / 3) * UPRIGHT * share(choice)
            else -> across * share(choice)
        }
        return floatArrayOf(side, when {
            pale -> (h - side) / 2
            upright && choice != CLOSE_UP -> h - side * SOLES
            else -> h - side
        })
    }
}
