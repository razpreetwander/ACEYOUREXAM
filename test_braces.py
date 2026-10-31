with open("app/src/main/java/com/example/ui/screens/MockTestScreen.kt", "r") as f:
    text = f.read()

count = 0
line_no = 1
for i, c in enumerate(text):
    if c == '\n':
        line_no += 1
    if c == '{':
        count += 1
    elif c == '}':
        count -= 1

print(f"Final brace count: {count}")
