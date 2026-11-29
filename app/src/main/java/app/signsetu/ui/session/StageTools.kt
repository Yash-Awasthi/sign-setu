package app.signsetu.ui.session

/** The three things the stage's footer offers besides the answers. The key is also the test tag suffix. */
internal enum class StageTool(val key: String) {
    EMOJI("emoji"),
    DRAWING("drawing"),
    TYPING("typing"),
}

/** The path groups the call offers: the grid of answers and ways to say them, and the way out. */
internal object StagePaths {
    const val ANSWERS = "stage.path.answers"
    const val EXIT = "stage.path.exit"
    val all = listOf(ANSWERS, EXIT)
}
