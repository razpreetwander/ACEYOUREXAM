import re

with open("app/src/main/java/com/example/ui/screens/MockTestScreen.kt", "r") as f:
    text = f.read()

text = text.replace(
    "val qText = if (qTextKey != null) currentQ.text[qTextKey] else currentQ.text.values.firstOrNull() ?: \"Question text not available\"",
    "val qText = qTextKey?.let { currentQ.text[it] } ?: currentQ.text.values.firstOrNull() ?: \"Question text not available\""
)

text = text.replace(
    "val qOpts = if (qOptsKey != null) currentQ.options[qOptsKey] else currentQ.options.values.firstOrNull() ?: emptyList<String>()",
    "val qOpts = qOptsKey?.let { currentQ.options[it] } ?: currentQ.options.values.firstOrNull() ?: emptyList<String>()"
)

with open("app/src/main/java/com/example/ui/screens/MockTestScreen.kt", "w") as f:
    f.write(text)
