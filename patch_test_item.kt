data class TestItem(
    val id: String,
    val title: String,
    val duration: String,
    val questions: Int,
    val isAttempted: Boolean,
    val isLocked: Boolean = false,
    val type: String = "Mock Test",
    val subject: String = "",
    val year: String = ""
)
