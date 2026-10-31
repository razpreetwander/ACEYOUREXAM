import re

with open("app/src/main/java/com/example/ui/screens/MockTestScreen.kt", "r") as f:
    text = f.read()

text = text.replace("val engine = remember { com.example.data.MockTestEngine() }", """val context = androidx.compose.ui.platform.LocalContext.current
    val prefs = remember { context.getSharedPreferences("mock_tests", android.content.Context.MODE_PRIVATE) }
    val engine = remember { com.example.data.MockTestEngine(context, prefs) }""")

text = text.replace("QuestionStatus.NOT_ANSWERED", "QuestionStatus.UNANSWERED")
text = text.replace("QuestionStatus.ANSWERED_AND_MARKED -> Color(0xFF8B5CF6)", "")
text = text.replace("QuestionStatus.ANSWERED_AND_MARKED -> \"Ans & Marked\"", "")

with open("app/src/main/java/com/example/ui/screens/MockTestScreen.kt", "w") as f:
    f.write(text)
