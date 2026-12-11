package com.flyntro.app.data

/** The 20 poses for the blue tick. The photos server picks one at random by its number, so the order must stay the same as POSES in index.html.
 *  x, y = where the hand goes on the drawing (0-100, the same drawing as the web's poseSvg). */
object Poses {
    class Pose(val text: String, val emoji: String, val x: Float, val y: Float)
    val list = listOf(
        Pose("Touch your forehead with one finger", "☝️", 50f, 30f), Pose("Touch the tip of your nose with one finger", "☝️", 50f, 58f), Pose("Touch your chin with one finger", "☝️", 50f, 81f),
        Pose("Put one hand flat on top of your head", "✋", 50f, 15f), Pose("Touch one ear with one finger", "☝️", 79f, 50f), Pose("Put one hand on your cheek", "✋", 66f, 63f),
        Pose("Give a thumbs up next to your face", "👍", 87f, 52f), Pose("Make a peace sign (V) next to your face", "✌️", 87f, 48f), Pose("Make an OK sign next to your face", "👌", 87f, 50f),
        Pose("Wave with an open hand next to your face", "👋", 87f, 45f), Pose("Rest your chin on your fist", "✊", 50f, 89f), Pose("Point up with one finger next to your face", "👆", 87f, 42f),
        Pose("Cover one eye with your hand", "✋", 59f, 49f), Pose("Cover your mouth with your hand", "✋", 50f, 67f), Pose("Hold one earlobe between two fingers", "🤏", 79f, 60f),
        Pose("Make a “call me” sign (thumb and little finger) at your ear", "🤙", 81f, 52f), Pose("Salute: a flat hand at the side of your forehead", "✋", 66f, 30f), Pose("Make a fist next to your face", "✊", 87f, 52f),
        Pose("Show two thumbs up under your chin", "👍👍", 50f, 90f), Pose("Cross your fingers next to your face", "🤞", 87f, 50f))
}
