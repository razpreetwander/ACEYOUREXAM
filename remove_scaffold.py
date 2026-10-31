with open("app/src/main/java/com/example/ui/screens/ExamTestsListScreen.kt", "r") as f:
    text = f.read()

text = text.replace("    Scaffold(\n    Scaffold(", "    Scaffold(")
text = text.replace("    Scaffold(\\\n    Scaffold(", "    Scaffold(")
with open("app/src/main/java/com/example/ui/screens/ExamTestsListScreen.kt", "w") as f:
    f.write(text)
