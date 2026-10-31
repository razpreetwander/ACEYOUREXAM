import re

with open("app/src/main/java/com/example/ui/screens/MockTestScreen.kt", "r") as f:
    text = f.read()

text = text.replace(
    "val qText = currentQ.text[currentLang] ?: currentQ.text.values.firstOrNull() ?: \"Question text not available\"",
    """val qTextKey = currentQ.text.keys.firstOrNull { it.equals(currentLang, ignoreCase = true) }
                val qText = if (qTextKey != null) currentQ.text[qTextKey] else currentQ.text.values.firstOrNull() ?: "Question text not available" """
)

text = text.replace(
    "val qOpts = currentQ.options[currentLang] ?: currentQ.options.values.firstOrNull() ?: emptyList()",
    """val qOptsKey = currentQ.options.keys.firstOrNull { it.equals(currentLang, ignoreCase = true) }
                val qOpts = if (qOptsKey != null) currentQ.options[qOptsKey] else currentQ.options.values.firstOrNull() ?: emptyList<String>()"""
)

with open("app/src/main/java/com/example/ui/screens/MockTestScreen.kt", "w") as f:
    f.write(text)

