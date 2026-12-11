package com.flyntro.app.data

/** The 20 poses for the blue tick. The photos server picks one at random by its number, so the order must stay the same as POSES in index.html.
 *  Each pose has an example photo of a man (assets/poses/mNN.webp) and of a woman (fNN.webp); people see the one that fits their profile. */
object Poses {
    class Pose(val text: String)
    val list = listOf(
        "Touch your forehead with one finger", "Touch the tip of your nose with one finger", "Touch your chin with one finger",
        "Put one hand flat on top of your head", "Touch one ear with one finger", "Put one hand on your cheek",
        "Give a thumbs up next to your face", "Make a peace sign (V) next to your face", "Make an OK sign next to your face",
        "Wave with an open hand next to your face", "Rest your chin on your fist", "Point up with one finger next to your face",
        "Cover one eye with your hand", "Cover your mouth with your hand", "Hold one earlobe between two fingers",
        "Make a \u201ccall me\u201d sign (thumb and little finger) at your ear", "Salute: a flat hand at the side of your forehead", "Make a fist next to your face",
        "Put one finger on your lips", "Cross your fingers next to your face").map { Pose(it) }
    /** the example photo in the app's assets: g = the profile gender ("f" = woman, anything else = man) */
    fun asset(i: Int, g: String?) = "poses/" + (if (g == "f") "f" else "m") + (if (i in list.indices) i else 0).toString().padStart(2, '0') + ".webp"
    /** 4 different poses at random for the examples (the real pose is picked by the server) */
    fun examples(): List<Int> = list.indices.shuffled(java.security.SecureRandom()).take(4)
}
