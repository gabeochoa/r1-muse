package dev.cameronpak.muser1

/**
 * Where things sit on the conversation page: the owner's bubbles on the right, Muse's on the left, the Muse
 * small in the header at the top right. Sizes in pixels; no Android here, so it can be tested.
 */
internal object ChatLayout {
    class Box(val side: Int, val left: Int, val top: Int)

    fun avatar(width: Int, margin: Int, side: Int, top: Int) = Box(side, width - side - margin, top)

    /** The widest the owner's words may run, so their bubble never spans the screen as Muse's can. */
    fun ownMost(avail: Int) = (avail * .84f).toInt()

    /** How far the owner's words are pushed from the left so that their widest line ends at the right edge. */
    fun ownIndent(avail: Int, widest: Float) = (avail - kotlin.math.ceil(widest).toInt()).coerceAtLeast(0)

    /** One text per message Muse sent in a turn; result cards and browser entries are drawn apart. */
    fun messages(replies: Map<String, String>) =
        replies.filterKeys { !it.startsWith("card-") && !it.startsWith("browser-") }.values.filter { it.isNotBlank() }

    /** Offsets of the line breaks that make an empty line between paragraphs; those lines are drawn shorter. */
    fun paragraphGaps(text: CharSequence) = (1 until text.length).filter { text[it] == '\n' && text[it - 1] == '\n' }
}
